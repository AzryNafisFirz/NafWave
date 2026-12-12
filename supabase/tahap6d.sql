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
