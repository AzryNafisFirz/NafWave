-- Metadata lagu yang dipublish pengguna (file audio/sampul ada di R2 bucket nafwave-songs)
create table if not exists public.published_songs (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  title text not null check (char_length(title) between 1 and 120),
  artist text not null check (char_length(artist) between 1 and 120),
  audio_key text not null unique,
  cover_key text,
  duration_ms integer check (duration_ms > 0),
  created_at timestamptz not null default now()
);

create index if not exists published_songs_created_idx on public.published_songs (created_at desc);

alter table public.published_songs enable row level security;

drop policy if exists "lagu publik bisa dibaca" on public.published_songs;
create policy "lagu publik bisa dibaca" on public.published_songs
  for select to anon, authenticated using (true);

drop policy if exists "pemilik menambah lagu" on public.published_songs;
create policy "pemilik menambah lagu" on public.published_songs
  for insert to authenticated
  with check (owner_id = (select auth.uid()) and audio_key like (select auth.uid())::text || '/%');

drop policy if exists "pemilik menghapus lagu" on public.published_songs;
create policy "pemilik menghapus lagu" on public.published_songs
  for delete to authenticated using (owner_id = (select auth.uid()));
