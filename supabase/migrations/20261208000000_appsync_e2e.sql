-- Tep "appsync": end-to-end encrypted sync for HabitRacer, HabitBattle, Daily Happy Drawing and later apps.
--
-- A copy of Orbit's orbit2 server (orbit/supabase/migrations/20261204000000_orbit2_e2e_sync.sql, PROTOCOL v2 §4 and
-- §6.3) in its own private schema `appsync`, so each app family has its own, separately capped part of the database.
-- Differences from orbit2:
--   * spaces carry the app name (`app`, set once by appsync_create_space(p_auth, p_app); returned by appsync_check);
--   * blobs may be up to 262 144 characters (Daily Happy Drawing sends small images);
--   * caps: 20 000 docs and 32 MiB per space, 96 MiB over all spaces; push and pull pages up to 2 MiB;
--   * no code-pairing relay: these apps pair by showing a QR code that the tablet scans (PROTOCOL.md §5).
-- The server only ever sees sha256(auth), opaque document keys, plaintext updated_at and AES-GCM ciphertext.
-- See tep/docs/PROTOCOL.md for the client side.
--
-- Error contract (clients map SQLSTATE codes, never message text):
--   28000 bad space/auth · OR429 rate limit / capacity · OR413 call too large · 22023 malformed parameters.
-- ---------------------------------------------------------------------------------------------------------------
-- 1. Schema and tables.
-- ---------------------------------------------------------------------------------------------------------------
create schema if not exists appsync;
revoke all on schema appsync from public, anon, authenticated;

create table if not exists appsync.spaces (
  id           uuid primary key default gen_random_uuid(),
  secret_hash  bytea not null unique check (octet_length(secret_hash) = 32),
  app          text not null check (app ~ '^[a-z][a-z0-9-]{1,39}$'),
  rev          bigint not null default 0 check (rev >= 0),
  doc_count    int not null default 0 check (doc_count >= 0),
  bytes        bigint not null default 0 check (bytes >= 0),
  created_at   timestamptz not null default now(),
  last_seen_at timestamptz not null default now()
);
create index if not exists spaces_last_seen on appsync.spaces (last_seen_at);
create index if not exists spaces_empty_created on appsync.spaces (created_at) where doc_count = 0;

create table if not exists appsync.docs (
  space_id   uuid not null references appsync.spaces (id) on delete cascade,
  k          text not null check (k ~ '^[A-Za-z0-9_-]{32}$'),
  updated_at text not null check (updated_at ~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}\.[0-9]{3}Z$'),
  blob       text not null check (length(blob) <= 262144 and blob ~ '^1\.[A-Za-z0-9_-]+$'),
  rev        bigint not null,
  primary key (space_id, k)
);
create index if not exists docs_space_rev on appsync.docs (space_id, rev);

-- Global rate-limit counters: one row per (bucket, fixed window).
create table if not exists appsync.counters (
  bucket       text not null,
  window_start timestamptz not null,
  n            int not null,
  primary key (bucket, window_start)
);

-- Global totals (single row): blob characters and documents over all spaces, for the global storage cap.
create table if not exists appsync.totals (
  id    int primary key check (id = 1),
  bytes bigint not null default 0,
  docs  bigint not null default 0
);
alter table appsync.totals add column if not exists docs bigint not null default 0;
insert into appsync.totals (id, bytes, docs) values (1, 0, 0) on conflict (id) do nothing;
-- Recount from the spaces (exact: the share lock waits for running pushes and blocks new ones until commit).
do $$
begin
  lock table appsync.spaces in share mode;
  update appsync.totals
     set bytes = (select coalesce(sum(bytes), 0) from appsync.spaces),
         docs  = (select coalesce(sum(doc_count), 0) from appsync.spaces)
   where id = 1;
end $$;

-- Tunable limits (PROTOCOL v2 §4, storage caps lowered: see the header). Kept in a table so an operator, and the SQL
-- tests, can change them without redeploying functions. "Storage" = blob characters + docs * doc_overhead_bytes.
create table if not exists appsync.limits (
  name  text primary key,
  value bigint not null check (value >= 0)
);
insert into appsync.limits (name, value) values
  ('create_space_per_hour',   30),
  ('space_max_docs',       20000),
  ('space_max_bytes',   33554432),        -- 32 MiB of storage per space
  ('total_max_bytes',  100663296),        -- 96 MiB of storage over all spaces
  ('doc_overhead_bytes',     320),        -- storage charged per stored doc on top of its blob characters
  ('push_max_items',         500),
  ('push_max_bytes',     2097152),        -- p_docs as jsonb text
  ('pull_max_rows',          500),
  ('pull_max_bytes',     2097152),        -- blob text per pull page (always at least one row)
  ('cleanup_max_rows',       100)
