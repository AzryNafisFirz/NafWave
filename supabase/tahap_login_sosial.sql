-- Login sosial (Google/Discord/Facebook/Spotify): nama profil diambil dari data penyedia.
-- Jalankan sekali di Supabase > SQL Editor.
create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
  insert into public.profiles (id, display_name)
  values (new.id, coalesce(
    nullif(left(btrim(new.raw_user_meta_data ->> 'display_name'), 30), ''),
    nullif(left(btrim(new.raw_user_meta_data ->> 'full_name'), 30), ''),
    nullif(left(btrim(new.raw_user_meta_data ->> 'name'), 30), ''),
    nullif(left(btrim(new.raw_user_meta_data ->> 'user_name'), 30), ''),
    nullif(left(btrim(split_part(coalesce(new.email, ''), '@', 1)), 30), ''),
    'Pengguna'));
  return new;
end $$;
