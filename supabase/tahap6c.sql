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
