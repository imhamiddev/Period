-- Luna "خونه‌مون": the shared 3D home of a connected pair, with coins.   Safe to run more than once.
--
-- Everything is changed only through the functions below (security definer), so a client can never
-- hand itself coins or items: prices and rewards are decided here.  Both partners of an ACTIVE pair
-- read the same row.  Run this once in the Supabase SQL editor (after migrations 001..006).

-- ---------------------------------------------------------------- shop prices (generated, see gen_house_sql.py)
create table if not exists public.home_catalog (
  id text primary key,
  price int not null check (price >= 0),
  kind text not null check (kind in ('floor','rug','wall','paint','tile'))
);
alter table public.home_catalog enable row level security;
drop policy if exists hc_read on public.home_catalog;
create policy hc_read on public.home_catalog for select to authenticated using (true);

insert into public.home_catalog (id, price, kind) values
  ('sofa_pink', 120, 'floor'),
  ('sofa_blue', 120, 'floor'),
  ('sofa_mint', 120, 'floor'),
  ('armchair_yellow', 70, 'floor'),
  ('beanbag_lilac', 45, 'floor'),
  ('coffee_table', 45, 'floor'),
  ('tv_stand', 140, 'floor'),
  ('bookshelf', 90, 'floor'),
  ('floor_lamp', 40, 'floor'),
  ('plant_big', 45, 'floor'),
  ('plant_small', 20, 'floor'),
  ('cat_orange', 220, 'floor'),
  ('bed_pink', 160, 'floor'),
  ('bed_blue', 160, 'floor'),
  ('nightstand', 30, 'floor'),
  ('wardrobe', 100, 'floor'),
  ('desk', 70, 'floor'),
  ('desk_chair', 35, 'floor'),
  ('fridge', 110, 'floor'),
  ('counter', 130, 'floor'),
  ('dining_table', 80, 'floor'),
  ('chair_wood', 25, 'floor'),
  ('rug_round_pink', 50, 'rug'),
  ('rug_rect_blue', 60, 'rug'),
  ('aquarium', 180, 'floor'),
  ('teddy', 55, 'floor'),
  ('gift_box', 30, 'floor'),
  ('frame_art', 40, 'wall'),
  ('frame_heart', 35, 'wall'),
  ('window_day', 70, 'wall'),
  ('wall_clock', 30, 'wall'),
  ('wall_shelf', 40, 'wall'),
  ('mirror_round', 45, 'wall'),
  ('string_lights', 55, 'wall'),
  ('wall_cream', 0, 'paint'),
  ('wall_pink', 40, 'paint'),
  ('wall_mint', 40, 'paint'),
  ('wall_sky', 40, 'paint'),
  ('wall_lilac', 40, 'paint'),
  ('wall_stripe', 60, 'paint'),
  ('floor_wood', 0, 'tile'),
  ('floor_darkwood', 50, 'tile'),
  ('floor_checker', 60, 'tile'),
  ('floor_carpet_pink', 70, 'tile'),
  ('floor_stone', 50, 'tile'),
  ('sofa_yellow', 120, 'floor'),
  ('sofa_lilac', 120, 'floor'),
  ('sofa_coral', 130, 'floor'),
  ('armchair_pink', 70, 'floor'),
  ('armchair_mint', 70, 'floor'),
  ('armchair_sky', 70, 'floor'),
  ('beanbag_pink', 45, 'floor'),
  ('beanbag_mint', 45, 'floor'),
  ('beanbag_sky', 45, 'floor'),
  ('cat_gray', 220, 'floor'),
  ('cat_white', 240, 'floor'),
  ('cat_black', 240, 'floor'),
  ('bed_mint', 160, 'floor'),
  ('bed_lilac', 160, 'floor'),
  ('bed_yellow', 160, 'floor'),
  ('chair_blue', 35, 'floor'),
  ('chair_mint', 35, 'floor'),
  ('teddy_white', 55, 'floor'),
  ('teddy_pink', 60, 'floor'),
  ('gift_blue', 30, 'floor'),
  ('gift_lilac', 30, 'floor'),
  ('rug_round_lilac', 50, 'rug'),
  ('rug_round_mint', 50, 'rug'),
  ('rug_rect_pink', 60, 'rug'),
  ('rug_rect_yellow', 60, 'rug'),
  ('window_sky', 70, 'wall'),
  ('window_mint', 70, 'wall'),
  ('wall_peach', 40, 'paint'),
  ('wall_butter', 40, 'paint'),
  ('wall_gray', 40, 'paint'),
  ('wall_stripe_blue', 60, 'paint'),
  ('wall_stripe_mint', 60, 'paint'),
  ('floor_whitewood', 50, 'tile'),
  ('floor_checker_blue', 60, 'tile'),
  ('floor_checker_mint', 60, 'tile'),
  ('floor_carpet_blue', 70, 'tile'),
  ('floor_carpet_mint', 70, 'tile'),
  ('floor_marble', 90, 'tile')