on conflict (name) do nothing;

alter table appsync.spaces   enable row level security;
alter table appsync.docs     enable row level security;
alter table appsync.counters enable row level security;
alter table appsync.totals   enable row level security;
alter table appsync.limits   enable row level security;

revoke all on all tables in schema appsync from public, anon, authenticated;
revoke all on all sequences in schema appsync from public, anon, authenticated;

-- ---------------------------------------------------------------------------------------------------------------
-- 2. Internal helpers (schema appsync, not executable by API roles).
-- ---------------------------------------------------------------------------------------------------------------

-- A limit by name; a missing row is a server error.
create or replace function appsync.lim(p_name text)
returns bigint language plpgsql stable set search_path = '' as $$
declare v bigint;
begin
  select value into v from appsync.limits where name = p_name;
  if v is null then
    raise exception 'appsync: limit % missing', p_name;
  end if;
  return v;
end $$;

-- Space credentials: auth must be 43 base64url chars and hash to the space's secret_hash. Else 28000.
create or replace function appsync.check_auth(p_space uuid, p_auth text)
returns void language plpgsql stable set search_path = '' as $$
begin
  if p_space is null or p_auth is null or p_auth !~ '^[A-Za-z0-9_-]{43}$' then
    raise sqlstate '28000' using message = 'appsync: auth';
  end if;
  perform 1 from appsync.spaces where id = p_space and secret_hash = sha256(convert_to(p_auth, 'UTF8'));
  if not found then
    raise sqlstate '28000' using message = 'appsync: auth';
  end if;
end $$;

-- Global fixed-window rate limit. The increment and the check are one atomic upsert; a rejected call raises OR429,
-- which also rolls back its own increment (so the counter stays at the cap until the window ends).
create or replace function appsync.rate_bump(p_bucket text, p_window interval, p_cap bigint)
returns void language plpgsql set search_path = '' as $$
declare
  v_start timestamptz := date_bin(p_window, now(), timestamptz '2000-01-01 00:00:00+00');
  v_n int;
begin
  delete from appsync.counters where window_start < now() - interval '1 day';
  insert into appsync.counters as c (bucket, window_start, n) values (p_bucket, v_start, 1)
  on conflict (bucket, window_start) do update set n = c.n + 1
  returning c.n into v_n;
  if v_n > p_cap then
    raise sqlstate 'OR429' using message = 'appsync: rate limit';
  end if;
end $$;

-- Canonical toISOString() timestamp → timestamptz, or null when it is not a real UTC date-time
-- (regex plus calendar ranges, so no exception and no subtransaction per item).
create or replace function appsync.parse_ts(p text)
returns timestamptz language plpgsql stable set search_path = '' as $$
declare y int; mo int; d int; h int; mi int; s int; ms int;
begin
  if p is null or p !~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}\.[0-9]{3}Z$' then
    return null;
  end if;
  y := substr(p, 1, 4)::int;  mo := substr(p, 6, 2)::int;  d := substr(p, 9, 2)::int;
  h := substr(p, 12, 2)::int; mi := substr(p, 15, 2)::int; s := substr(p, 18, 2)::int; ms := substr(p, 21, 3)::int;
  if y < 1 or mo < 1 or mo > 12 or d < 1 or h > 23 or mi > 59 or s > 59 then
    return null;
  end if;
  if d > extract(day from (make_date(y, mo, 1) + interval '1 month' - interval '1 day')) then
    return null;
  end if;
  return make_timestamptz(y, mo, d, h, mi, s + ms / 1000.0, 'UTC');
end $$;

revoke all on function appsync.lim(text) from public, anon, authenticated;
revoke all on function appsync.check_auth(uuid, text) from public, anon, authenticated;
revoke all on function appsync.rate_bump(text, interval, bigint) from public, anon, authenticated;
revoke all on function appsync.parse_ts(text) from public, anon, authenticated;

-- ---------------------------------------------------------------------------------------------------------------
-- 3. Spaces and documents.
-- ---------------------------------------------------------------------------------------------------------------

