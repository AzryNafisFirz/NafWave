-- Tahap 51: saran lagu di Dengar Bersama + "Setujui otomatis saran lagu".
-- Jalankan setelah tahap15.sql. Semua akses lewat fungsi; tabel tidak dibuka langsung.

alter table public.listen_rooms add column if not exists auto_approve boolean not null default false;

create table if not exists public.room_suggestions (
  id bigint generated always as identity primary key,
  room_id bigint not null references public.listen_rooms on delete cascade,
  sender uuid not null references public.profiles on delete cascade,
  song_id text not null check (char_length(song_id) between 1 and 300),
  title text, artist text, art text,
  status text not null default 'pending' check (status in ('pending', 'approved', 'rejected', 'queued')),
  created_at timestamptz not null default now()
);
create index if not exists room_suggestions_room_idx on public.room_suggestions (room_id, id);
alter table public.room_suggestions enable row level security;
revoke all on public.room_suggestions from anon, authenticated;

-- Host menyalakan/mematikan persetujuan otomatis.
create or replace function public.room_set_auto(p_code text, p_auto boolean) returns void
language sql security definer set search_path = '' as $$
  update public.listen_rooms set auto_approve = p_auto
  where code = upper(p_code) and host = (select auth.uid())
$$;

-- Siapa pun di ruang boleh menyarankan lagu (maks 5 yang masih menunggu per orang).
-- Mengembalikan 'approved' bila host menyalakan persetujuan otomatis, selain itu 'pending'.
create or replace function public.room_suggest(p_code text, p_song_id text, p_title text, p_artist text, p_art text)
returns text
language plpgsql security definer set search_path = '' as $$
declare me uuid := auth.uid(); r public.listen_rooms%rowtype; st text;
begin
  if me is null then raise exception 'Belum masuk'; end if;
  select * into r from public.listen_rooms where code = upper(p_code) and updated_at > now() - interval '12 hours';
  if not found then raise exception 'Ruang tidak ditemukan atau sudah ditutup'; end if;
  if p_song_id is null or p_song_id !~ '^https?://' then raise exception 'Lagu tidak valid'; end if;
  if (select count(*) from public.room_suggestions s where s.room_id = r.id and s.sender = me and s.status = 'pending') >= 5 then
    raise exception 'Terlalu banyak saran yang menunggu. Tunggu host memprosesnya.';
  end if;
  st := case when r.auto_approve or r.host = me then 'approved' else 'pending' end;
  insert into public.room_suggestions (room_id, sender, song_id, title, artist, art, status)
  values (r.id, me, left(p_song_id, 300), left(p_title, 200), left(p_artist, 200), left(p_art, 500), st);
  return st;
end $$;

-- Host: daftar saran yang menunggu keputusan.
create or replace function public.room_suggestions_pending(p_code text) returns table (
  id bigint, name text, song_id text, title text, artist text, art text)
language sql stable security definer set search_path = '' as $$
  select s.id, p.display_name, s.song_id, s.title, s.artist, s.art
  from public.room_suggestions s
  join public.listen_rooms r on r.id = s.room_id
  join public.profiles p on p.id = s.sender
  where r.code = upper(p_code) and r.host = (select auth.uid()) and s.status = 'pending'
  order by s.id limit 50
$$;

-- Host: terima atau tolak satu saran.
create or replace function public.room_suggestion_decide(p_id bigint, p_approve boolean) returns void
language sql security definer set search_path = '' as $$
  update public.room_suggestions s
  set status = case when p_approve then 'approved' else 'rejected' end
  from public.listen_rooms r
  where s.id = p_id and s.room_id = r.id and r.host = (select auth.uid()) and s.status = 'pending'
$$;

-- Host: ambil saran yang sudah disetujui (sekali saja), lalu tandai sudah masuk antrean.
create or replace function public.room_take_approved(p_code text) returns table (
  song_id text, title text, artist text, art text)
language sql security definer set search_path = '' as $$
  with taken as (
    update public.room_suggestions s set status = 'queued'
    from public.listen_rooms r
    where s.room_id = r.id and r.code = upper(p_code) and r.host = (select auth.uid()) and s.status = 'approved'
    returning s.id, s.song_id, s.title, s.artist, s.art
  )
  select song_id, title, artist, art from taken order by id
$$;

revoke execute on function public.room_set_auto(text, boolean), public.room_suggest(text, text, text, text, text),
  public.room_suggestions_pending(text), public.room_suggestion_decide(bigint, boolean),
  public.room_take_approved(text) from public, anon;
grant execute on function public.room_set_auto(text, boolean), public.room_suggest(text, text, text, text, text),
  public.room_suggestions_pending(text), public.room_suggestion_decide(bigint, boolean),
  public.room_take_approved(text) to authenticated;
