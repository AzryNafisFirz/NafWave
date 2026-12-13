-- Tahap 15: grup chat dan ruang dengar bersama. Jalankan sekali di SQL Editor Supabase (setelah tahap14.sql).

-- ===== Grup =====
create table public.chat_groups (
  id bigint generated always as identity primary key,
  name text not null check (char_length(btrim(name)) between 1 and 40),
  owner uuid not null default auth.uid() references public.profiles on delete cascade,
  created_at timestamptz not null default now()
);
create table public.group_members (
  group_id bigint not null references public.chat_groups on delete cascade,
  user_id uuid not null references public.profiles on delete cascade,
  primary key (group_id, user_id)
);
create index on public.group_members (user_id);
create table public.group_messages (
  id bigint generated always as identity primary key,
  group_id bigint not null references public.chat_groups on delete cascade,
  sender uuid not null default auth.uid() references public.profiles on delete cascade,
  body text not null check (char_length(btrim(body)) between 1 and 1000),
  created_at timestamptz not null default now()
);
create index on public.group_messages (group_id, id);

create function public.is_group_member(p_group bigint) returns boolean
language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.group_members where group_id = p_group and user_id = (select auth.uid()))
$$;
revoke execute on function public.is_group_member(bigint) from public, anon;
grant execute on function public.is_group_member(bigint) to authenticated;

alter table public.chat_groups enable row level security;
alter table public.group_members enable row level security;
alter table public.group_messages enable row level security;
revoke all on public.chat_groups, public.group_members, public.group_messages from anon, authenticated;
grant select on public.chat_groups to authenticated;
grant select, delete on public.group_members to authenticated;
grant select, insert (group_id, body) on public.group_messages to authenticated;
create policy "see my groups" on public.chat_groups for select to authenticated using (public.is_group_member(id));
create policy "see co-members" on public.group_members for select to authenticated using (public.is_group_member(group_id));
create policy "leave group" on public.group_members for delete to authenticated using (user_id = (select auth.uid()));
create policy "read group chat" on public.group_messages for select to authenticated using (public.is_group_member(group_id));
create policy "write group chat" on public.group_messages for insert to authenticated
  with check (sender = (select auth.uid()) and public.is_group_member(group_id));

-- Hanya teman (status accepted) yang bisa dimasukkan ke grup.
create function public.create_group(p_name text, p_members uuid[]) returns bigint
language plpgsql security definer set search_path = '' as $$
declare me uuid := auth.uid(); gid bigint;
begin
  if me is null then raise exception 'Belum masuk'; end if;
  insert into public.chat_groups (name, owner) values (left(btrim(p_name), 40), me) returning id into gid;
  insert into public.group_members (group_id, user_id) values (gid, me);
  insert into public.group_members (group_id, user_id)
  select gid, m from unnest(p_members[1:49]) m
  where m <> me and exists (
    select 1 from public.friendships f where f.status = 'accepted'
      and ((f.requester = me and f.addressee = m) or (f.addressee = me and f.requester = m)))
  on conflict do nothing;
  return gid;
end $$;
revoke execute on function public.create_group(text, uuid[]) from public, anon;
grant execute on function public.create_group(text, uuid[]) to authenticated;

create function public.add_group_member(p_group bigint, p_user uuid) returns void
language plpgsql security definer set search_path = '' as $$
declare me uuid := auth.uid();
begin
  if not exists (select 1 from public.chat_groups where id = p_group and owner = me) then
    raise exception 'Hanya pembuat grup yang bisa menambah anggota';
  end if;
  if (select count(*) from public.group_members where group_id = p_group) >= 50 then
    raise exception 'Grup penuh (maks 50 anggota)';
  end if;
  if not exists (
    select 1 from public.friendships f where f.status = 'accepted'
      and ((f.requester = me and f.addressee = p_user) or (f.addressee = me and f.requester = p_user))) then
    raise exception 'Hanya teman yang bisa ditambahkan';
  end if;
  insert into public.group_members (group_id, user_id) values (p_group, p_user) on conflict do nothing;
end $$;
revoke execute on function public.add_group_member(bigint, uuid) from public, anon;
grant execute on function public.add_group_member(bigint, uuid) to authenticated;

