-- Tahap 6b: teman dan chat. Jalankan sekali di SQL Editor (setelah schema.sql).
create table public.friendships (
  id bigint generated always as identity primary key,
  requester uuid not null default auth.uid(),
  addressee uuid not null,
  status text not null default 'pending' check (status in ('pending','accepted')),
  created_at timestamptz not null default now(),
  constraint friendships_requester_fkey foreign key (requester) references public.profiles (id) on delete cascade,
  constraint friendships_addressee_fkey foreign key (addressee) references public.profiles (id) on delete cascade,
  check (requester <> addressee)
);
create unique index friendships_pair on public.friendships (least(requester, addressee), greatest(requester, addressee));
create index on public.friendships (addressee);

create table public.messages (
  id bigint generated always as identity primary key,
  sender uuid not null default auth.uid() references public.profiles on delete cascade,
  receiver uuid not null references public.profiles on delete cascade,
  body text not null check (char_length(btrim(body)) between 1 and 1000),
  created_at timestamptz not null default now()
);
create index on public.messages (sender, receiver, created_at);
create index on public.messages (receiver, sender, created_at);

alter table public.friendships enable row level security;
alter table public.messages enable row level security;
revoke all on public.friendships, public.messages from anon, authenticated;
grant select, delete, insert (addressee), update (status) on public.friendships to authenticated;
grant select, insert (receiver, body) on public.messages to authenticated;

create policy "see own friendships" on public.friendships for select to authenticated
  using (requester = (select auth.uid()) or addressee = (select auth.uid()));
create policy "send request" on public.friendships for insert to authenticated
  with check (requester = (select auth.uid()) and status = 'pending');
create policy "accept request" on public.friendships for update to authenticated
  using (addressee = (select auth.uid()) and status = 'pending')
  with check (addressee = (select auth.uid()) and status = 'accepted');
create policy "remove friendship" on public.friendships for delete to authenticated
  using (requester = (select auth.uid()) or addressee = (select auth.uid()));

create policy "read own messages" on public.messages for select to authenticated
  using (sender = (select auth.uid()) or receiver = (select auth.uid()));
create policy "message friends" on public.messages for insert to authenticated
  with check (sender = (select auth.uid()) and exists (
    select 1 from public.friendships f where f.status = 'accepted'
      and ((f.requester = (select auth.uid()) and f.addressee = receiver)
        or (f.addressee = (select auth.uid()) and f.requester = receiver))));
