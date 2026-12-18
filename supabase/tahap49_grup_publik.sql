alter table public.chat_groups add column if not exists is_public boolean not null default false;
alter table public.chat_groups add column if not exists description text not null default '' check (char_length(description) <= 160);

create or replace function public.create_group_v2(p_name text, p_members uuid[], p_public boolean, p_desc text)
returns bigint language plpgsql security definer set search_path = '' as $$
declare gid bigint;
begin
  gid := public.create_group(p_name, p_members);
  update public.chat_groups set is_public = coalesce(p_public, false), description = left(btrim(coalesce(p_desc, '')), 160) where id = gid;
  return gid;
end $$;

create or replace function public.public_groups(p_q text)
returns table (id bigint, name text, description text, members int, joined boolean)
language sql stable security definer set search_path = '' as $$
  select g.id, g.name, g.description,
    (select count(*)::int from public.group_members m where m.group_id = g.id),
    exists (select 1 from public.group_members m where m.group_id = g.id and m.user_id = (select auth.uid()))
  from public.chat_groups g
  where g.is_public and (coalesce(p_q, '') = '' or strpos(lower(g.name), lower(p_q)) > 0)
  order by 4 desc, g.id desc limit 50
$$;

create or replace function public.join_group(p_group bigint)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'Masuk dulu'; end if;
  perform 1 from public.chat_groups where id = p_group and is_public for update;
  if not found then raise exception 'Grup tidak publik'; end if;
  if (select count(*) from public.group_members where group_id = p_group) >= 500 then raise exception 'Grup penuh'; end if;
  insert into public.group_members (group_id, user_id) values (p_group, auth.uid()) on conflict do nothing;
end $$;

revoke execute on function public.create_group_v2(text, uuid[], boolean, text), public.public_groups(text), public.join_group(bigint) from public, anon;
grant execute on function public.create_group_v2(text, uuid[], boolean, text), public.public_groups(text), public.join_group(bigint) to authenticated;

grant delete on public.messages, public.group_messages to authenticated;
drop policy if exists "delete own message" on public.messages;
create policy "delete own message" on public.messages for delete to authenticated using (sender = (select auth.uid()));
drop policy if exists "delete own group message" on public.group_messages;
create policy "delete own group message" on public.group_messages for delete to authenticated
  using (sender = (select auth.uid()) and public.is_group_member(group_id));