-- ===== Dengar bersama =====
-- Semua akses lewat fungsi di bawah (tabel tidak dibuka langsung), jadi kode ruang tidak bisa didaftar.
create table public.listen_rooms (
  id bigint generated always as identity primary key,
  code text not null unique,
  host uuid not null references public.profiles on delete cascade,
  song_id text, title text, artist text, art text,
  playing boolean not null default false,
  position_ms bigint not null default 0,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now()
);
create table public.room_messages (
  id bigint generated always as identity primary key,
  room_id bigint not null references public.listen_rooms on delete cascade,
  sender uuid not null references public.profiles on delete cascade,
  body text not null check (char_length(btrim(body)) between 1 and 500),
  created_at timestamptz not null default now()
);
create index on public.room_messages (room_id, id);
alter table public.listen_rooms enable row level security;
alter table public.room_messages enable row level security;
revoke all on public.listen_rooms, public.room_messages from anon, authenticated;

create function public.create_room() returns table (code text)
language plpgsql security definer set search_path = '' as $$
declare me uuid := auth.uid(); c text;
begin
  if me is null then raise exception 'Belum masuk'; end if;
  delete from public.listen_rooms where host = me or updated_at < now() - interval '1 day';
  loop
    c := upper(substr(md5(random()::text || clock_timestamp()::text), 1, 6));
    exit when not exists (select 1 from public.listen_rooms r where r.code = c);
  end loop;
  insert into public.listen_rooms (code, host) values (c, me);
  return query select c;
end $$;

create function public.room_update(p_code text, p_song_id text, p_title text, p_artist text, p_art text,
  p_playing boolean, p_pos bigint) returns void
language sql security definer set search_path = '' as $$
  update public.listen_rooms
  set song_id = left(p_song_id, 300), title = left(p_title, 200), artist = left(p_artist, 200), art = left(p_art, 500),
      playing = p_playing, position_ms = greatest(p_pos, 0), updated_at = now()
  where code = upper(p_code) and host = (select auth.uid())
$$;

create function public.room_state(p_code text) returns table (
  host_name text, song_id text, title text, artist text, art text, playing boolean, position_ms bigint, age_ms bigint)
language sql stable security definer set search_path = '' as $$
  select p.display_name, r.song_id, r.title, r.artist, r.art, r.playing, r.position_ms,
         (extract(epoch from (now() - r.updated_at)) * 1000)::bigint
  from public.listen_rooms r join public.profiles p on p.id = r.host
  where r.code = upper(p_code) and r.updated_at > now() - interval '12 hours' and (select auth.uid()) is not null
$$;

create function public.room_close(p_code text) returns void
language sql security definer set search_path = '' as $$
  delete from public.listen_rooms where code = upper(p_code) and host = (select auth.uid())
$$;

create function public.room_chat_send(p_code text, p_body text) returns void
language sql security definer set search_path = '' as $$
  insert into public.room_messages (room_id, sender, body)
  select r.id, (select auth.uid()), left(btrim(p_body), 500) from public.listen_rooms r
  where r.code = upper(p_code) and (select auth.uid()) is not null and char_length(btrim(p_body)) > 0
$$;

create function public.room_chat_get(p_code text, p_after bigint default 0) returns table (
  id bigint, sender uuid, name text, body text)
language sql stable security definer set search_path = '' as $$
  select * from (
    select m.id, m.sender, p.display_name, m.body
    from public.room_messages m join public.listen_rooms r on r.id = m.room_id
    join public.profiles p on p.id = m.sender
    where r.code = upper(p_code) and m.id > p_after and (select auth.uid()) is not null
    order by m.id desc limit 100
  ) t order by id
$$;

revoke execute on function public.create_room(), public.room_update(text, text, text, text, text, boolean, bigint),
  public.room_state(text), public.room_close(text), public.room_chat_send(text, text),
  public.room_chat_get(text, bigint) from public, anon;
grant execute on function public.create_room(), public.room_update(text, text, text, text, text, boolean, bigint),
  public.room_state(text), public.room_close(text), public.room_chat_send(text, text),
  public.room_chat_get(text, bigint) to authenticated;
