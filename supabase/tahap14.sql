-- Tahap 14: tombol "membantu" pada komentar (gaya IMDb). Jalankan sekali di SQL Editor Supabase.
-- Juga aktifkan Authentication > Sign In / Providers > "Allow anonymous sign-ins" agar pengguna tidak perlu daftar.
create table public.comment_likes (
  comment_id bigint not null references public.comments (id) on delete cascade,
  user_id uuid not null default auth.uid() references public.profiles on delete cascade,
  primary key (comment_id, user_id)
);
create index on public.comment_likes (user_id);
alter table public.comment_likes enable row level security;
revoke all on public.comment_likes from anon, authenticated;
grant select, delete, insert (comment_id) on public.comment_likes to authenticated;
create policy "read likes" on public.comment_likes for select to authenticated using (true);
create policy "like as self" on public.comment_likes for insert to authenticated
  with check (user_id = (select auth.uid()));
create policy "unlike as self" on public.comment_likes for delete to authenticated
  using (user_id = (select auth.uid()));

create function public.comment_like_counts(p_key text) returns table (comment_id bigint, total bigint, mine boolean)
language sql stable security invoker set search_path = '' as $$
  select l.comment_id, count(*), coalesce(bool_or(l.user_id = (select auth.uid())), false)
  from public.comment_likes l join public.comments c on c.id = l.comment_id
  where c.song_id = p_key group by l.comment_id
$$;
revoke execute on function public.comment_like_counts(text) from public, anon;
grant execute on function public.comment_like_counts(text) to authenticated;
