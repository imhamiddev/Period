-- 010: security hardening (safe to re-run). Run it in Supabase -> SQL Editor.
--  1) pairs / messages can no longer be tampered with through the REST API
--  2) the "onboarded" lock on the role can't be undone
--  3) pairing codes: CSPRNG codes for new accounts, daily cap on guesses
--  4) size / date / volume limits on user-written rows, message flood limit
--  5) coins are only paid when the claimed action really happened

alter table public.pairs add column if not exists label text;

-- ---------------------------------------------------------------- 1) pairs: only pending -> active, nothing else
create or replace function public.pairs_guard() returns trigger
language plpgsql as $$
begin
  if auth.uid() is null then return new; end if;                       -- SQL editor / service role
  if new.id is distinct from old.id or new.her_id is distinct from old.her_id
     or new.partner_id is distinct from old.partner_id or new.created_at is distinct from old.created_at then
    raise exception 'immutable_field';
  end if;
  if new.status is distinct from old.status and not (old.status = 'pending' and new.status = 'active') then
    raise exception 'bad_status';
  end if;
  if new.label is not null and char_length(new.label) > 20 then raise exception 'label_too_long'; end if;
  return new;
end $$;
drop trigger if exists pairs_guard on public.pairs;
create trigger pairs_guard before update on public.pairs for each row execute function public.pairs_guard();

-- ---------------------------------------------------------------- 1b) messages: the receiver may only mark as read
create or replace function public.messages_guard() returns trigger
language plpgsql as $$
begin
  if auth.uid() is null then return new; end if;
  if new.id is distinct from old.id or new.pair_id is distinct from old.pair_id or new.from_id is distinct from old.from_id
     or new.to_id is distinct from old.to_id or new.kind is distinct from old.kind or new.body is distinct from old.body
     or new.created_at is distinct from old.created_at then
    raise exception 'immutable_field';
  end if;
  if old.read_at is not null and new.read_at is distinct from old.read_at then raise exception 'immutable_field'; end if;
  return new;
end $$;
do $$ begin
  if to_regclass('public.messages') is not null then
    drop trigger if exists messages_guard on public.messages;
    create trigger messages_guard before update on public.messages for each row execute function public.messages_guard();
  end if;
end $$;

-- flood limit + shape on insert
create or replace function public.messages_limit() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if char_length(new.kind) > 20 then raise exception 'bad_kind'; end if;
  if (select count(*) from public.messages where from_id = new.from_id and created_at > now() - interval '10 minutes') >= 40 then
    raise exception 'too_many_messages';
  end if;
  return new;
end $$;
do $$ begin
  if to_regclass('public.messages') is not null then
    drop trigger if exists messages_limit on public.messages;
    create trigger messages_limit before insert on public.messages for each row execute function public.messages_limit();
  end if;
end $$;

-- ---------------------------------------------------------------- 2) profiles guard: "onboarded" can't be switched back off
create or replace function public.profiles_guard() returns trigger
language plpgsql as $$
begin
  if auth.uid() is null then return new; end if;
  if new.id is distinct from old.id then raise exception 'immutable_field'; end if;
  if new.pair_code is distinct from old.pair_code then raise exception 'immutable_field'; end if;
  if new.created_at is distinct from old.created_at then raise exception 'immutable_field'; end if;
  if old.onboarded and not new.onboarded then raise exception 'role_locked'; end if;
  if old.onboarded and old.role is not null and new.role is distinct from old.role then raise exception 'role_locked'; end if;
  return new;
end $$;

