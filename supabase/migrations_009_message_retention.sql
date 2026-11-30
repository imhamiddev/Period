-- 009: messages are kept for 7 days only, then deleted automatically.
-- Safe to re-run. Run it in the Supabase SQL Editor.

-- 1) remove whatever is already older than 7 days
delete from public.messages where created_at < now() - interval '7 days';

-- 2) purge function (runs with owner rights, so the app never needs a delete policy)
create or replace function public.purge_old_messages() returns void
language sql security definer set search_path = public as $$
  delete from public.messages where created_at < now() - interval '7 days';
$$;
revoke all on function public.purge_old_messages() from public, anon;
grant execute on function public.purge_old_messages() to authenticated;

-- 3) guaranteed cleanup: every time somebody sends a message, expired ones are dropped
create or replace function public.messages_purge_trg() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  delete from public.messages where created_at < now() - interval '7 days';
  return null;
end;
$$;

drop trigger if exists messages_purge on public.messages;
create trigger messages_purge after insert on public.messages
  for each statement execute function public.messages_purge_trg();

-- 4) hourly cleanup too, when pg_cron is available (Database -> Extensions -> pg_cron).
--    Without it, step 3 and the app's own 7-day filter still keep things correct.
do $$
begin
  create extension if not exists pg_cron;
  begin perform cron.unschedule('purge-old-messages'); exception when others then null; end;
  perform cron.schedule('purge-old-messages', '17 * * * *',
    'delete from public.messages where created_at < now() - interval ''7 days''');
exception when others then
  raise notice 'pg_cron not available (%): messages are still purged on every insert', sqlerrm;
end;
$$;
