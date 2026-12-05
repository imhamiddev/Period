#!/usr/bin/env python3
"""Regenerates supabase/migrations_007_house.sql, migrations_014_house_world.sql and migrations_015_house_merge.sql from
app/src/main/assets/house/catalog.json (shop prices, room types and land prices live in one place: the catalog;
HouseCatalogTest checks the files agree). The catalog itself is built by gen_house_catalog.py.

    python3 supabase/gen_house_catalog.py && python3 supabase/gen_house_sql.py
"""
import json, pathlib

root = pathlib.Path(__file__).resolve().parent.parent
cat = json.loads((root / "app/src/main/assets/house/catalog.json").read_text(encoding="utf-8"))
rows = ",\n".join(f"  ('{i['id']}', {i['price']}, '{i['kind']}')" for i in cat["items"])
starter = cat["starter"]
inv = json.dumps(starter["inventory"], separators=(",", ":"))
lay = json.dumps(starter["layout"], separators=(",", ":"))

sql = f"""-- Luna "خونه‌مون": the shared 3D home of a connected pair, with coins.   Safe to run more than once.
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
{rows}
on conflict (id) do update set price = excluded.price, kind = excluded.kind;

-- ---------------------------------------------------------------- the shared home
create table if not exists public.home_state (
  pair_id uuid primary key references public.pairs(id) on delete cascade,
  coins int not null default 0 check (coins >= 0),
  inventory jsonb not null default '{{}}',   -- item id -> how many are owned
  layout jsonb not null default '{{}}',      -- placed instance id -> {{i, x, z, r}}
  theme jsonb not null default '{{"wall":"wall_cream","floor":"floor_wood"}}',
  streak int not null default 0,
  last_active date,
  claims jsonb not null default '{{}}',      -- day -> {{user id -> what was rewarded, paid -> missions paid}} (last few days only)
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
  values (p_pair, {starter['coins']}, '{inv}'::jsonb, '{lay}'::jsonb)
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
    'today', coalesce(s.claims -> p_day::text, '{{}}'::jsonb), 'day', p_day);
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
  login_n int := 0; msg_n int := 0; log_users text[] := '{{}}'; msg_users text[] := '{{}}'; care boolean := false; u text; v text;
begin
  if me is null then raise exception 'not_signed_in'; end if;
  if pid is null then raise exception 'no_pair'; end if;
  if p_kind not in ('login','log','msg') then raise exception 'bad_kind'; end if;
  perform public.home_ensure(pid);
  select * into s from public.home_state where pair_id = pid for update;
  dayc := coalesce(s.claims -> dkey, '{{}}'::jsonb);
  mine := coalesce(dayc -> me::text, '{{}}'::jsonb);
  paid := coalesce(dayc -> 'paid', '[]'::jsonb);

  if p_kind = 'login' then
    if coalesce((mine ->> 'login')::int, 0) = 0 then
      mine := mine || '{{"login":1}}'::jsonb; gain := 10;
      if s.last_active is null or d > s.last_active then
        if s.last_active = d - 1 then s.streak := s.streak + 1; else s.streak := 1; end if;
        s.last_active := d;
        gain := gain + least(s.streak, 7) * 2;
        if s.streak % 7 = 0 then gain := gain + 50; end if;
      end if;
    end if;
  elsif p_kind = 'log' then
    if coalesce((mine ->> 'log')::int, 0) = 0 then mine := mine || '{{"log":1}}'::jsonb; gain := 6; end if;
  else
    n := coalesce((mine ->> 'msg')::int, 0);
    if n < 5 then mine := jsonb_set(mine, '{{msg}}', to_jsonb(n + 1)); gain := 2; end if;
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
  dayc := jsonb_set(dayc, '{{paid}}', paid, true);

  update public.home_state set
    coins = coins + gain, earned_total = earned_total + gain, streak = s.streak, last_active = s.last_active,
    claims = jsonb_set(
      coalesce((select jsonb_object_agg(k, val) from jsonb_each(claims) as t(k, val) where k >= (d - 3)::text), '{{}}'::jsonb),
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
  if p_uid !~ '^[a-z0-9]{{3,16}}$' then raise exception 'bad_uid'; end if;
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
"""
(root / "supabase/migrations_007_house.sql").write_text(sql, encoding="utf-8")
print("wrote", len(sql), "bytes,", len(cat["items"]), "items")


