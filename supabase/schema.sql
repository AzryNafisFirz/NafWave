create table public.profiles (
  id uuid primary key references auth.users on delete cascade,
  display_name text not null check (char_length(display_name) between 1 and 30),
  created_at timestamptz not null default now()
);
create table public.ratings (
  user_id uuid not null default auth.uid() references public.profiles on delete cascade,
  song_id text not null check (char_length(song_id) <= 300),
  score smallint not null check (score between 0 and 10),
  primary key (user_id, song_id)
);
create index on public.ratings (song_id);
create table public.comments (
  id bigint generated always as identity primary key,
  user_id uuid not null default auth.uid() references public.profiles on delete cascade,
  song_id text not null check (char_length(song_id) <= 300),
  parent_id bigint,
  body text not null check (char_length(btrim(body)) between 1 and 500),
  created_at timestamptz not null default now(),
  unique (id, song_id),
  foreign key (parent_id, song_id) references public.comments (id, song_id) on delete cascade
);
create index on public.comments (song_id, created_at);

create function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  insert into public.profiles (id, display_name)
  values (new.id, coalesce(nullif(left(btrim(new.raw_user_meta_data ->> 'display_name'), 30), ''), 'Pengguna'));
  return new;
end $$;
revoke execute on function public.handle_new_user() from public, anon, authenticated;
create trigger on_auth_user_created after insert on auth.users
for each row execute function public.handle_new_user();

create function public.song_rating(p_song text) returns table (average numeric, total bigint)
language sql stable security invoker set search_path = '' as $$
  select coalesce(round(avg(score), 1), 0), count(*) from public.ratings where song_id = p_song
$$;
revoke execute on function public.song_rating(text) from public, anon;
grant execute on function public.song_rating(text) to authenticated;

alter table public.profiles enable row level security;
alter table public.ratings enable row level security;
alter table public.comments enable row level security;
revoke all on public.profiles, public.ratings, public.comments from anon, authenticated;
grant select, update (display_name) on public.profiles to authenticated;
grant select, insert, update, delete on public.ratings to authenticated;
grant select, delete, insert (song_id, parent_id, body) on public.comments to authenticated;

create policy "read profiles" on public.profiles for select to authenticated using (true);
create policy "edit own profile" on public.profiles for update to authenticated
  using (id = (select auth.uid())) with check (id = (select auth.uid()));
create policy "read ratings" on public.ratings for select to authenticated using (true);
create policy "own ratings" on public.ratings for all to authenticated
  using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy "read comments" on public.comments for select to authenticated using (true);
create policy "add own comment" on public.comments for insert to authenticated
  with check (user_id = (select auth.uid()));
create policy "delete own comment" on public.comments for delete to authenticated
  using (user_id = (select auth.uid()));
-- Tahap 6b: teman dan chat. Jalankan sekali di SQL Editor (setelah schema.sql).
create table public.friendships (
  id bigint generated always as identity primary key,
  requester uuid not null default auth.uid(),
  addressee uuid not null,
  status text not null default 'pending' check (status in ('pending','accepted')),
  created_at timestamptz not null default now(),
  constraint friendships_requester_fkey foreign key (requester) references public.profiles (id) on delete cascade,
  constraint friendships_addressee_fkey foreign key (addressee) references public.profiles (id) on delete cascade,
  check (requester <> addressee)
);
create unique index friendships_pair on public.friendships (least(requester, addressee), greatest(requester, addressee));
create index on public.friendships (addressee);

create table public.messages (
  id bigint generated always as identity primary key,
  sender uuid not null default auth.uid() references public.profiles on delete cascade,
  receiver uuid not null references public.profiles on delete cascade,
  body text not null check (char_length(btrim(body)) between 1 and 1000),
  created_at timestamptz not null default now()
);
create index on public.messages (sender, receiver, created_at);
create index on public.messages (receiver, sender, created_at);

alter table public.friendships enable row level security;
alter table public.messages enable row level security;
revoke all on public.friendships, public.messages from anon, authenticated;
grant select, delete, insert (addressee), update (status) on public.friendships to authenticated;
grant select, insert (receiver, body) on public.messages to authenticated;

create policy "see own friendships" on public.friendships for select to authenticated
  using (requester = (select auth.uid()) or addressee = (select auth.uid()));
create policy "send request" on public.friendships for insert to authenticated
  with check (requester = (select auth.uid()) and status = 'pending');