on conflict (id) do update set price = excluded.price, kind = excluded.kind;

-- ---------------------------------------------------------------- the shared home
create table if not exists public.home_state (
  pair_id uuid primary key references public.pairs(id) on delete cascade,
  coins int not null default 0 check (coins >= 0),
  inventory jsonb not null default '{}',   -- item id -> how many are owned
  layout jsonb not null default '{}',      -- placed instance id -> {i, x, z, r}
  theme jsonb not null default '{"wall":"wall_cream","floor":"floor_wood"}',
  streak int not null default 0,
  last_active date,
  claims jsonb not null default '{}',      -- day -> {user id -> what was rewarded, paid -> missions paid} (last few days only)
  earned_total int not null default 0,
  version int not null default 0,
  updated_at timestamptz not null default now()
);
alter table public.home_state enable row level security;
drop policy if exists hs_members on public.home_state;
create policy hs_members on public.home_state for select to authenticated using (
  exists (select 1 from public.pairs p where p.id = home_state.pair_id and p.status = 'active'
          and (p.her_id = auth.uid() or p.partner_id = auth.uid()))
);
-- no insert/update/delete policies on purpose: only the functions below write.

-- ---------------------------------------------------------------- helpers
create or replace function public.home_pair() returns uuid
language sql stable security definer set search_path = public as $$
  select id from public.pairs
  where status = 'active' and (her_id = auth.uid() or partner_id = auth.uid())
  order by created_at limit 1
$$;

create or replace function public.home_ensure(p_pair uuid) returns void
language sql security definer set search_path = public as $$
  insert into public.home_state (pair_id, coins, inventory, layout)
  values (p_pair, 150, '{"sofa_pink":1,"plant_small":1,"frame_heart":1,"rug_round_pink":1}'::jsonb, '{"st1":{"i":"sofa_pink","x":3.5,"z":0.5,"r":0},"st2":{"i":"rug_round_pink","x":3.5,"z":3.5,"r":0},"st3":{"i":"plant_small","x":6.5,"z":0.5,"r":0},"st4":{"i":"frame_heart","x":3.5,"z":0,"r":0}}'::jsonb)
  on conflict (pair_id) do nothing
$$;

create or replace function public.home_json(p_pair uuid, p_day date) returns jsonb
language plpgsql security definer set search_path = public as $$
declare s public.home_state;
begin
  select * into s from public.home_state where pair_id = p_pair;
  return jsonb_build_object(
    'pair_id', p_pair, 'you', auth.uid(), 'coins', s.coins, 'inventory', s.inventory, 'layout', s.layout,
    'theme', s.theme, 'streak', s.streak, 'earned_total', s.earned_total, 'version', s.version,
    'today', coalesce(s.claims -> p_day::text, '{}'::jsonb), 'day', p_day);
end $$;

create or replace function public.home_day(p_day date) returns date
language sql stable as $$
  select case when p_day is null or abs(p_day - current_date) > 1 then current_date else p_day end
$$;

