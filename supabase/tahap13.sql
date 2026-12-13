-- Tahap 13: sebaran nilai untuk tampilan ulasan. Sudah dipasang di project nafwave.
create function public.rating_board(p_key text) returns table (score int, total bigint)
language sql stable security invoker set search_path = '' as $$
  select x.score::int, count(*) from (
    select r.score from public.ratings r where p_key not like 'pl:%' and r.song_id = p_key
    union all
    select p.score from public.playlist_ratings p
      where p.playlist_id = case when p_key ~ '^pl:[0-9]{1,18}$' then substring(p_key from 4)::bigint end
  ) x group by x.score
$$;
revoke execute on function public.rating_board(text) from public, anon;
grant execute on function public.rating_board(text) to authenticated;