create policy "accept request" on public.friendships for update to authenticated
  using (addressee = (select auth.uid()) and status = 'pending')
  with check (addressee = (select auth.uid()) and status = 'accepted');
create policy "remove friendship" on public.friendships for delete to authenticated
  using (requester = (select auth.uid()) or addressee = (select auth.uid()));

create policy "read own messages" on public.messages for select to authenticated
  using (sender = (select auth.uid()) or receiver = (select auth.uid()));
create policy "message friends" on public.messages for insert to authenticated
  with check (sender = (select auth.uid()) and exists (
    select 1 from public.friendships f where f.status = 'accepted'
      and ((f.requester = (select auth.uid()) and f.addressee = receiver)
        or (f.addressee = (select auth.uid()) and f.requester = receiver))));
-- Tahap 6c: catatan dengar, streak, statistik profil. Jalankan sekali setelah tahap6b.sql.
create table public.plays (
  id bigint generated always as identity primary key,
  user_id uuid not null default auth.uid() references public.profiles on delete cascade,
  song_id text not null check (char_length(song_id) <= 300),
  played_at timestamptz not null default now()
);
create index on public.plays (user_id, played_at);
alter table public.plays enable row level security;
revoke all on public.plays from anon, authenticated;
grant select, insert (song_id) on public.plays to authenticated;
create policy "read own plays" on public.plays for select to authenticated using (user_id = (select auth.uid()));
create policy "add own play" on public.plays for insert to authenticated with check (user_id = (select auth.uid()));

-- Hanya angka yang dibuka ke pengguna lain, bukan isi riwayat dengar.
create function public.profile_stats(p_user uuid, p_tz text default 'UTC')
returns table (friends bigint, songs bigint, plays bigint, ratings bigint, streak bigint)
language sql stable security definer set search_path = '' as $$
  with d as (
    select distinct (played_at at time zone p_tz)::date as day from public.plays where user_id = p_user
  ), g as (
    select day, day - (row_number() over (order by day))::int as grp from d
  ), s as (
    select count(*) as n, max(day) as last from g group by grp
  )
  select
    (select count(*) from public.friendships where status = 'accepted' and p_user in (requester, addressee)),
    (select count(distinct song_id) from public.plays where user_id = p_user),
    (select count(*) from public.plays where user_id = p_user),
    (select count(*) from public.ratings where user_id = p_user),
    coalesce((select max(n) from s where last >= (now() at time zone p_tz)::date - 1), 0)
$$;
revoke execute on function public.profile_stats(uuid, text) from public, anon;
grant execute on function public.profile_stats(uuid, text) to authenticated;
-- Tahap 6d: badge dan recap. Jalankan sekali setelah tahap6c.sql.
alter table public.plays
  add column title text check (char_length(title) <= 200),
  add column artist text check (char_length(artist) <= 200);
grant insert (title, artist) on public.plays to authenticated;

create function public.profile_progress(p_user uuid, p_tz text default 'UTC')
returns table (comments bigint, top_song bigint, best_streak bigint)
language sql stable security definer set search_path = '' as $$
  with d as (
    select distinct (played_at at time zone p_tz)::date as day from public.plays where user_id = p_user
  ), g as (
    select day, day - (row_number() over (order by day))::int as grp from d
  )
  select
    (select count(*) from public.comments where user_id = p_user),
    coalesce((select max(c) from (select count(*) c from public.plays where user_id = p_user group by song_id) t), 0),
    coalesce((select max(n) from (select count(*) n from g group by grp) t), 0)
$$;
revoke execute on function public.profile_progress(uuid, text) from public, anon;
grant execute on function public.profile_progress(uuid, text) to authenticated;

-- Recap hanya untuk diri sendiri (security invoker + RLS plays).
create function public.recap_total(p_from date, p_to date, p_tz text default 'UTC')
returns table (plays bigint, songs bigint, days bigint)
language sql stable security invoker set search_path = '' as $$
  select count(*), count(distinct song_id), count(distinct (played_at at time zone p_tz)::date)
  from public.plays where (played_at at time zone p_tz)::date between p_from and p_to
$$;
create function public.recap_songs(p_from date, p_to date, p_tz text default 'UTC')
returns table (song_id text, title text, artist text, n bigint)
language sql stable security invoker set search_path = '' as $$
  select song_id, max(title), max(artist), count(*) from public.plays
  where (played_at at time zone p_tz)::date between p_from and p_to
  group by song_id order by count(*) desc, song_id limit 5