-- appsync_create_space(p_auth, p_app) → {space}
-- The 30/hour limit is global (no per-IP limits, PROTOCOL §4): an anonymous caller can use it up, which blocks new
-- pairings and key rotation (never sync of existing spaces) while the attack lasts. Accepted risk; during an attack
-- an operator can raise it: update appsync.limits set value = 300 where name = 'create_space_per_hour';
create or replace function public.appsync_create_space(p_auth text, p_app text)
returns json language plpgsql security definer set search_path = '' set statement_timeout = '15s' as $$
declare
  v_id uuid;
  v_freed bigint;
  v_freed_docs bigint;
begin
  if p_auth is null or p_auth !~ '^[A-Za-z0-9_-]{43}$' then
    raise sqlstate '22023' using message = 'appsync: p_auth';
  end if;
  if p_app is null or p_app !~ '^[a-z][a-z0-9-]{1,39}$' then
    raise sqlstate '22023' using message = 'appsync: p_app';
  end if;
  perform appsync.rate_bump('create_space', interval '1 hour', appsync.lim('create_space_per_hour'));

  -- Lazy cleanup (bounded): spaces that never received a document within a day, and spaces unseen for 400 days.
  with victims as (
    select id from appsync.spaces
     where (doc_count = 0 and created_at < now() - interval '1 day')
        or last_seen_at < now() - interval '400 days'
     limit appsync.lim('cleanup_max_rows')
     for update skip locked
  ), del as (
    delete from appsync.spaces s using victims v where s.id = v.id returning s.bytes, s.doc_count
  )
  select coalesce(sum(bytes), 0), coalesce(sum(doc_count), 0) into v_freed, v_freed_docs from del;
  if v_freed <> 0 or v_freed_docs <> 0 then
    update appsync.totals set bytes = bytes - v_freed, docs = docs - v_freed_docs where id = 1;
  end if;

  insert into appsync.spaces (secret_hash, app) values (sha256(convert_to(p_auth, 'UTF8')), p_app)
  on conflict (secret_hash) do nothing
  returning id into v_id;
  if v_id is null then
    raise sqlstate '22023' using message = 'appsync: p_auth in use';
  end if;
  return json_build_object('space', v_id::text);
end $$;

-- appsync_check(p_space, p_auth) → {docs, bytes, rev}
create or replace function public.appsync_check(p_space uuid, p_auth text)
returns json language plpgsql security definer set search_path = '' set statement_timeout = '15s' as $$
declare r record;
begin
  perform appsync.check_auth(p_space, p_auth);
  select doc_count, bytes, rev, app into r from appsync.spaces where id = p_space;
  return json_build_object('docs', r.doc_count, 'bytes', r.bytes, 'rev', r.rev, 'app', r.app);
end $$;

-- appsync_push(p_space, p_auth, p_docs [{k, updated_at, blob}]) → {results: text[], rev}
create or replace function public.appsync_push(p_space uuid, p_auth text, p_docs jsonb)
returns json language plpgsql security definer set search_path = '' set statement_timeout = '15s' as $$
declare
  v_max_docs  bigint := appsync.lim('space_max_docs');
  v_max_bytes bigint := appsync.lim('space_max_bytes');
  v_max_total bigint := appsync.lim('total_max_bytes');
  v_ovh       bigint := appsync.lim('doc_overhead_bytes');
  v_clock     timestamptz := now() + interval '5 minutes';
  v_base      bigint;
  v_docs      bigint;
  v_bytes     bigint;
  v_total     bigint;
  v_tdocs     bigint;
  v_applied   bigint := 0;
  v_delta     bigint := 0;
  v_added     bigint := 0;
  v_results   text[] := '{}';
  d jsonb; v_k text; v_u text; v_b text; v_ts timestamptz; v_len int; v_grow bigint;
  v_old_u text; v_old_len int;
