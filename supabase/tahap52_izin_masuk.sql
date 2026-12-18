-- Tahap 52: persetujuan masuk ruang Dengar Bersama + "Setujui otomatis permintaan bergabung".
-- Jalankan setelah tahap15.sql dan tahap51_saran_lagu.sql.
-- Bawaan: persetujuan otomatis NYALA (sama seperti perilaku sebelumnya: siapa pun dengan kode bisa masuk).
-- Bila host mematikannya, orang baru harus menunggu Terima dari host. Yang ditolak diblokir dari ruang itu.

alter table public.listen_rooms add column if not exists auto_join boolean not null default true;

create table if not exists public.room_members (
  id bigint generated always as identity primary key,
  room_id bigint not null references public.listen_rooms on delete cascade,
  member uuid not null references public.profiles on delete cascade,
  status text not null default 'pending' check (status in ('pending', 'approved', 'rejected')),
  created_at timestamptz not null default now(),
  unique (room_id, member)
);
alter table public.room_members enable row level security;
revoke all on public.room_members from anon, authenticated;

-- Boleh melihat/ikut ruang: host, anggota yang disetujui, atau siapa pun (selain yang ditolak) bila persetujuan otomatis menyala.
create or replace function public.room_is_member(p_room bigint) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.listen_rooms r
    where r.id = p_room and (select auth.uid()) is not null and (
      r.host = (select auth.uid())
      or exists (select 1 from public.room_members m where m.room_id = r.id and m.member = (select auth.uid()) and m.status = 'approved')
      or (r.auto_join and not exists (select 1 from public.room_members m where m.room_id = r.id and m.member = (select auth.uid()) and m.status = 'rejected'))
    )
  )
$$;

create or replace function public.room_set_auto_join(p_code text, p_auto boolean) returns void
language sql security definer set search_path = '' as $$
  update public.listen_rooms set auto_join = p_auto
  where code = upper(p_code) and host = (select auth.uid())
$$;

-- Minta masuk. Mengembalikan 'approved', 'pending', atau 'rejected'.
create or replace function public.room_join(p_code text) returns text
language plpgsql security definer set search_path = '' as $$
declare me uuid := auth.uid(); r public.listen_rooms%rowtype; st text;
begin
  if me is null then raise exception 'Belum masuk'; end if;
  select * into r from public.listen_rooms where code = upper(p_code) and updated_at > now() - interval '12 hours';
  if not found then raise exception 'Ruang tidak ditemukan atau sudah ditutup'; end if;
  if r.host = me then return 'approved'; end if;
  select m.status into st from public.room_members m where m.room_id = r.id and m.member = me;
  if st is not null then
    -- Sudah pernah minta: 'pending' tetap menunggu, kecuali host sudah menyalakan persetujuan otomatis.
    if st = 'pending' and r.auto_join then
      update public.room_members set status = 'approved' where room_id = r.id and member = me;
      return 'approved';
    end if;
    return st;
  end if;
  st := case when r.auto_join then 'approved' else 'pending' end;
  insert into public.room_members (room_id, member, status) values (r.id, me, st);
  return st;
end $$;

-- Tamu: cek status permintaanku.
create or replace function public.room_join_status(p_code text) returns text
language sql stable security definer set search_path = '' as $$
  select case
    when r.host = (select auth.uid()) then 'approved'
    when (select m.status from public.room_members m where m.room_id = r.id and m.member = (select auth.uid())) is not null
      then (select m.status from public.room_members m where m.room_id = r.id and m.member = (select auth.uid()))
    when r.auto_join then 'approved'
    else 'none' end
  from public.listen_rooms r
  where r.code = upper(p_code) and (select auth.uid()) is not null
$$;

-- Host: permintaan masuk yang menunggu.
create or replace function public.room_join_pending(p_code text) returns table (id bigint, name text)
language sql stable security definer set search_path = '' as $$
  select m.id, p.display_name
  from public.room_members m
  join public.listen_rooms r on r.id = m.room_id
  join public.profiles p on p.id = m.member
  where r.code = upper(p_code) and r.host = (select auth.uid()) and m.status = 'pending'
  order by m.id limit 50