-- ---------------------------------------------------------------- 3) pairing codes
create or replace function public.new_pair_code() returns text
language plpgsql volatile as $$
declare alphabet constant text := 'ABCDEFGHJKMNPQRSTUVWXYZ23456789'; b bytea; out text := ''; i int;
begin
  b := decode(replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', ''), 'hex');
  for i in 0..7 loop out := out || substr(alphabet, 1 + (get_byte(b, i) % length(alphabet)), 1); end loop;
  return out;
end $$;
revoke all on function public.new_pair_code() from public, anon, authenticated;

create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = public as $$
declare tries int := 0;
begin
  loop
    begin
      insert into public.profiles (id, pair_code) values (new.id, public.new_pair_code());
      exit;
    exception when unique_violation then
      tries := tries + 1;
      if tries > 5 then raise; end if;
    end;
  end loop;
  return new;
end $$;

create or replace function public.request_pair_v2(p_code text) returns text
language plpgsql security definer set search_path = public as $$
declare her uuid;
begin
  if auth.uid() is null then return 'not_authenticated'; end if;
  delete from public.pair_attempts where user_id = auth.uid() and at < now() - interval '1 day';
  if (select count(*) from public.pair_attempts where user_id = auth.uid() and at > now() - interval '10 minutes') >= 8
     or (select count(*) from public.pair_attempts where user_id = auth.uid()) >= 30 then
    return 'too_many_attempts';
  end if;
  insert into public.pair_attempts (user_id) values (auth.uid());
  select id into her from public.profiles where pair_code = upper(trim(p_code)) and role = 'her';
  if her is null then return 'invalid_code'; end if;
  if her = auth.uid() then return 'self_code'; end if;
  insert into public.pairs (her_id, partner_id) values (her, auth.uid()) on conflict do nothing;
  return 'ok';
end $$;
revoke all on function public.request_pair_v2(text) from public, anon;
grant execute on function public.request_pair_v2(text) to authenticated;

-- ---------------------------------------------------------------- 4) limits on what a user can store
create or replace function public.row_limits() returns trigger
language plpgsql security definer set search_path = public as $$
declare n bigint;
begin
  if new.day < date '2000-01-01' or new.day > current_date + 7 then raise exception 'bad_day'; end if;
  execute format('select count(*) from public.%I where user_id = $1', tg_table_name) into n using new.user_id;
  if n >= 6000 then raise exception 'too_many_rows'; end if;
  return new;
end $$;
do $$
declare t text;
begin
  foreach t in array array['period_logs','daily_logs','notes','health_logs','private_logs'] loop
    continue when to_regclass('public.' || t) is null;
    execute format('drop trigger if exists row_limits on public.%I', t);
    execute format('create trigger row_limits before insert on public.%I for each row execute function public.row_limits()', t);
  end loop;
end $$;

do $$ begin
  if to_regclass('public.daily_logs') is not null and not exists (select 1 from pg_constraint where conname = 'daily_logs_arrays') then
    alter table public.daily_logs add constraint daily_logs_arrays check (
      coalesce(array_length(symptoms, 1), 0) <= 40 and octet_length(array_to_string(symptoms, ',')) <= 1000) not valid;
    if exists (select 1 from information_schema.columns where table_schema = 'public' and table_name = 'daily_logs' and column_name = 'moods') then
      alter table public.daily_logs add constraint daily_logs_moods check (
        coalesce(array_length(moods, 1), 0) <= 40 and octet_length(array_to_string(moods, ',')) <= 1000) not valid;
    end if;
  end if;
  if to_regclass('public.private_logs') is not null and not exists (select 1 from pg_constraint where conname = 'private_logs_arrays') then
    alter table public.private_logs add constraint private_logs_arrays check (
      coalesce(array_length(medicines, 1), 0) <= 40 and octet_length(array_to_string(medicines, ',')) <= 2000) not valid;
  end if;
  if not exists (select 1 from pg_constraint where conname = 'profiles_text_len') then
    alter table public.profiles add constraint profiles_text_len check (name is null or char_length(name) <= 60) not valid;
  end if;
end $$;

-- ---------------------------------------------------------------- 5) coins only for real actions
do $mig$
begin
  if to_regclass('public.home_state') is null
     or not exists (select 1 from information_schema.columns where table_schema = 'public' and table_name = 'daily_logs' and column_name = 'moods') then
    raise notice 'skipping home_reward hardening: run migrations_006..008 first, then run this file again';
    return;
  end if;
  execute $fn$