begin
  perform appsync.check_auth(p_space, p_auth);
  if p_docs is null or jsonb_typeof(p_docs) <> 'array' then
    raise sqlstate '22023' using message = 'appsync: p_docs';
  end if;
  if jsonb_array_length(p_docs) > appsync.lim('push_max_items')
     or octet_length(p_docs::text) > appsync.lim('push_max_bytes') then
    raise sqlstate 'OR413' using message = 'appsync: push too large';
  end if;

  -- Lock the space row first and keep the lock until commit: within a space, commit order == rev order.
  update appsync.spaces set last_seen_at = now() where id = p_space
  returning rev, doc_count, bytes into v_base, v_docs, v_bytes;
  if not found then
    raise sqlstate '28000' using message = 'appsync: auth';
  end if;
  select bytes, docs into v_total, v_tdocs from appsync.totals where id = 1;

  for d in select e.value from jsonb_array_elements(p_docs) with ordinality as e(value, i) order by e.i loop
    -- invalid: shape and canonical formats
    if jsonb_typeof(d) is distinct from 'object'
       or jsonb_typeof(d -> 'k') is distinct from 'string'
       or jsonb_typeof(d -> 'updated_at') is distinct from 'string'
       or jsonb_typeof(d -> 'blob') is distinct from 'string' then
      v_results := v_results || 'invalid'::text;
      continue;
    end if;
    v_k := d ->> 'k';
    v_u := d ->> 'updated_at';
    v_b := d ->> 'blob';
    v_len := length(v_b);
    v_ts := appsync.parse_ts(v_u);
    if v_k !~ '^[A-Za-z0-9_-]{32}$' or v_ts is null or v_len > 262144 or v_b !~ '^1\.[A-Za-z0-9_-]+$' then
      v_results := v_results || 'invalid'::text;
      continue;
    end if;
    -- clock: more than 5 minutes ahead of the server
    if v_ts > v_clock then
      v_results := v_results || 'clock'::text;
      continue;
    end if;

    select updated_at, length(blob) into v_old_u, v_old_len
      from appsync.docs where space_id = p_space and k = v_k;
    if not found then
      -- storage = blob characters + docs * doc_overhead_bytes (per space and over all spaces)
      if v_docs + 1 > v_max_docs
         or v_bytes + v_len + (v_docs + 1) * v_ovh > v_max_bytes
         or v_total + v_len + (v_tdocs + 1) * v_ovh > v_max_total then
        v_results := v_results || 'quota'::text;
        continue;
      end if;
      v_applied := v_applied + 1;
      insert into appsync.docs (space_id, k, updated_at, blob, rev)
      values (p_space, v_k, v_u, v_b, v_base + v_applied);
      v_docs := v_docs + 1;
      v_tdocs := v_tdocs + 1;
      v_added := v_added + 1;
      v_bytes := v_bytes + v_len;
      v_total := v_total + v_len;
      v_delta := v_delta + v_len;
      v_results := v_results || 'ok'::text;
    elsif v_u = v_old_u collate "C" then
      v_results := v_results || 'ok'::text;            -- same version: no-op
    elsif v_u < v_old_u collate "C" then
      v_results := v_results || 'stale'::text;         -- server copy is strictly newer
    else
      v_grow := v_len - v_old_len;
      if v_grow > 0 and (v_bytes + v_grow + v_docs * v_ovh > v_max_bytes
                         or v_total + v_grow + v_tdocs * v_ovh > v_max_total) then
        v_results := v_results || 'quota'::text;
        continue;
      end if;
      v_applied := v_applied + 1;
      update appsync.docs set updated_at = v_u, blob = v_b, rev = v_base + v_applied
       where space_id = p_space and k = v_k;
      v_bytes := v_bytes + v_grow;
      v_total := v_total + v_grow;
      v_delta := v_delta + v_grow;
      v_results := v_results || 'ok'::text;
    end if;
  end loop;

  update appsync.spaces set rev = v_base + v_applied, doc_count = v_docs, bytes = v_bytes where id = p_space;
  if v_delta <> 0 or v_added <> 0 then
    update appsync.totals set bytes = bytes + v_delta, docs = docs + v_added where id = 1;
  end if;
  return json_build_object('results', to_json(v_results), 'rev', v_base + v_applied);
end $$;

-- appsync_pull(p_space, p_auth, p_since, p_limit) → {docs: [{k, updated_at, blob, rev}], rev, more}
create or replace function public.appsync_pull(p_space uuid, p_auth text, p_since bigint, p_limit int default 500)
returns json language plpgsql security definer set search_path = '' set statement_timeout = '15s' as $$
declare
  v_limit int;
  v_cap   bigint := appsync.lim('pull_max_bytes');
  v_docs  json;
  v_last  bigint;
  v_rev   bigint;
