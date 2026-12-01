-- 012: admin panel (owner only), app on/off switch, account blocking, broadcast notifications, error log.
-- Safe to re-run. Run it in Supabase -> SQL Editor after migrations 006-011, and AFTER the owner account has been
-- registered in the app.
--
-- !! BEFORE RUNNING: replace OWNER_EMAIL_HERE below with the owner's e-mail (keep the quotes).
-- !! Do not commit your real e-mail to this public repo. If you leave the placeholder nobody becomes admin (safe).
--
-- Security model: every admin function checks public.is_admin() on the SERVER. The app only hides the buttons;
-- nobody else can call them successfully, whatever they send.

-- ---------------------------------------------------------------- owner
create table if not exists public.app_admins (user_id uuid primary key references auth.users on delete cascade);
alter table public.app_admins enable row level security;          -- no policies: nobody reads/writes it directly
insert into public.app_admins (user_id)
  select id from auth.users where lower(email) = lower('OWNER_EMAIL_HERE')
  on conflict do nothing;

create or replace function public.is_admin() returns boolean
language sql stable security definer set search_path = public as $$
  select auth.uid() is not null and exists (select 1 from public.app_admins where user_id = auth.uid())
$$;
revoke all on function public.is_admin() from public, anon;
grant execute on function public.is_admin() to authenticated;

-- ---------------------------------------------------------------- app on/off + blocked accounts
create table if not exists public.app_config (
  id int primary key default 1 check (id = 1),
  enabled boolean not null default true,
  message text,
  updated_at timestamptz not null default now()
);
insert into public.app_config (id) values (1) on conflict do nothing;
alter table public.app_config enable row level security;
drop policy if exists app_config_read on public.app_config;
create policy app_config_read on public.app_config for select to anon, authenticated using (true);

create table if not exists public.user_blocks (
  user_id uuid primary key references auth.users on delete cascade,
  reason text,
  at timestamptz not null default now()
);
alter table public.user_blocks enable row level security;
drop policy if exists user_blocks_own on public.user_blocks;
create policy user_blocks_own on public.user_blocks for select to authenticated using (user_id = auth.uid());

-- what the app asks on every start / resume
create or replace function public.app_status() returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare c public.app_config; b public.user_blocks;
begin
  select * into c from public.app_config where id = 1;
  if auth.uid() is not null then select * into b from public.user_blocks where user_id = auth.uid(); end if;
  return jsonb_build_object(
    'enabled', coalesce(c.enabled, true), 'message', c.message,
    'blocked', b.user_id is not null, 'reason', b.reason,
    'admin', public.is_admin());
end $$;
revoke all on function public.app_status() from public;
grant execute on function public.app_status() to anon, authenticated;

-- ---------------------------------------------------------------- notifications from the owner
create table if not exists public.admin_notifs (
  id bigint generated always as identity primary key,
  to_user uuid references auth.users on delete cascade,            -- null = everyone
  title text not null check (char_length(title) between 1 and 80),
  body text not null check (char_length(body) between 1 and 500),
  created_at timestamptz not null default now()
);
create index if not exists admin_notifs_created on public.admin_notifs (created_at desc);
alter table public.admin_notifs enable row level security;
drop policy if exists admin_notifs_read on public.admin_notifs;
create policy admin_notifs_read on public.admin_notifs for select to authenticated
  using ((to_user is null or to_user = auth.uid()) and created_at > now() - interval '30 days');

-- ---------------------------------------------------------------- error log
create table if not exists public.error_logs (
  id bigint generated always as identity primary key,
  at timestamptz not null default now(),
  user_id uuid,
  email text,
  name text,
  place text,
  message text,
  version text,
  device text
);
create index if not exists error_logs_at on public.error_logs (at desc);
alter table public.error_logs enable row level security;          -- written only by log_error(), read only by admin_errors()

