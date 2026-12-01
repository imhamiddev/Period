-- 011: server-side rate limits + password policy notes (safe to re-run). Run it in Supabase -> SQL Editor
-- AFTER migrations 006-010. The app also throttles on the phone; this is the part nobody can bypass.
--
-- Not SQL (do it in the dashboard, Authentication -> Policies / Rate limits):
--   * minimum password length = 8 (the app already refuses shorter passwords)
--   * enable leaked-password protection, and keep the sign-up / sign-in / OTP rate limits turned on

create table if not exists public.rate_hits (
  id bigint generated always as identity primary key,
  user_id uuid not null,
  bucket text not null,
  at timestamptz not null default now()
);
create index if not exists rate_hits_user_bucket_at on public.rate_hits (user_id, bucket, at desc);
alter table public.rate_hits enable row level security;          -- no policies: only the trigger below touches it

-- trigger args: (max hits, window in seconds). Service role / SQL editor (auth.uid() is null) are never limited.
create or replace function public.rate_guard() returns trigger
language plpgsql security definer set search_path = public as $$
declare lim int := tg_argv[0]::int; win int := tg_argv[1]::int; uid uuid := auth.uid(); b text := tg_table_name || ':' || tg_op; n int;
begin
  if uid is null then return coalesce(new, old); end if;
  delete from public.rate_hits where user_id = uid and at < now() - interval '1 hour';
  select count(*) into n from public.rate_hits where user_id = uid and bucket = b and at > now() - make_interval(secs => win);
  if n >= lim then raise exception 'rate_limited'; end if;
  insert into public.rate_hits (user_id, bucket) values (uid, b);
  return coalesce(new, old);
end $$;
revoke all on function public.rate_guard() from public, anon, authenticated;

do $$
declare r record;
begin
  for r in select * from (values
    -- table, events, max hits, window seconds
    ('period_logs',     'insert or delete', 400, 600),
    ('daily_logs',      'insert or update', 300, 600),
    ('health_logs',     'insert or update', 300, 600),
    ('private_logs',    'insert or update', 300, 600),
    ('notes',           'insert or update', 120, 600),
    ('profiles',        'update',           150, 600),
    ('health_profile',  'insert or update',  60, 600),
    ('private_profile', 'insert or update',  60, 600),
    ('pairs',           'insert or update',  30, 600)
  ) as t(tbl, ev, lim, win) loop
    continue when to_regclass('public.' || r.tbl) is null;
    execute format('drop trigger if exists rate_guard on public.%I', r.tbl);
    execute format('create trigger rate_guard before %s on public.%I for each row execute function public.rate_guard(%L, %L)',
                   r.ev, r.tbl, r.lim, r.win);
  end loop;
end $$;

-- the app reads health_profile (migrations_006); make the API pick up tables created a moment ago
notify pgrst, 'reload schema';