create or replace function public.home_reward(p_kind text, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare
  me uuid := auth.uid(); pid uuid := public.home_pair(); s public.home_state; d date := public.home_day(p_day);
  dkey text := d::text; dayc jsonb; mine jsonb; paid jsonb; gain int := 0; r record;
  login_n int := 0; msg_n int := 0; mood_n int := 0; decor_n int := 0;
  log_users text[] := '{}'; msg_users text[] := '{}'; care boolean := false; u text; v text;
begin
  if me is null then raise exception 'not_signed_in'; end if;
  if pid is null then raise exception 'no_pair'; end if;
  if p_kind not in ('login','log','mood','msg','decor') then raise exception 'bad_kind'; end if;
  perform public.home_ensure(pid);
  select * into s from public.home_state where pair_id = pid for update;
  dayc := coalesce(s.claims -> dkey, '{}'::jsonb);
  mine := coalesce(dayc -> me::text, '{}'::jsonb);
  paid := coalesce(dayc -> 'paid', '[]'::jsonb);

  if p_kind = 'login' then
    if coalesce((mine ->> 'login')::int, 0) = 0 then
      mine := mine || '{"login":1}'::jsonb; gain := 25;
      if s.last_active is null or d > s.last_active then
        if s.last_active = d - 1 then s.streak := s.streak + 1; else s.streak := 1; end if;
        s.last_active := d;
        gain := gain + least(s.streak, 7) * 4;
        if s.streak % 7 = 0 then gain := gain + 100; end if;
      end if;
    end if;
  elsif p_kind = 'log' then
    if coalesce((mine ->> 'log')::int, 0) = 0
       and exists (select 1 from public.daily_logs l where l.user_id = me and l.day between d - 1 and d + 1) then mine := mine || '{"log":1}'::jsonb; gain := 30; end if;
  elsif p_kind = 'mood' then
    if coalesce((mine ->> 'mood')::int, 0) = 0
       and exists (select 1 from public.daily_logs l where l.user_id = me and l.day between d - 1 and d + 1
                   and (l.mood is not null or coalesce(array_length(l.moods, 1), 0) > 0)) then mine := mine || '{"mood":1}'::jsonb; gain := 25; end if;
  elsif p_kind = 'decor' then
    if coalesce((mine ->> 'decor')::int, 0) = 0 then mine := mine || '{"decor":1}'::jsonb; gain := 20; end if;
  else
    if coalesce((mine ->> 'msg')::int, 0) = 0
       and exists (select 1 from public.messages m where m.from_id = me and m.created_at > now() - interval '36 hours') then mine := mine || '{"msg":1}'::jsonb; gain := 20; end if;
  end if;
  dayc := jsonb_set(dayc, array[me::text], mine, true);

  for r in select key, value from jsonb_each(dayc) where key <> 'paid' loop
    if coalesce((r.value ->> 'login')::int, 0) > 0 then login_n := login_n + 1; end if;
    if coalesce((r.value ->> 'msg')::int, 0) > 0 then msg_n := msg_n + 1; msg_users := msg_users || r.key; end if;
    if coalesce((r.value ->> 'mood')::int, 0) > 0 then mood_n := mood_n + 1; end if;
    if coalesce((r.value ->> 'decor')::int, 0) > 0 then decor_n := decor_n + 1; end if;
    if coalesce((r.value ->> 'log')::int, 0) > 0 or coalesce((r.value ->> 'mood')::int, 0) > 0 then log_users := log_users || r.key; end if;
  end loop;
  foreach u in array log_users loop foreach v in array msg_users loop if u <> v then care := true; end if; end loop; end loop;
  if login_n >= 2 and not (paid ? 'm_login') then gain := gain + 30; paid := paid || '"m_login"'::jsonb; end if;
  if msg_n >= 2 and not (paid ? 'm_msg') then gain := gain + 30; paid := paid || '"m_msg"'::jsonb; end if;
  if care and not (paid ? 'm_care') then gain := gain + 40; paid := paid || '"m_care"'::jsonb; end if;
  if mood_n >= 2 and not (paid ? 'm_mood') then gain := gain + 40; paid := paid || '"m_mood"'::jsonb; end if;
  if decor_n >= 2 and not (paid ? 'm_decor') then gain := gain + 30; paid := paid || '"m_decor"'::jsonb; end if;
  dayc := jsonb_set(dayc, '{paid}', paid, true);

  update public.home_state set
    coins = coins + gain, earned_total = earned_total + gain, streak = s.streak, last_active = s.last_active,
    claims = jsonb_set(
      coalesce((select jsonb_object_agg(k, val) from jsonb_each(claims) as t(k, val) where k >= (d - 3)::text), '{}'::jsonb),
      array[dkey], dayc, true),
    version = version + 1, updated_at = now()
  where pair_id = pid;
  return public.home_json(pid, d) || jsonb_build_object('gain', gain);
end $$;
  $fn$;
  revoke all on function public.home_reward(text, date) from public, anon;
  grant execute on function public.home_reward(text, date) to authenticated;
end
$mig$;
