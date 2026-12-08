-- Tep feedback inbox (PROTOCOL.md §8).
--
-- From Tep or Tep op zak the owner circles things on a screen (red, yellow, green, blue, each with an optional note)
-- and taps "Stuur naar Claude". The picture with the circles goes here, so Claude can read it. By the owner's choice
-- this is NOT end-to-end encrypted, unlike appsync: it is a separate, shielded inbox.
--
--   * Only a device of a paired Tep space (appsync app 'tep') can submit: it proves that with the space's auth.
--   * Nobody can list or read the inbox through the API. One item can be fetched only with the read token the
--     sending device made for it (32 random bytes; the server keeps only its SHA-256) and handed to Claude.
--   * Everything is deleted after 7 days (on every submit, and daily by pg_cron), and with its space.
--   * Limits: 40 items per space per day; 300 items and 150 MB of image text over everything. Someone who creates
--     many Tep spaces could fill the global cap for a week (then submit answers "Even te druk"); nothing more.
--
-- Error contract as appsync: 28000 bad space/auth/token · OR429 limit · OR413 too large · 22023 malformed.

create schema if not exists tepfeedback;
revoke all on schema tepfeedback from public, anon, authenticated;

create table if not exists tepfeedback.items (
  id          uuid primary key default gen_random_uuid(),
  space_id    uuid not null references appsync.spaces(id) on delete cascade,
  created_at  timestamptz not null default now(),
  read_hash   bytea not null check (octet_length(read_hash) = 32),
  source      text not null check (source in ('tablet', 'phone')),
  screen      text check (screen is null or length(screen) <= 60),
  mime        text not null check (mime in ('image/jpeg', 'image/webp', 'image/png')),
  image       text not null check (length(image) <= 2000000 and image ~ '^[A-Za-z0-9+/]+={0,2}$'),
  marks       jsonb not null check (jsonb_typeof(marks) = 'object' and octet_length(marks::text) <= 32768),
  fetched_at  timestamptz
);
create index if not exists items_created_at on tepfeedback.items (created_at);
create index if not exists items_space on tepfeedback.items (space_id, created_at);
alter table tepfeedback.items enable row level security;
revoke all on tepfeedback.items from public, anon, authenticated;

-- tep_feedback_submit(space, auth, sha256-hex of the read token, 'tablet'|'phone', screen, mime, base64 image, marks)
--   → {id}
create or replace function public.tep_feedback_submit(
  p_space uuid, p_auth text, p_read_hash text, p_source text, p_screen text, p_mime text, p_image text, p_marks jsonb)
returns json language plpgsql security definer set search_path = '' set statement_timeout = '15s' as $$
declare
  v_id uuid;
  v_n bigint;
  v_bytes bigint;
begin
  perform appsync.check_auth(p_space, p_auth);
  perform 1 from appsync.spaces where id = p_space and app = 'tep';
  if not found then
    raise sqlstate '28000' using message = 'tepfeedback: not a tep space';
  end if;
  if p_read_hash is null or p_read_hash !~ '^[0-9a-f]{64}$' then
    raise sqlstate '22023' using message = 'tepfeedback: p_read_hash';
  end if;
  if p_image is null or length(p_image) > 2000000 then
    raise sqlstate 'OR413' using message = 'tepfeedback: image too large';
  end if;

  delete from tepfeedback.items where created_at < now() - interval '7 days';

  select count(*) into v_n from tepfeedback.items where space_id = p_space and created_at > now() - interval '1 day';
  if v_n >= 40 then
    raise sqlstate 'OR429' using message = 'tepfeedback: daily limit';
  end if;
  select count(*), coalesce(sum(length(image)), 0) into v_n, v_bytes from tepfeedback.items;
  if v_n >= 300 or v_bytes + length(p_image) > 157286400 then
    raise sqlstate 'OR429' using message = 'tepfeedback: full';
  end if;

  begin
    insert into tepfeedback.items (space_id, read_hash, source, screen, mime, image, marks)
    values (p_space, decode(p_read_hash, 'hex'), p_source, left(p_screen, 60), p_mime, p_image, p_marks)
    returning id into v_id;
  exception when check_violation or not_null_violation then
    raise sqlstate '22023' using message = 'tepfeedback: malformed';
  end;
  return json_build_object('id', v_id::text);
end $$;

-- tep_feedback_fetch(id, read token) → {id, createdAt, source, screen, mime, image, marks}
create or replace function public.tep_feedback_fetch(p_id uuid, p_token text)
returns json language plpgsql security definer set search_path = '' set statement_timeout = '15s' as $$
declare
  r tepfeedback.items;
begin
  if p_id is null or p_token is null or p_token !~ '^[A-Za-z0-9_-]{43}$' then
    raise sqlstate '28000' using message = 'tepfeedback: token';
  end if;
  perform appsync.rate_bump('feedback_fetch', interval '1 minute', 60);
  select * into r from tepfeedback.items
   where id = p_id and read_hash = sha256(convert_to(p_token, 'UTF8')) and created_at >= now() - interval '7 days';
  if not found then
    raise sqlstate '28000' using message = 'tepfeedback: token';
  end if;
  update tepfeedback.items set fetched_at = now() where id = p_id;
  return json_build_object('id', r.id::text, 'createdAt', r.created_at, 'source', r.source, 'screen', r.screen,
                           'mime', r.mime, 'image', r.image, 'marks', r.marks);
end $$;

revoke all on function public.tep_feedback_submit(uuid, text, text, text, text, text, text, jsonb) from public;
revoke all on function public.tep_feedback_fetch(uuid, text) from public;
grant execute on function public.tep_feedback_submit(uuid, text, text, text, text, text, text, jsonb) to anon, authenticated;
grant execute on function public.tep_feedback_fetch(uuid, text) to anon, authenticated;

-- Daily clean-up, also when nothing new comes in.
select cron.schedule('tepfeedback-cleanup', '17 3 * * *',
  $$delete from tepfeedback.items where created_at < now() - interval '7 days'$$);