create or replace function public.log_error(p_place text, p_message text, p_version text default null, p_device text default null, p_email text default null)
returns void language plpgsql security definer set search_path = public as $$
declare uid uuid := auth.uid(); em text; nm text; n int;
begin
  if p_message is null or length(trim(p_message)) = 0 then return; end if;
  if uid is not null then
    select email into em from auth.users where id = uid;
    select name into nm from public.profiles where id = uid;
    select count(*) into n from public.error_logs where user_id = uid and at > now() - interval '10 minutes';
    if n >= 30 then return; end if;
  else
    em := left(p_email, 120);
    select count(*) into n from public.error_logs where user_id is null and at > now() - interval '1 minute';
    if n >= 40 then return; end if;
  end if;
  insert into public.error_logs (user_id, email, name, place, message, version, device)
  values (uid, em, nm, left(p_place, 40), left(p_message, 1500), left(p_version, 20), left(p_device, 80));
  if random() < 0.02 then delete from public.error_logs where at < now() - interval '90 days'; end if;
end $$;
revoke all on function public.log_error(text, text, text, text, text) from public;
grant execute on function public.log_error(text, text, text, text, text) to anon, authenticated;

-- ---------------------------------------------------------------- admin functions (owner only)
create or replace function public.admin_stats() returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare r jsonb;
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  select jsonb_build_object(
    'users', count(*),
    'her', count(*) filter (where role = 'her'),
    'partner', count(*) filter (where role = 'partner'),
    'no_role', count(*) filter (where role is null),
    'new_7d', count(*) filter (where created_at > now() - interval '7 days'),
    'blocked', (select count(*) from public.user_blocks),
    'errors_24h', (select count(*) from public.error_logs where at > now() - interval '24 hours'),
    'enabled', (select enabled from public.app_config where id = 1),
    'message', (select message from public.app_config where id = 1)
  ) into r from public.profiles;
  return r;
end $$;

create or replace function public.admin_users(p_search text default null, p_limit int default 50, p_offset int default 0)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare r jsonb; q text := nullif(trim(coalesce(p_search, '')), '');
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  select coalesce(jsonb_agg(x order by (x ->> 'created_at') desc), '[]'::jsonb) into r from (
    select jsonb_build_object('id', p.id, 'name', p.name, 'role', p.role, 'email', u.email, 'created_at', u.created_at,
                              'blocked', b.user_id is not null) as x
    from public.profiles p
    join auth.users u on u.id = p.id
    left join public.user_blocks b on b.user_id = p.id
    where q is null or p.name ilike '%' || q || '%' or u.email ilike '%' || q || '%'
    order by u.created_at desc
    limit least(greatest(p_limit, 1), 200) offset greatest(p_offset, 0)
  ) s;
  return r;
end $$;

create or replace function public.admin_user(p_id uuid) returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare u record; birth date; hcm numeric; wkg numeric; pair uuid; coins int; pname text; blk public.user_blocks; errs int;
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  select p.id, p.name, p.role, p.pair_code, p.cycle_length, p.period_length, p.onboarded, au.email, au.created_at, au.last_sign_in_at
    into u from public.profiles p join auth.users au on au.id = p.id where p.id = p_id;
  if not found then raise exception 'not_found'; end if;
  begin select birth_date into birth from public.private_profile where user_id = p_id; exception when undefined_table then null; end;
  begin select height_cm, weight_kg into hcm, wkg from public.health_profile where user_id = p_id; exception when undefined_table then null; end;
  select id into pair from public.pairs where status = 'active' and (her_id = p_id or partner_id = p_id) order by created_at limit 1;
  if pair is not null then
    select pr.name into pname from public.pairs pa
      join public.profiles pr on pr.id = case when pa.her_id = p_id then pa.partner_id else pa.her_id end where pa.id = pair;
    begin select hs.coins into coins from public.home_state hs where hs.pair_id = pair; exception when undefined_table then null; end;
  end if;
  select * into blk from public.user_blocks where user_id = p_id;
  select count(*) into errs from public.error_logs where user_id = p_id;
  return jsonb_build_object(
    'id', u.id, 'name', u.name, 'role', u.role, 'email', u.email, 'created_at', u.created_at, 'last_sign_in_at', u.last_sign_in_at,
    'pair_code', u.pair_code, 'cycle_length', u.cycle_length, 'period_length', u.period_length, 'onboarded', u.onboarded,
    'birth_date', birth, 'height_cm', hcm, 'weight_kg', wkg,
    'partner_name', pname, 'has_pair', pair is not null, 'coins', coins,
    'blocked', blk.user_id is not null, 'block_reason', blk.reason, 'errors', errs);
end $$;