begin
  perform appsync.check_auth(p_space, p_auth);
  if p_since is null or p_since < 0 then
    raise sqlstate '22023' using message = 'appsync: p_since';
  end if;
  v_limit := least(greatest(coalesce(p_limit, 500), 1), appsync.lim('pull_max_rows'))::int;

  -- last_seen_at is only for the 400-day cleanup: hour granularity is enough and saves a write per poll.
  update appsync.spaces set last_seen_at = now()
   where id = p_space and last_seen_at < now() - interval '1 hour';

  select coalesce(json_agg(json_build_object('k', p.k, 'updated_at', p.updated_at, 'blob', p.blob, 'rev', p.rev)
                           order by p.rev), '[]'::json),
         max(p.rev)
    into v_docs, v_last
    from (select c.k, c.updated_at, c.blob, c.rev,
                 row_number() over w as rn,
                 sum(length(c.blob)) over w as run
            from (select k, updated_at, blob, rev from appsync.docs
                   where space_id = p_space and rev > p_since
                   order by rev limit v_limit) c
          window w as (order by c.rev rows between unbounded preceding and current row)) p
   where p.rn = 1 or p.run <= v_cap;

  v_rev := coalesce(v_last, p_since);
  return json_build_object('docs', v_docs, 'rev', v_rev,
    'more', exists (select 1 from appsync.docs where space_id = p_space and rev > v_rev));
end $$;

-- appsync_delete_space(p_space, p_auth) → {ok: true}. Cascades to docs.
create or replace function public.appsync_delete_space(p_space uuid, p_auth text)
returns json language plpgsql security definer set search_path = '' set statement_timeout = '15s' as $$
declare v_bytes bigint; v_docs bigint;
begin
  perform appsync.check_auth(p_space, p_auth);
  delete from appsync.spaces where id = p_space returning bytes, doc_count into v_bytes, v_docs;
  if coalesce(v_bytes, 0) <> 0 or coalesce(v_docs, 0) <> 0 then
    update appsync.totals set bytes = bytes - v_bytes, docs = docs - v_docs where id = 1;
  end if;
  return json_build_object('ok', true);
end $$;

-- ---------------------------------------------------------------------------------------------------------------
-- 4. Operator tools (SQL editor as postgres; never executable by API roles). When the global storage cap is reached
--    (every push of a new doc answers "quota"), find the spaces that use the most storage and delete abusive ones:
--      select * from appsync.admin_spaces(20);
--      select appsync.admin_delete_space('<space uuid>');
--    Deleting a space only removes ciphertext; its devices see "Deze koppeling werkt niet meer" and can re-pair.
-- ---------------------------------------------------------------------------------------------------------------
create or replace function appsync.admin_spaces(p_limit int default 20)
returns table (space uuid, docs int, bytes bigint, storage bigint, created_at timestamptz, last_seen_at timestamptz)
language sql stable set search_path = '' as $$
  select s.id, s.doc_count, s.bytes, s.bytes + s.doc_count * appsync.lim('doc_overhead_bytes'), s.created_at, s.last_seen_at
    from appsync.spaces s
   order by 4 desc, s.created_at
   limit greatest(coalesce(p_limit, 20), 1)
$$;

create or replace function appsync.admin_delete_space(p_space uuid)
returns json language plpgsql set search_path = '' as $$
declare v_bytes bigint; v_docs bigint;
begin
  delete from appsync.spaces where id = p_space returning bytes, doc_count into v_bytes, v_docs;
  if not found then
    return json_build_object('deleted', false);
  end if;
  update appsync.totals set bytes = bytes - v_bytes, docs = docs - v_docs where id = 1;
  return json_build_object('deleted', true, 'docs', v_docs, 'bytes', v_bytes);
end $$;

revoke all on function appsync.admin_spaces(int) from public, anon, authenticated;
revoke all on function appsync.admin_delete_space(uuid) from public, anon, authenticated;

-- ---------------------------------------------------------------------------------------------------------------
-- 5. Privileges: API roles may only EXECUTE the public functions.
-- ---------------------------------------------------------------------------------------------------------------
revoke all on function public.appsync_create_space(text, text) from public;
revoke all on function public.appsync_check(uuid, text) from public;
revoke all on function public.appsync_push(uuid, text, jsonb) from public;
revoke all on function public.appsync_pull(uuid, text, bigint, int) from public;
revoke all on function public.appsync_delete_space(uuid, text) from public;

grant execute on function public.appsync_create_space(text, text) to anon, authenticated;
grant execute on function public.appsync_check(uuid, text) to anon, authenticated;
grant execute on function public.appsync_push(uuid, text, jsonb) to anon, authenticated;
grant execute on function public.appsync_pull(uuid, text, bigint, int) to anon, authenticated;
grant execute on function public.appsync_delete_space(uuid, text) to anon, authenticated;