-- ---------------------------------------------------------------- read
create or replace function public.home_get(p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair();
begin
  if auth.uid() is null then raise exception 'not_signed_in'; end if;
  if pid is null then raise exception 'no_pair'; end if;
  perform public.home_ensure(pid);
  return public.home_json(pid, public.home_day(p_day));
end $$;

-- ---------------------------------------------------------------- coins
-- kinds:  login (once a day, + streak bonus)   log (once a day)   msg (message / quick reaction, 5 a day)
-- shared missions of the day (paid once, to the shared pot):
--   m_login  both opened the app           +12
--   m_msg    both sent something           +15
--   m_care   one logged, the other sent    +20
create or replace function public.home_reward(p_kind text, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare
  me uuid := auth.uid(); pid uuid := public.home_pair(); s public.home_state; d date := public.home_day(p_day);
  dkey text := d::text; dayc jsonb; mine jsonb; paid jsonb; gain int := 0; n int; r record;
  login_n int := 0; msg_n int := 0; log_users text[] := '{}'; msg_users text[] := '{}'; care boolean := false; u text; v text;
begin
  if me is null then raise exception 'not_signed_in'; end if;
  if pid is null then raise exception 'no_pair'; end if;
  if p_kind not in ('login','log','msg') then raise exception 'bad_kind'; end if;
  perform public.home_ensure(pid);
  select * into s from public.home_state where pair_id = pid for update;
  dayc := coalesce(s.claims -> dkey, '{}'::jsonb);
  mine := coalesce(dayc -> me::text, '{}'::jsonb);
  paid := coalesce(dayc -> 'paid', '[]'::jsonb);

  if p_kind = 'login' then
    if coalesce((mine ->> 'login')::int, 0) = 0 then
      mine := mine || '{"login":1}'::jsonb; gain := 10;
      if s.last_active is null or d > s.last_active then
        if s.last_active = d - 1 then s.streak := s.streak + 1; else s.streak := 1; end if;
        s.last_active := d;
        gain := gain + least(s.streak, 7) * 2;
        if s.streak % 7 = 0 then gain := gain + 50; end if;
      end if;
    end if;
  elsif p_kind = 'log' then
    if coalesce((mine ->> 'log')::int, 0) = 0 then mine := mine || '{"log":1}'::jsonb; gain := 6; end if;
  else
    n := coalesce((mine ->> 'msg')::int, 0);
    if n < 5 then mine := jsonb_set(mine, '{msg}', to_jsonb(n + 1)); gain := 2; end if;
  end if;
  dayc := jsonb_set(dayc, array[me::text], mine, true);

  for r in select key, value from jsonb_each(dayc) where key <> 'paid' loop
    if coalesce((r.value ->> 'login')::int, 0) > 0 then login_n := login_n + 1; end if;
    if coalesce((r.value ->> 'msg')::int, 0) > 0 then msg_n := msg_n + 1; msg_users := msg_users || r.key; end if;
    if coalesce((r.value ->> 'log')::int, 0) > 0 then log_users := log_users || r.key; end if;
  end loop;
  foreach u in array log_users loop foreach v in array msg_users loop if u <> v then care := true; end if; end loop; end loop;
  if login_n >= 2 and not (paid ? 'm_login') then gain := gain + 12; paid := paid || '"m_login"'::jsonb; end if;
  if msg_n >= 2 and not (paid ? 'm_msg') then gain := gain + 15; paid := paid || '"m_msg"'::jsonb; end if;
  if care and not (paid ? 'm_care') then gain := gain + 20; paid := paid || '"m_care"'::jsonb; end if;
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

-- ---------------------------------------------------------------- shop
create or replace function public.home_buy(p_item text, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair(); s public.home_state; c public.home_catalog; have int;
begin
  if pid is null then raise exception 'no_pair'; end if;
  select * into c from public.home_catalog where id = p_item;
  if not found then raise exception 'unknown_item'; end if;
  perform public.home_ensure(pid);
  select * into s from public.home_state where pair_id = pid for update;
  have := coalesce((s.inventory ->> p_item)::int, 0);
  if c.kind in ('paint','tile') and have > 0 then raise exception 'already_owned'; end if;
  if have >= 12 then raise exception 'too_many'; end if;
  if s.coins < c.price then raise exception 'not_enough_coins'; end if;
  update public.home_state set coins = coins - c.price, inventory = jsonb_set(inventory, array[p_item], to_jsonb(have + 1), true),
    version = version + 1, updated_at = now() where pair_id = pid;
  return public.home_json(pid, public.home_day(p_day));
end $$;

create or replace function public.home_sell(p_item text, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair(); s public.home_state; c public.home_catalog; have int; placed int;
begin
  if pid is null then raise exception 'no_pair'; end if;
  select * into c from public.home_catalog where id = p_item;
  if not found or c.kind in ('paint','tile') then raise exception 'unknown_item'; end if;
  select * into s from public.home_state where pair_id = pid for update;
  have := coalesce((s.inventory ->> p_item)::int, 0);
  select count(*) into placed from jsonb_each(s.layout) where value ->> 'i' = p_item;
  if have - placed <= 0 then raise exception 'nothing_to_sell'; end if;
  update public.home_state set coins = coins + (c.price / 2),
    inventory = case when have - 1 = 0 then inventory - p_item else jsonb_set(inventory, array[p_item], to_jsonb(have - 1)) end,
    version = version + 1, updated_at = now() where pair_id = pid;
  return public.home_json(pid, public.home_day(p_day));
end $$;

-- ---------------------------------------------------------------- decorating (both can do it at the same time: one key per piece)
create or replace function public.home_put(p_uid text, p_item text, p_x numeric, p_z numeric, p_r int, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair(); s public.home_state; c public.home_catalog; ex jsonb; placed int;
begin
  if pid is null then raise exception 'no_pair'; end if;
  if p_uid !~ '^[a-z0-9]{3,16}$' then raise exception 'bad_uid'; end if;
  if p_r not in (0, 90, 180, 270) or p_x < 0 or p_x > 8 or p_z < 0 or p_z > 8 then raise exception 'bad_position'; end if;
  select * into c from public.home_catalog where id = p_item;
  if not found or c.kind not in ('floor','rug','wall') then raise exception 'not_placeable'; end if;
  select * into s from public.home_state where pair_id = pid for update;
  ex := s.layout -> p_uid;
  if ex is null then
    select count(*) into placed from jsonb_each(s.layout) where value ->> 'i' = p_item;
    if placed >= coalesce((s.inventory ->> p_item)::int, 0) then raise exception 'not_owned'; end if;
    if (select count(*) from jsonb_each(s.layout)) >= 80 then raise exception 'too_many'; end if;
  elsif ex ->> 'i' <> p_item then
    raise exception 'bad_item';
  end if;
  update public.home_state set layout = jsonb_set(layout, array[p_uid], jsonb_build_object('i', p_item, 'x', p_x, 'z', p_z, 'r', p_r), true),
    version = version + 1, updated_at = now() where pair_id = pid;
  return public.home_json(pid, public.home_day(p_day));
end $$;

create or replace function public.home_remove(p_uid text, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair();
begin
  if pid is null then raise exception 'no_pair'; end if;
  update public.home_state set layout = layout - p_uid, version = version + 1, updated_at = now() where pair_id = pid;
  return public.home_json(pid, public.home_day(p_day));
end $$;

create or replace function public.home_theme(p_item text, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair(); s public.home_state; c public.home_catalog;
begin
  if pid is null then raise exception 'no_pair'; end if;
  select * into c from public.home_catalog where id = p_item and kind in ('paint','tile');
  if not found then raise exception 'unknown_item'; end if;
  select * into s from public.home_state where pair_id = pid for update;
  if c.price > 0 and coalesce((s.inventory ->> p_item)::int, 0) = 0 then raise exception 'not_owned'; end if;
  update public.home_state set theme = jsonb_set(theme, array[case c.kind when 'paint' then 'wall' else 'floor' end], to_jsonb(p_item), true),
    version = version + 1, updated_at = now() where pair_id = pid;
  return public.home_json(pid, public.home_day(p_day));
end $$;

-- ---------------------------------------------------------------- who may call what
revoke all on function public.home_pair(), public.home_ensure(uuid), public.home_json(uuid, date), public.home_day(date) from public, anon, authenticated;
revoke all on function public.home_get(date), public.home_reward(text, date), public.home_buy(text, date), public.home_sell(text, date),
  public.home_put(text, text, numeric, numeric, int, date), public.home_remove(text, date), public.home_theme(text, date) from public, anon;
grant execute on function public.home_get(date), public.home_reward(text, date), public.home_buy(text, date), public.home_sell(text, date),
  public.home_put(text, text, numeric, numeric, int, date), public.home_remove(text, date), public.home_theme(text, date) to authenticated;