create or replace function public.admin_set_enabled(p_enabled boolean, p_message text default null) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  update public.app_config set enabled = p_enabled, message = left(nullif(trim(coalesce(p_message, '')), ''), 300), updated_at = now() where id = 1;
end $$;

create or replace function public.admin_block(p_id uuid, p_blocked boolean, p_reason text default null) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  if p_id = auth.uid() or exists (select 1 from public.app_admins where user_id = p_id) then raise exception 'cannot_block_admin'; end if;
  if p_blocked then
    insert into public.user_blocks (user_id, reason) values (p_id, left(nullif(trim(coalesce(p_reason, '')), ''), 200))
      on conflict (user_id) do update set reason = excluded.reason, at = now();
  else
    delete from public.user_blocks where user_id = p_id;
  end if;
  -- also close the door at the auth level (no new sign-ins / token refresh); failures here are not fatal
  begin
    update auth.users set banned_until = case when p_blocked then now() + interval '100 years' else null end where id = p_id;
    if p_blocked then delete from auth.sessions where user_id = p_id; end if;
  exception when others then null;
  end;
end $$;

create or replace function public.admin_coins(p_id uuid, p_delta int) returns int
language plpgsql security definer set search_path = public as $$
declare pair uuid; c int;
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  if p_delta is null or p_delta = 0 or abs(p_delta) > 100000 then raise exception 'bad_amount'; end if;
  select id into pair from public.pairs where status = 'active' and (her_id = p_id or partner_id = p_id) order by created_at limit 1;
  if pair is null then raise exception 'no_pair'; end if;
  perform public.home_ensure(pair);
  update public.home_state set coins = greatest(0, coins + p_delta), version = version + 1, updated_at = now()
    where pair_id = pair returning coins into c;
  return c;
end $$;

create or replace function public.admin_send_notif(p_to uuid, p_title text, p_body text) returns bigint
language plpgsql security definer set search_path = public as $$
declare i bigint;
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  insert into public.admin_notifs (to_user, title, body) values (p_to, trim(p_title), trim(p_body)) returning id into i;
  return i;
end $$;

create or replace function public.admin_recent_notifs(p_limit int default 30) returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare r jsonb;
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  select coalesce(jsonb_agg(x order by (x ->> 'id')::bigint desc), '[]'::jsonb) into r from (
    select jsonb_build_object('id', n.id, 'title', n.title, 'body', n.body, 'created_at', n.created_at,
                              'to_user', n.to_user, 'to_name', coalesce(p.name, '')) as x
    from public.admin_notifs n left join public.profiles p on p.id = n.to_user
    order by n.id desc limit least(greatest(p_limit, 1), 100)
  ) s;
  return r;
end $$;

create or replace function public.admin_errors(p_limit int default 50, p_offset int default 0) returns jsonb
language plpgsql stable security definer set search_path = public as $$
declare r jsonb;
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  select coalesce(jsonb_agg(x order by (x ->> 'id')::bigint desc), '[]'::jsonb) into r from (
    select jsonb_build_object('id', e.id, 'at', e.at, 'user_id', e.user_id, 'email', e.email, 'name', e.name,
                              'place', e.place, 'message', e.message, 'version', e.version, 'device', e.device) as x
    from public.error_logs e order by e.id desc
    limit least(greatest(p_limit, 1), 200) offset greatest(p_offset, 0)
  ) s;
  return r;
end $$;

create or replace function public.admin_clear_errors(p_older_than_days int default 0) returns int
language plpgsql security definer set search_path = public as $$
declare n int;
begin
  if not public.is_admin() then raise exception 'forbidden'; end if;
  delete from public.error_logs where at < now() - make_interval(days => greatest(p_older_than_days, 0));
  get diagnostics n = row_count;
  return n;
end $$;

do $$
declare f text;
begin
  foreach f in array array[
    'admin_stats()', 'admin_users(text,int,int)', 'admin_user(uuid)', 'admin_set_enabled(boolean,text)',
    'admin_block(uuid,boolean,text)', 'admin_coins(uuid,int)', 'admin_send_notif(uuid,text,text)',
    'admin_recent_notifs(int)', 'admin_errors(int,int)', 'admin_clear_errors(int)'
  ] loop
    execute format('revoke all on function public.%s from public, anon', f);
    execute format('grant execute on function public.%s to authenticated', f);
  end loop;
end $$;

notify pgrst, 'reload schema';
