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
