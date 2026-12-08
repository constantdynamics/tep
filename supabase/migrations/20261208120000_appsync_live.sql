-- Tep "appsync" live signal: after every push that changed a space, Supabase Realtime broadcasts a tiny message
-- {rev} on a public channel whose name only paired devices can work out. Clients that listen pull right away
-- instead of waiting for their next round (PROTOCOL.md §4.4).
--
-- Topic = "as-" + the first 32 hex characters of sha256(secret_hash || "tep-live"), where secret_hash is the
-- space's sha256(auth) as stored. A device computes it from its auth; the server never needs more than it has.
-- The message carries no content: only the new revision of the space. A failing broadcast never fails a push.

create or replace function appsync.live_topic(p_secret_hash bytea)
returns text language sql immutable set search_path = '' as $$
  select 'as-' || left(encode(sha256(p_secret_hash || convert_to('tep-live', 'UTF8')), 'hex'), 32)
$$;

create or replace function appsync.live_signal()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if new.rev > old.rev then
    begin
      perform realtime.send(jsonb_build_object('rev', new.rev), 'changed', appsync.live_topic(new.secret_hash), false);
    exception when others then
      null; -- the signal is a courtesy; clients still pull on their own schedule
    end;
  end if;
  return null;
end $$;

drop trigger if exists spaces_live_signal on appsync.spaces;
create trigger spaces_live_signal
  after update of rev on appsync.spaces
  for each row execute function appsync.live_signal();

revoke all on function appsync.live_topic(bytea) from public, anon, authenticated;
revoke all on function appsync.live_signal() from public, anon, authenticated;
