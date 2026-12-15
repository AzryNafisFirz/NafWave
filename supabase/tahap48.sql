-- Tahap 48: jumlah pendengar. SUDAH dipasang di project nafwave (migrasi listener_counts).
create index if not exists plays_song_idx on public.plays (song_id);
create index if not exists plays_artist_idx on public.plays (lower(regexp_replace(artist, ' - Topic$', '')));
create function public.song_listeners(p_songs text[]) returns table (song_id text, total bigint, monthly bigint)
language sql stable security definer set search_path = '' as $$
  select p.song_id, count(distinct p.user_id),
         count(distinct p.user_id) filter (where p.played_at > now() - interval '30 days')
  from public.plays p where p.song_id = any(p_songs[1:50]) group by p.song_id
$$;
create function public.artist_listeners(p_artist text) returns table (total bigint, monthly bigint)
language sql stable security definer set search_path = '' as $$
  select count(distinct user_id),
         count(distinct user_id) filter (where played_at > now() - interval '30 days')
  from public.plays where lower(regexp_replace(artist, ' - Topic$', '')) = lower(p_artist)
$$;
revoke execute on function public.song_listeners(text[]), public.artist_listeners(text) from public, anon;
grant execute on function public.song_listeners(text[]), public.artist_listeners(text) to authenticated;
