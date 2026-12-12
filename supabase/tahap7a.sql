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
