-- Luna "خونه‌مون" v2: more tasks, every reward >= 20 coins, quick message/reaction paid once a day,
-- the partner can log a daily mood too (and her side can read it).   Safe to run more than once.
-- The wallet was already ONE shared pot per pair (home_state.coins); nothing to merge there.

-- her can read the partner's daily mood (the partner could already read hers when she shares)
drop policy if exists dl_her_reads_partner on public.daily_logs;
create policy dl_her_reads_partner on public.daily_logs for select using (
  exists (select 1 from public.pairs p
          where p.partner_id = daily_logs.user_id and p.her_id = auth.uid() and p.status = 'active')
);

-- kinds:  login (once a day + streak bonus)  log  mood  msg (message / quick reaction, ONCE a day)  decor (moved or placed a piece)
-- personal rewards:  login 25 (+4 per streak day up to 7, +100 on every 7th)   log 30   mood 25   msg 20   decor 20
-- shared missions (paid once a day to the shared pot):
--   m_login both opened the app +30   m_msg both sent something +30   m_care one logged, the other sent +40
--   m_mood  both logged a mood +40    m_decor both decorated +30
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
    if coalesce((mine ->> 'log')::int, 0) = 0 then mine := mine || '{"log":1}'::jsonb; gain := 30; end if;
  elsif p_kind = 'mood' then
    if coalesce((mine ->> 'mood')::int, 0) = 0 then mine := mine || '{"mood":1}'::jsonb; gain := 25; end if;
  elsif p_kind = 'decor' then
    if coalesce((mine ->> 'decor')::int, 0) = 0 then mine := mine || '{"decor":1}'::jsonb; gain := 20; end if;
  else
    if coalesce((mine ->> 'msg')::int, 0) = 0 then mine := mine || '{"msg":1}'::jsonb; gain := 20; end if;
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
