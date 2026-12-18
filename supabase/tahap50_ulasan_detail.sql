alter table public.comments add column if not exists edited boolean not null default false;
grant update (body, edited) on public.comments to authenticated;
drop policy if exists "edit own comment" on public.comments;
create policy "edit own comment" on public.comments for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create table if not exists public.rating_aspects (
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  song_id text not null check (char_length(song_id) <= 300),
  vocal smallint not null check (vocal between 1 and 10),
  lyric smallint not null check (lyric between 1 and 10),
  music smallint not null check (music between 1 and 10),
  production smallint not null check (production between 1 and 10),
  tags text[] not null default '{}' check (cardinality(tags) <= 8),
  primary key (user_id, song_id));
create index if not exists rating_aspects_song on public.rating_aspects (song_id);
alter table public.rating_aspects enable row level security;
revoke all on public.rating_aspects from anon, authenticated;
grant select, insert, update, delete on public.rating_aspects to authenticated;
drop policy if exists "read aspects" on public.rating_aspects;
create policy "read aspects" on public.rating_aspects for select to authenticated using (true);
drop policy if exists "own aspects" on public.rating_aspects;
create policy "own aspects" on public.rating_aspects for all to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