# ====================================================================== 014: the bigger home
rt_rows = ",\n".join(f"  ('{r['id']}', {r['price']}, '{r['wall']}', '{r['floor']}')" for r in cat["rooms"])
w = cat["world"]
G = 5; PL = 8
tpl = r"""-- 014: "خونه‌مون" gets bigger (v2.18.0): rooms side by side on a 5 x 5 map of plots, new shop pieces.
-- Generated by supabase/gen_house_sql.py from the app's catalog.json. Safe to run more than once.
-- Run it once in Supabase -> SQL Editor, after migrations_007 (and 008..013). Until you do, the app shows the old single room
-- and asks you to run this file when you open "ساخت".
--
-- The map: plot "c,r" (c = column, r = row, both 0..4) covers x in [c*8, c*8+8) and z in [r*8, r*8+8).  The first room is
-- plot "0,0", so every home made before this file keeps its layout.  A plot is bare land ('yard') or a built room.

-- ---------------------------------------------------------------- new shop prices (all pieces; the old ones are updated, not duplicated)
insert into public.home_catalog (id, price, kind) values
@@ROWS@@
on conflict (id) do update set price = excluded.price, kind = excluded.kind;

-- ---------------------------------------------------------------- the map
alter table public.home_state add column if not exists rooms jsonb not null default '{}'::jsonb;
alter table public.home_state alter column rooms set default '{"0,0":{"t":"hall","wall":"wall_cream","floor":"floor_wood"}}'::jsonb;
update public.home_state
  set rooms = jsonb_build_object('0,0', jsonb_build_object('t', 'hall',
        'wall', coalesce(theme ->> 'wall', 'wall_cream'), 'floor', coalesce(theme ->> 'floor', 'floor_wood')))
  where rooms = '{}'::jsonb;

create table if not exists public.home_room_types (
  id text primary key,
  price int not null check (price >= 0),
  wall text not null,
  floor text not null
);
alter table public.home_room_types enable row level security;
drop policy if exists hrt_read on public.home_room_types;
create policy hrt_read on public.home_room_types for select to authenticated using (true);
insert into public.home_room_types (id, price, wall, floor) values
@@ROOMS@@
on conflict (id) do update set price = excluded.price, wall = excluded.wall, floor = excluded.floor;

-- ---------------------------------------------------------------- state answer now carries the rooms
create or replace function public.home_json(p_pair uuid, p_day date) returns jsonb
language plpgsql security definer set search_path = public as $$
declare s public.home_state;
begin
  select * into s from public.home_state where pair_id = p_pair;
  return jsonb_build_object(
    'pair_id', p_pair, 'you', auth.uid(), 'coins', s.coins, 'inventory', s.inventory, 'layout', s.layout,
    'theme', s.theme, 'rooms', s.rooms, 'streak', s.streak, 'earned_total', s.earned_total, 'version', s.version,
    'today', coalesce(s.claims -> p_day::text, '{}'::jsonb), 'day', p_day);
end $$;

-- ---------------------------------------------------------------- placing: anywhere inside a plot you own
create or replace function public.home_put(p_uid text, p_item text, p_x numeric, p_z numeric, p_r int, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair(); s public.home_state; c public.home_catalog; ex jsonb; placed int; rk text; rt text;
begin
  if pid is null then raise exception 'no_pair'; end if;
  if p_uid !~ '^[a-z0-9]{3,16}$' then raise exception 'bad_uid'; end if;
  if p_r not in (0, 90, 180, 270) or p_x < 0 or p_x >= @@CELLS@@ or p_z < 0 or p_z >= @@CELLS@@ then raise exception 'bad_position'; end if;
  select * into c from public.home_catalog where id = p_item;
  if not found or c.kind not in ('floor','rug','wall') then raise exception 'not_placeable'; end if;
  select * into s from public.home_state where pair_id = pid for update;
  rk := floor(p_x / @@PLOT@@)::int::text || ',' || floor(p_z / @@PLOT@@)::int::text;
  rt := s.rooms -> rk ->> 't';
  if rt is null then raise exception 'no_land'; end if;
  if c.kind = 'wall' and rt = 'yard' then raise exception 'bad_position'; end if;
  ex := s.layout -> p_uid;
  if ex is null then
    select count(*) into placed from jsonb_each(s.layout) where value ->> 'i' = p_item;
    if placed >= coalesce((s.inventory ->> p_item)::int, 0) then raise exception 'not_owned'; end if;
    if (select count(*) from jsonb_each(s.layout)) >= 600 then raise exception 'too_many'; end if;
  elsif ex ->> 'i' <> p_item then
    raise exception 'bad_item';
  end if;
  update public.home_state set layout = jsonb_set(layout, array[p_uid], jsonb_build_object('i', p_item, 'x', p_x, 'z', p_z, 'r', p_r), true),
    version = version + 1, updated_at = now() where pair_id = pid;
  return public.home_json(pid, public.home_day(p_day));
end $$;

-- ---------------------------------------------------------------- walls and floors, per room
create or replace function public.home_theme(p_item text, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair(); s public.home_state; c public.home_catalog; f text;
begin
  if pid is null then raise exception 'no_pair'; end if;
  select * into c from public.home_catalog where id = p_item and kind in ('paint','tile');
  if not found then raise exception 'unknown_item'; end if;
  select * into s from public.home_state where pair_id = pid for update;
  if c.price > 0 and coalesce((s.inventory ->> p_item)::int, 0) = 0 then raise exception 'not_owned'; end if;
  f := case c.kind when 'paint' then 'wall' else 'floor' end;
  update public.home_state set theme = jsonb_set(theme, array[f], to_jsonb(p_item), true),
    rooms = case when rooms ? '0,0' then jsonb_set(rooms, array['0,0', f], to_jsonb(p_item), true) else rooms end,
    version = version + 1, updated_at = now() where pair_id = pid;
  return public.home_json(pid, public.home_day(p_day));
end $$;

create or replace function public.home_theme_room(p_room text, p_item text, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair(); s public.home_state; c public.home_catalog; f text;
begin
  if pid is null then raise exception 'no_pair'; end if;
  select * into c from public.home_catalog where id = p_item and kind in ('paint','tile');
  if not found then raise exception 'unknown_item'; end if;
  select * into s from public.home_state where pair_id = pid for update;
  if not (s.rooms ? p_room) or (s.rooms -> p_room ->> 't') = 'yard' then raise exception 'bad_room'; end if;
  if c.price > 0 and coalesce((s.inventory ->> p_item)::int, 0) = 0 then raise exception 'not_owned'; end if;
  f := case c.kind when 'paint' then 'wall' else 'floor' end;
  update public.home_state set rooms = jsonb_set(rooms, array[p_room, f], to_jsonb(p_item), true),
    theme = case when p_room = '0,0' then jsonb_set(theme, array[f], to_jsonb(p_item), true) else theme end,
    version = version + 1, updated_at = now() where pair_id = pid;
  return public.home_json(pid, public.home_day(p_day));
end $$;

-- ---------------------------------------------------------------- land: next to a plot you own; price grows with the plots you have
create or replace function public.home_plot_buy(p_room text, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair(); s public.home_state; col int; row int; cnt int; price int; near boolean;
begin
  if pid is null then raise exception 'no_pair'; end if;
  if p_room is null or p_room !~ '^[0-@@LAST@@],[0-@@LAST@@]$' then raise exception 'bad_room'; end if;
  select * into s from public.home_state where pair_id = pid for update;
  if s.rooms ? p_room then raise exception 'plot_taken'; end if;
  col := split_part(p_room, ',', 1)::int; row := split_part(p_room, ',', 2)::int;
  near := s.rooms ? format('%s,%s', col + 1, row) or s.rooms ? format('%s,%s', col - 1, row)
       or s.rooms ? format('%s,%s', col, row + 1) or s.rooms ? format('%s,%s', col, row - 1);
  if not near then raise exception 'plot_far'; end if;
  select count(*) into cnt from jsonb_object_keys(s.rooms);
  price := @@PBASE@@ + @@PSTEP@@ * greatest(cnt - 1, 0);
  if s.coins < price then raise exception 'not_enough_coins'; end if;
  update public.home_state set coins = coins - price, rooms = rooms || jsonb_build_object(p_room, jsonb_build_object('t', 'yard')),
    version = version + 1, updated_at = now() where pair_id = pid;
  return public.home_json(pid, public.home_day(p_day));
end $$;

-- ---------------------------------------------------------------- build (or rebuild) a room on a plot; nothing may stand there
create or replace function public.home_room_build(p_room text, p_type text, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair(); s public.home_state; t public.home_room_types; n int; col int; row int;
begin
  if pid is null then raise exception 'no_pair'; end if;
  select * into t from public.home_room_types where id = p_type;
  if not found then raise exception 'bad_type'; end if;
  select * into s from public.home_state where pair_id = pid for update;
  if p_room is null or not (s.rooms ? p_room) then raise exception 'bad_room'; end if;
  if (s.rooms -> p_room ->> 't') = p_type then raise exception 'bad_type'; end if;
  col := split_part(p_room, ',', 1)::int; row := split_part(p_room, ',', 2)::int;
  select count(*) into n from jsonb_each(s.layout) e
    where floor((e.value ->> 'x')::numeric / @@PLOT@@) = col and floor((e.value ->> 'z')::numeric / @@PLOT@@) = row;
  if n > 0 then raise exception 'plot_not_empty'; end if;
  if s.coins < t.price then raise exception 'not_enough_coins'; end if;
  update public.home_state set coins = coins - t.price,
    rooms = jsonb_set(rooms, array[p_room], jsonb_build_object('t', p_type, 'wall', t.wall, 'floor', t.floor), true),
    theme = case when p_room = '0,0' then jsonb_build_object('wall', t.wall, 'floor', t.floor) else theme end,
    version = version + 1, updated_at = now() where pair_id = pid;
  return public.home_json(pid, public.home_day(p_day));
end $$;

-- ---------------------------------------------------------------- who may call what
revoke all on function public.home_json(uuid, date) from public, anon, authenticated;
revoke all on function public.home_put(text, text, numeric, numeric, int, date), public.home_theme(text, date),
  public.home_theme_room(text, text, date), public.home_plot_buy(text, date), public.home_room_build(text, text, date) from public, anon;
grant execute on function public.home_put(text, text, numeric, numeric, int, date), public.home_theme(text, date),
  public.home_theme_room(text, text, date), public.home_plot_buy(text, date), public.home_room_build(text, text, date) to authenticated;
"""
sql14 = (tpl.replace("@@ROWS@@", rows).replace("@@ROOMS@@", rt_rows).replace("@@CELLS@@", str(G * PL)).replace("@@PLOT@@", str(PL))
         .replace("@@LAST@@", str(G - 1)).replace("@@PBASE@@", str(w["plot_base"])).replace("@@PSTEP@@", str(w["plot_step"])))