$$;
create function public.recap_artists(p_from date, p_to date, p_tz text default 'UTC')
returns table (artist text, n bigint)
language sql stable security invoker set search_path = '' as $$
  select artist, count(*) from public.plays
  where artist is not null and (played_at at time zone p_tz)::date between p_from and p_to
  group by artist order by count(*) desc, artist limit 5
$$;
revoke execute on function public.recap_total(date, date, text), public.recap_songs(date, date, text),
  public.recap_artists(date, date, text) from public, anon;
grant execute on function public.recap_total(date, date, text), public.recap_songs(date, date, text),
  public.recap_artists(date, date, text) to authenticated;
-- Tahap 6e: playlist publik dan rating playlist. Jalankan sekali setelah tahap6d.sql.
create table public.shared_playlists (
  id bigint generated always as identity primary key,
  owner uuid not null default auth.uid() references public.profiles on delete cascade,
  name text not null check (char_length(btrim(name)) between 1 and 50),
  songs jsonb not null check (jsonb_typeof(songs) = 'array' and jsonb_array_length(songs) <= 200 and octet_length(songs::text) <= 200000),
  song_count int generated always as (jsonb_array_length(songs)) stored,
  updated_at timestamptz not null default now(),
  unique (owner, name)
);
create index on public.shared_playlists (updated_at desc);

create function public.touch_updated_at() returns trigger language plpgsql set search_path = '' as $$
begin new.updated_at = now(); return new; end $$;
create trigger shared_playlists_touch before update on public.shared_playlists
for each row execute function public.touch_updated_at();

create table public.playlist_ratings (
  user_id uuid not null default auth.uid() references public.profiles on delete cascade,
  playlist_id bigint not null references public.shared_playlists on delete cascade,
  score smallint not null check (score between 0 and 10),
  primary key (user_id, playlist_id)
);
create index on public.playlist_ratings (playlist_id);

alter table public.shared_playlists enable row level security;
alter table public.playlist_ratings enable row level security;
revoke all on public.shared_playlists, public.playlist_ratings from anon, authenticated;
grant select, delete, insert (name, songs), update (name, songs) on public.shared_playlists to authenticated;
grant select, delete, insert (playlist_id, score), update (playlist_id, score) on public.playlist_ratings to authenticated;

create policy "read playlists" on public.shared_playlists for select to authenticated using (true);
create policy "add own playlist" on public.shared_playlists for insert to authenticated
  with check (owner = (select auth.uid()));
create policy "edit own playlist" on public.shared_playlists for update to authenticated
  using (owner = (select auth.uid())) with check (owner = (select auth.uid()));
create policy "delete own playlist" on public.shared_playlists for delete to authenticated
  using (owner = (select auth.uid()));

create policy "read playlist ratings" on public.playlist_ratings for select to authenticated using (true);
create policy "rate others playlist" on public.playlist_ratings for insert to authenticated
  with check (user_id = (select auth.uid()) and not exists (
    select 1 from public.shared_playlists p where p.id = playlist_id and p.owner = (select auth.uid())));
create policy "change own playlist rating" on public.playlist_ratings for update to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()) and not exists (
    select 1 from public.shared_playlists p where p.id = playlist_id and p.owner = (select auth.uid())));
create policy "remove own playlist rating" on public.playlist_ratings for delete to authenticated
  using (user_id = (select auth.uid()));

create function public.playlist_rating(p_playlist bigint) returns table (average numeric, total bigint)
language sql stable security invoker set search_path = '' as $$
  select coalesce(round(avg(score), 1), 0), count(*) from public.playlist_ratings where playlist_id = p_playlist
$$;
revoke execute on function public.playlist_rating(bigint) from public, anon;
grant execute on function public.playlist_rating(bigint) to authenticated;
-- Tahap 7a: playlist otomatis dari riwayat dengar. Jalankan sekali setelah tahap6e.sql.
create function public.auto_playlist(p_kind text) returns table (song_id text, title text, artist text)
language sql stable security invoker set search_path = '' as $$
  select song_id, max(title), max(artist) from public.plays
  where p_kind in ('top_month', 'top_all', 'recent') and song_id like 'http%'
    and (p_kind <> 'top_month' or played_at > now() - interval '30 days')
  group by song_id
  order by case when p_kind = 'recent' then max(played_at) end desc nulls last,
           case when p_kind <> 'recent' then count(*) end desc nulls last, song_id
  limit 30
$$;
revoke execute on function public.auto_playlist(text) from public, anon;
grant execute on function public.auto_playlist(text) to authenticated;