$$;

-- Host: terima atau tolak (tolak = diblokir dari ruang ini).
create or replace function public.room_join_decide(p_id bigint, p_approve boolean) returns void
language sql security definer set search_path = '' as $$
  update public.room_members m
  set status = case when p_approve then 'approved' else 'rejected' end
  from public.listen_rooms r
  where m.id = p_id and m.room_id = r.id and r.host = (select auth.uid())
$$;

-- Ruang, obrolan, dan saran lagu kini hanya untuk anggota.
create or replace function public.room_state(p_code text) returns table (
  host_name text, song_id text, title text, artist text, art text, playing boolean, position_ms bigint, age_ms bigint)
language sql stable security definer set search_path = '' as $$
  select p.display_name, r.song_id, r.title, r.artist, r.art, r.playing, r.position_ms,
         (extract(epoch from (now() - r.updated_at)) * 1000)::bigint
  from public.listen_rooms r join public.profiles p on p.id = r.host
  where r.code = upper(p_code) and r.updated_at > now() - interval '12 hours' and public.room_is_member(r.id)
$$;

create or replace function public.room_chat_send(p_code text, p_body text) returns void
language sql security definer set search_path = '' as $$
  insert into public.room_messages (room_id, sender, body)
  select r.id, (select auth.uid()), left(btrim(p_body), 500) from public.listen_rooms r
  where r.code = upper(p_code) and public.room_is_member(r.id) and char_length(btrim(p_body)) > 0
$$;

create or replace function public.room_chat_get(p_code text, p_after bigint default 0) returns table (
  id bigint, sender uuid, name text, body text)
language sql stable security definer set search_path = '' as $$
  select * from (
    select m.id, m.sender, p.display_name, m.body
    from public.room_messages m join public.listen_rooms r on r.id = m.room_id
    join public.profiles p on p.id = m.sender
    where r.code = upper(p_code) and m.id > p_after and public.room_is_member(r.id)
    order by m.id desc limit 100
  ) t order by id
$$;

create or replace function public.room_suggest(p_code text, p_song_id text, p_title text, p_artist text, p_art text)
returns text
language plpgsql security definer set search_path = '' as $$
declare me uuid := auth.uid(); r public.listen_rooms%rowtype; st text;
begin
  if me is null then raise exception 'Belum masuk'; end if;
  select * into r from public.listen_rooms where code = upper(p_code) and updated_at > now() - interval '12 hours';
  if not found then raise exception 'Ruang tidak ditemukan atau sudah ditutup'; end if;
  if not public.room_is_member(r.id) then raise exception 'Kamu belum disetujui masuk ruang ini'; end if;
  if p_song_id is null or p_song_id !~ '^https?://' then raise exception 'Lagu tidak valid'; end if;
  if (select count(*) from public.room_suggestions s where s.room_id = r.id and s.sender = me and s.status = 'pending') >= 5 then
    raise exception 'Terlalu banyak saran yang menunggu. Tunggu host memprosesnya.';
  end if;
  st := case when r.auto_approve or r.host = me then 'approved' else 'pending' end;
  insert into public.room_suggestions (room_id, sender, song_id, title, artist, art, status)
  values (r.id, me, left(p_song_id, 300), left(p_title, 200), left(p_artist, 200), left(p_art, 500), st);
  return st;
end $$;

revoke execute on function public.room_is_member(bigint), public.room_set_auto_join(text, boolean), public.room_join(text),
  public.room_join_status(text), public.room_join_pending(text), public.room_join_decide(bigint, boolean)
  from public, anon;
grant execute on function public.room_is_member(bigint), public.room_set_auto_join(text, boolean), public.room_join(text),
  public.room_join_status(text), public.room_join_pending(text), public.room_join_decide(bigint, boolean)
  to authenticated;