(root / "supabase/migrations_014_house_world.sql").write_text(sql14, encoding="utf-8")
print("wrote 014:", len(sql14), "bytes")


# ====================================================================== 015: harder prices + merging plots
tpl15 = r"""-- 015: "خونه‌مون" v2.19.0: everything costs much more, and neighbouring rooms / plots of land can be merged into one.
-- Generated by supabase/gen_house_sql.py from the app's catalog.json. Safe to run more than once.
-- Run it once in Supabase -> SQL Editor, after migrations_014. Until you do, the app still works, but the shop shows the new
-- (higher) prices while the server keeps charging the old ones, and "ادغام" says it is not ready.
--
-- Merging: plot "c,r" has two flags, 'mn' (the wall on its back / north side towards "c,r-1" is gone) and 'mw' (the wall on
-- its west side towards "c-1,r" is gone).  Rooms merge with rooms, bare land with bare land.

-- ---------------------------------------------------------------- prices
insert into public.home_catalog (id, price, kind) values
@@ROWS@@
on conflict (id) do update set price = excluded.price, kind = excluded.kind;

insert into public.home_room_types (id, price, wall, floor) values
@@ROOMS@@
on conflict (id) do update set price = excluded.price, wall = excluded.wall, floor = excluded.floor;

-- land: the second plot costs @@PBASE@@, every later one @@PSTEP@@ more
create or replace function public.home_plot_buy(p_room text, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair(); s public.home_state; col int; row int; cnt int; price int; near boolean;
begin
  if pid is null then raise exception 'no_pair'; end if;
  if p_room is null or p_room !~ '^[0-@@LAST@@],[0-@@LAST@@]$' then raise exception 'bad_room'; end if;
  select * into s from public.home_state where pair_id = pid for update;
  if s.rooms ? p_room then raise exception 'plot_taken'; end if;
  col := split_part(p_room, ',', 1)::int; row := split_part(p_room, ',', 2)::int;
  near := s.rooms ? format('%s,%s', col + 1, row) or s.rooms ? format('%s,%s', col - 1, row)
       or s.rooms ? format('%s,%s', col, row + 1) or s.rooms ? format('%s,%s', col, row - 1);
  if not near then raise exception 'plot_far'; end if;
  select count(*) into cnt from jsonb_object_keys(s.rooms);
  price := @@PBASE@@ + @@PSTEP@@ * greatest(cnt - 1, 0);
  if s.coins < price then raise exception 'not_enough_coins'; end if;
  update public.home_state set coins = coins - price, rooms = rooms || jsonb_build_object(p_room, jsonb_build_object('t', 'yard')),
    version = version + 1, updated_at = now() where pair_id = pid;
  return public.home_json(pid, public.home_day(p_day));
end $$;

-- ---------------------------------------------------------------- build / rebuild: keeps the merge flags of a room that stays a room
create or replace function public.home_room_build(p_room text, p_type text, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair(); s public.home_state; t public.home_room_types; n int; col int; row int;
  was_yard boolean; rec jsonb; rs jsonb;
begin
  if pid is null then raise exception 'no_pair'; end if;
  select * into t from public.home_room_types where id = p_type;
  if not found then raise exception 'bad_type'; end if;
  select * into s from public.home_state where pair_id = pid for update;
  if p_room is null or not (s.rooms ? p_room) then raise exception 'bad_room'; end if;
  if (s.rooms -> p_room ->> 't') = p_type then raise exception 'bad_type'; end if;
  col := split_part(p_room, ',', 1)::int; row := split_part(p_room, ',', 2)::int;
  select count(*) into n from jsonb_each(s.layout) e
    where floor((e.value ->> 'x')::numeric / @@PLOT@@) = col and floor((e.value ->> 'z')::numeric / @@PLOT@@) = row;
  if n > 0 then raise exception 'plot_not_empty'; end if;
  if s.coins < t.price then raise exception 'not_enough_coins'; end if;
  was_yard := (s.rooms -> p_room ->> 't') = 'yard';
  rec := jsonb_build_object('t', p_type, 'wall', t.wall, 'floor', t.floor);
  rs := s.rooms;
  if was_yard then
    -- land that becomes a room can no longer be merged with land: drop every flag that touched it
    rs := (rs #- array[format('%s,%s', col + 1, row), 'mw']) #- array[format('%s,%s', col, row + 1), 'mn'];
  else
    rec := rec || coalesce(((s.rooms -> p_room) - 't' - 'wall' - 'floor'), '{}'::jsonb);
  end if;
  update public.home_state set coins = coins - t.price,
    rooms = jsonb_set(rs, array[p_room], rec, true),
    theme = case when p_room = '0,0' then jsonb_build_object('wall', t.wall, 'floor', t.floor) else theme end,
    version = version + 1, updated_at = now() where pair_id = pid;
  return public.home_json(pid, public.home_day(p_day));
end $$;

-- ---------------------------------------------------------------- merge (costs coins) / split (free) two neighbouring plots
-- p_side 0 = with the plot behind (c, r-1), 1 = with the plot on the left (c-1, r).  p_on true = merge, false = split.
create or replace function public.home_merge(p_room text, p_side int, p_on boolean, p_day date default null) returns jsonb
language plpgsql security definer set search_path = public as $$
declare pid uuid := public.home_pair(); s public.home_state; col int; row int; other text; f text; cur boolean;
begin
  if pid is null then raise exception 'no_pair'; end if;
  if p_room is null or p_room !~ '^[0-@@LAST@@],[0-@@LAST@@]$' or p_side not in (0, 1) then raise exception 'bad_room'; end if;
  select * into s from public.home_state where pair_id = pid for update;
  col := split_part(p_room, ',', 1)::int; row := split_part(p_room, ',', 2)::int;
  other := case p_side when 0 then format('%s,%s', col, row - 1) else format('%s,%s', col - 1, row) end;
  if not (s.rooms ? p_room) or not (s.rooms ? other) then raise exception 'bad_room'; end if;
  if ((s.rooms -> p_room ->> 't') = 'yard') <> ((s.rooms -> other ->> 't') = 'yard') then raise exception 'bad_room'; end if;
  f := case p_side when 0 then 'mn' else 'mw' end;
  cur := coalesce((s.rooms -> p_room ->> f)::boolean, false);
  if coalesce(p_on, false) = cur then return public.home_json(pid, public.home_day(p_day)); end if;
  if p_on then
    if s.coins < @@MPRICE@@ then raise exception 'not_enough_coins'; end if;
    update public.home_state set coins = coins - @@MPRICE@@, rooms = jsonb_set(rooms, array[p_room, f], 'true'::jsonb, true),
      version = version + 1, updated_at = now() where pair_id = pid;
  else
    update public.home_state set rooms = rooms #- array[p_room, f], version = version + 1, updated_at = now() where pair_id = pid;
  end if;
  return public.home_json(pid, public.home_day(p_day));
end $$;

revoke all on function public.home_plot_buy(text, date), public.home_room_build(text, text, date), public.home_merge(text, int, boolean, date) from public, anon;
grant execute on function public.home_plot_buy(text, date), public.home_room_build(text, text, date), public.home_merge(text, int, boolean, date) to authenticated;
"""
sql15 = (tpl15.replace("@@ROWS@@", rows).replace("@@ROOMS@@", rt_rows).replace("@@PLOT@@", str(PL)).replace("@@LAST@@", str(G - 1))
         .replace("@@PBASE@@", str(w["plot_base"])).replace("@@PSTEP@@", str(w["plot_step"])).replace("@@MPRICE@@", str(w["merge_price"])))
(root / "supabase/migrations_015_house_merge.sql").write_text(sql15, encoding="utf-8")
print("wrote 015:", len(sql15), "bytes")
