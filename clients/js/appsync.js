// appsync client (reference implementation, PROTOCOL.md). Plain ES module, no dependencies, no build step:
// runs in browsers (secure context: https, localhost or a Capacitor/WebView asset origin) and in Node >= 20.
//
// Copy this file into an app as is. Everything an app needs:
//   newMaster()                      → fresh 32-byte master (base64url, 43 chars). Never send it to the server.
//   deriveKeys(master)               → { auth, enc, name }   (auth goes to the server; enc/name stay local)
//   seal(keys, coll, doc)            → { k, updated_at, blob }
//   open(keys, wire)                 → { ok: true, coll, doc } | { ok: false, why }   (never throws)
//   createRpc({ fetch })             → { createSpace, check, push, pull, deleteSpace }
//   pairLink({ app, space, master }) / parsePairLink(text)
//   stamp(prev)                      → canonical ISO timestamp strictly after `prev` (and not before now)
//   createSync({ app, store, onRemote, ... }) → a small last-writer-wins sync engine (see below)

export const SUPABASE_URL = 'https://wmdopfocqufsquzvemka.supabase.co';
// The anon key is public by design: every function checks the space credentials server-side.
export const SUPABASE_ANON_KEY =
  'eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6IndtZG9wZm9jcXVmc3F1enZlbWthIiwicm9sZSI6ImFub24iLCJpYXQiOjE3Nzg4NTQ0NDcsImV4cCI6MjA5NDQzMDQ0N30.-NlpzYaBBQajFcwEQODxMj2vkUYOqWoFX4AkMng9_30';

export const SALT = 'appsync/v1';
export const MAX_BLOB = 262144;
const IV_LEN = 12;
const TAG_LEN = 16;
const enc8 = new TextEncoder();
const dec8 = new TextDecoder('utf-8', { fatal: true });
const utf8 = (s) => enc8.encode(s);
const subtle = () => globalThis.crypto.subtle;

// ---- base64url (RFC 4648 §5, no padding, strict) ---------------------------------------------------------

const ALPHA = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_';
const LOOKUP = new Int16Array(128).fill(-1);
for (let i = 0; i < ALPHA.length; i++) LOOKUP[ALPHA.charCodeAt(i)] = i;

export function toB64u(u) {
  let out = '';
  let i = 0;
  for (; i + 2 < u.length; i += 3) {
    const n = (u[i] << 16) | (u[i + 1] << 8) | u[i + 2];
    out += ALPHA[(n >> 18) & 63] + ALPHA[(n >> 12) & 63] + ALPHA[(n >> 6) & 63] + ALPHA[n & 63];
  }
  const rest = u.length - i;
  if (rest === 1) {
    const n = u[i] << 16;
    out += ALPHA[(n >> 18) & 63] + ALPHA[(n >> 12) & 63];
  } else if (rest === 2) {
    const n = (u[i] << 16) | (u[i + 1] << 8);
    out += ALPHA[(n >> 18) & 63] + ALPHA[(n >> 12) & 63] + ALPHA[(n >> 6) & 63];
  }
  return out;
}

/** Strict decode; `bytes` is the exact expected length (optional). Returns null for anything non-canonical. */
export function fromB64u(s, bytes) {
  if (typeof s !== 'string' || !/^[A-Za-z0-9_-]*$/.test(s) || s.length % 4 === 1) return null;
  const len = Math.floor((s.length * 3) / 4);
  if (bytes !== undefined && (len !== bytes || s.length !== Math.ceil((bytes * 4) / 3))) return null;
  const out = new Uint8Array(len);
  let o = 0;
  let acc = 0;
  let bits = 0;
  for (let i = 0; i < s.length; i++) {
    acc = (acc << 6) | LOOKUP[s.charCodeAt(i)];
    bits += 6;
    if (bits >= 8) {
      bits -= 8;
      out[o++] = (acc >> bits) & 255;
      acc &= (1 << bits) - 1;
    }
  }
  return acc === 0 ? out : null;
}

// ---- keys (PROTOCOL §2) ----------------------------------------------------------------------------------

export function newMaster() {
  return toB64u(globalThis.crypto.getRandomValues(new Uint8Array(32)));
}

export const isMaster = (s) => fromB64u(s, 32) !== null;
const SPACE_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
export const isSpace = (s) => typeof s === 'string' && SPACE_RE.test(s);

export async function deriveKeys(master) {
  const raw = fromB64u(master, 32);
  if (!raw) throw new TypeError('invalid master');
  const base = await subtle().importKey('raw', raw, 'HKDF', false, ['deriveBits']);
  const bits = (label) => subtle().deriveBits({ name: 'HKDF', hash: 'SHA-256', salt: utf8(SALT), info: utf8(label) }, base, 256);
  const [a, d, n] = await Promise.all([bits('auth'), bits('data'), bits('name')]);
  const [encKey, nameKey] = await Promise.all([
    subtle().importKey('raw', d, { name: 'AES-GCM' }, false, ['encrypt', 'decrypt']),
    subtle().importKey('raw', n, { name: 'HMAC', hash: 'SHA-256', length: 256 }, false, ['sign']),
  ]);
  return Object.freeze({ auth: toB64u(new Uint8Array(a)), enc: encKey, name: nameKey });
}

// ---- documents (PROTOCOL §3) -----------------------------------------------------------------------------

export const TS_RE = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$/;
export const COLL_RE = /^[a-z][A-Za-z0-9]{0,39}$/;

export function isCanonicalTs(s) {
  if (typeof s !== 'string' || !TS_RE.test(s) || s.startsWith('0000')) return false;
  const t = Date.parse(s);
  return Number.isFinite(t) && new Date(t).toISOString() === s;
}

/** A canonical timestamp that is >= now and strictly after `prev` (so a local edit always wins over its own past). */
export function stamp(prev) {
  let t = Date.now();
  if (typeof prev === 'string' && isCanonicalTs(prev)) t = Math.max(t, Date.parse(prev) + 1);
  return new Date(t).toISOString();
}

export async function opaqueKey(keys, coll, id) {
  const mac = await subtle().sign('HMAC', keys.name, utf8(`${coll}\u0000${id}`));
  return toB64u(new Uint8Array(mac)).slice(0, 32);
}

export const aadFor = (k, updatedAt) => `${SALT}|1|${k}|${updatedAt}`;

/** Encrypt one doc. `doc` must have a non-empty string `id` and a canonical `updatedAt`. `opts.iv` is for tests only. */
export async function seal(keys, coll, doc, opts = {}) {
  if (!COLL_RE.test(coll)) throw new TypeError('invalid collection');
  if (typeof doc?.id !== 'string' || !doc.id || doc.id.length > 200) throw new TypeError('invalid id');
  if (!isCanonicalTs(doc.updatedAt)) throw new TypeError('non-canonical updatedAt');
  const k = await opaqueKey(keys, coll, doc.id);
  const iv = opts.iv ? new Uint8Array(opts.iv) : globalThis.crypto.getRandomValues(new Uint8Array(IV_LEN));
  const ct = new Uint8Array(
    await subtle().encrypt({ name: 'AES-GCM', iv, additionalData: utf8(aadFor(k, doc.updatedAt)) }, keys.enc, utf8(JSON.stringify({ c: coll, d: doc }))),
  );
  const joined = new Uint8Array(iv.length + ct.length);
  joined.set(iv, 0);
  joined.set(ct, iv.length);
  const blob = `1.${toB64u(joined)}`;
  if (blob.length > MAX_BLOB) throw new RangeError('document too large');
  return { k, updated_at: doc.updatedAt, blob };
}

/** Decrypt one pulled doc. Never throws. */
export async function open(keys, w) {
  try {
    if (!w || typeof w !== 'object') return { ok: false, why: 'bad-format' };
    const { k, updated_at, blob } = w;
    if (typeof k !== 'string' || typeof updated_at !== 'string' || typeof blob !== 'string') return { ok: false, why: 'bad-format' };
    const m = /^(\d+)\./.exec(blob);
    if (m && Number(m[1]) > 1) return { ok: false, why: 'newer-format' };
    if (!/^1\.[A-Za-z0-9_-]+$/.test(blob)) return { ok: false, why: 'bad-format' };
    const raw = fromB64u(blob.slice(2));
    if (!raw || raw.length < IV_LEN + TAG_LEN) return { ok: false, why: 'bad-format' };
    let plain;
    try {
      plain = await subtle().decrypt({ name: 'AES-GCM', iv: raw.slice(0, IV_LEN), additionalData: utf8(aadFor(k, updated_at)) }, keys.enc, raw.slice(IV_LEN));
    } catch {
      return { ok: false, why: 'tag' };
    }
    const parsed = JSON.parse(dec8.decode(new Uint8Array(plain)));
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return { ok: false, why: 'shape' };
    const { c, d } = parsed;
    if (typeof c !== 'string' || !COLL_RE.test(c) || !d || typeof d !== 'object' || Array.isArray(d)) return { ok: false, why: 'shape' };
    if (typeof d.id !== 'string' || !d.id || d.updatedAt !== updated_at) return { ok: false, why: 'shape' };
    return { ok: true, coll: c, doc: d };
  } catch {
    return { ok: false, why: 'shape' };
  }
}

// ---- RPC (PROTOCOL §4) -----------------------------------------------------------------------------------

export class SyncError extends Error {
  /** kind: 'network' | 'auth' | 'rate' | 'too-large' | 'server' */
  constructor(message, kind) {
    super(message);
    this.name = 'SyncError';
    this.kind = kind;
  }
}

export function createRpc({ fetch: f = globalThis.fetch.bind(globalThis), url = SUPABASE_URL, anonKey = SUPABASE_ANON_KEY, timeoutMs = 20000 } = {}) {
  async function call(fn, args) {
    const ctl = new AbortController();
    const timer = setTimeout(() => ctl.abort(), timeoutMs);
    let res;
    try {
      res = await f(`${url}/rest/v1/rpc/${fn}`, {
        method: 'POST',
        headers: { apikey: anonKey, Authorization: `Bearer ${anonKey}`, 'Content-Type': 'application/json' },
        body: JSON.stringify(args),
        signal: ctl.signal,
      });
    } catch {
      throw new SyncError('Geen verbinding', 'network');
    } finally {
      clearTimeout(timer);
    }
    const text = await res.text();
    let body = null;
    try {
      body = text ? JSON.parse(text) : null;
    } catch {
      /* keep null */
    }
    if (res.ok) return body;
    const code = body && typeof body === 'object' ? body.code : null;
    if (code === '28000') throw new SyncError('Deze koppeling werkt niet meer', 'auth');
    if (code === 'OR429' || res.status === 429) throw new SyncError('Even te druk, later opnieuw', 'rate');
    if (code === 'OR413') throw new SyncError('Te groot', 'too-large');
    if (res.status >= 500 || res.status === 0) throw new SyncError('Server niet bereikbaar', 'network');
    throw new SyncError(`Serverfout (${code ?? res.status})`, 'server');
  }
  return {
    createSpace: async (auth, app) => (await call('appsync_create_space', { p_auth: auth, p_app: app })).space,
    check: (space, auth) => call('appsync_check', { p_space: space, p_auth: auth }),
    push: (space, auth, docs) => call('appsync_push', { p_space: space, p_auth: auth, p_docs: docs }),
    pull: (space, auth, since, limit = 500) => call('appsync_pull', { p_space: space, p_auth: auth, p_since: since, p_limit: limit }),
    deleteSpace: (space, auth) => call('appsync_delete_space', { p_space: space, p_auth: auth }),
  };
}

// ---- pairing link (PROTOCOL §5) --------------------------------------------------------------------------

export const APP_RE = /^[a-z][a-z0-9-]{1,39}$/;

export const pairLink = ({ app, space, master }) => `tep://koppel?v=1&app=${app}&s=${space}&m=${master}`;

/** { app, space, master } or null. */
export function parsePairLink(text) {
  if (typeof text !== 'string') return null;
  const m = /^tep:\/\/koppel\?(.*)$/.exec(text.trim());
  if (!m) return null;
  const q = new URLSearchParams(m[1]);
  const app = q.get('app');
  const space = q.get('s');
  const master = q.get('m');
  if (q.get('v') !== '1' || !APP_RE.test(app ?? '') || !isSpace(space) || !isMaster(master)) return null;
  return { app, space, master };
}

// ---- sync engine (PROTOCOL §4) ---------------------------------------------------------------------------
//
// The app keeps its own data model. The engine keeps, per doc, the last version it saw or sent, and an outbox.
//   store: { get(key) → string|null, set(key, string), remove(key) }   (e.g. localStorage)
//   onRemote(changes): called with [{ coll, doc }] that are newer than what the engine knew; apply them to
//                      the app's model. Tombstones have doc.deletedAt set.
// The app calls put(coll, doc) for every local change (doc.updatedAt = stamp(previous updatedAt)), then
// schedule() (debounced sync) or syncNow().

const OVERLAP = 100;
const FULL_EVERY = 24 * 3600 * 1000;
const PUSH_BATCH_BYTES = 1_500_000;

export function createSync({ app, store, onRemote, onStatus = () => {}, rpc = createRpc(), prefix = 'appsync' }) {
  const K_CREDS = `${prefix}:creds`;
  const K_DOCS = `${prefix}:docs`;
  const K_OUT = `${prefix}:outbox`;
  const read = (k, dflt) => {
    try {
      const raw = store.get(k);
      return raw ? JSON.parse(raw) : dflt;
    } catch {
      return dflt;
    }
  };
  let creds = read(K_CREDS, null); // { space, master, cursor, lastFull, pairedAt }
  /** "coll/id" → updatedAt of the newest version known (local or remote). */
  let known = read(K_DOCS, {});
  /** "coll/id" → doc waiting to be pushed. */
  let outbox = read(K_OUT, {});
  let keys = null;
  let busy = null;
  let again = false;
  let timer = null;

  const save = () => {
    if (creds) store.set(K_CREDS, JSON.stringify(creds));
    else store.remove(K_CREDS);
    store.set(K_DOCS, JSON.stringify(known));
    store.set(K_OUT, JSON.stringify(outbox));
  };
  const getKeys = async () => (keys ??= await deriveKeys(creds.master));

  async function push() {
    const ks = await getKeys();
    const entries = Object.entries(outbox);
    let batch = [];
    let size = 0;
    const flush = async () => {
      if (!batch.length) return;
      const res = await rpc.push(creds.space, ks.auth, batch.map((b) => b.wire));
      batch.forEach((b, i) => {
        const r = res.results[i];
        // ok / stale: the server has this or a newer version. invalid / quota / clock: drop it, it will never go.
        if (r === 'quota' || r === 'clock') console.warn(`appsync: ${b.key} ${r}`);
        if (outbox[b.key] && outbox[b.key].updatedAt === b.wire.updated_at) delete outbox[b.key];
      });
      save();
      batch = [];
      size = 0;
    };
    for (const [key, doc] of entries) {
      const coll = key.slice(0, key.indexOf('/'));
      let wire;
      try {
        wire = await seal(ks, coll, doc);
      } catch (e) {
        console.warn('appsync: cannot seal', key, e);
        delete outbox[key];
        continue;
      }
      if (batch.length >= 400 || size + wire.blob.length > PUSH_BATCH_BYTES) await flush();
      batch.push({ key, wire });
      size += wire.blob.length + 100;
    }
    await flush();
  }

  async function pull(full) {
    const ks = await getKeys();
    let since = full ? 0 : Math.max(0, creds.cursor - OVERLAP);
    for (let page = 0; page < 500; page++) {
      const res = await rpc.pull(creds.space, ks.auth, since);
      const changes = [];
      for (const w of res.docs) {
        const o = await open(ks, w);
        if (!o.ok) continue;
        const key = `${o.coll}/${o.doc.id}`;
        if (outbox[key]) continue; // a local edit waits to be pushed: it wins
        if (known[key] && known[key] >= o.doc.updatedAt) continue;
        known[key] = o.doc.updatedAt;
        changes.push({ coll: o.coll, doc: o.doc });
      }
      if (changes.length) onRemote(changes);
      since = Math.max(since, res.rev);
      if (!res.more) break;
    }
    creds = { ...creds, cursor: Math.max(creds.cursor, since), lastFull: full ? Date.now() : creds.lastFull };
    save();
  }

  async function cycle(forceFull = false) {
    if (!creds) {
      onStatus({ phase: 'off' });
      return;
    }
    if (busy) {
      again = true;
      return busy;
    }
    busy = (async () => {
      onStatus({ phase: 'syncing' });
      try {
        await push();
        await pull(forceFull || Date.now() - (creds.lastFull || 0) > FULL_EVERY);
        onStatus({ phase: 'idle', lastSyncAt: Date.now() });
      } catch (e) {
        const kind = e instanceof SyncError ? e.kind : 'server';
        onStatus({ phase: kind === 'network' ? 'offline' : 'error', kind, error: e.message });
      } finally {
        busy = null;
        if (again) {
          again = false;
          void cycle();
        }
      }
    })();
    return busy;
  }

  return {
    get paired() {
      return !!creds;
    },
    get creds() {
      return creds ? { space: creds.space, pairedAt: creds.pairedAt } : null;
    },
    /** Queue a local change. */
    put(coll, doc) {
      const key = `${coll}/${doc.id}`;
      outbox[key] = doc;
      known[key] = doc.updatedAt;
      save();
    },
    schedule(delay = 1500) {
      if (!creds) return;
      clearTimeout(timer);
      timer = setTimeout(() => void cycle(), delay);
    },
    syncNow: (full = false) => cycle(full),
    /** First device: create the space; `allDocs` = every current doc as [{coll, doc}] (uploaded right away). */
    async createSpace(allDocs) {
      const master = newMaster();
      const ks = await deriveKeys(master);
      const space = await rpc.createSpace(ks.auth, app);
      creds = { space, master, cursor: 0, lastFull: 0, pairedAt: new Date().toISOString() };
      keys = ks;
      for (const { coll, doc } of allDocs) {
        outbox[`${coll}/${doc.id}`] = doc;
        known[`${coll}/${doc.id}`] = doc.updatedAt;
      }
      save();
      await cycle(true);
      return creds;
    },
    /** Another device of the same app joins with a scanned link. */
    async join(link, allDocs = []) {
      const p = typeof link === 'string' ? parsePairLink(link) : link;
      if (!p || p.app !== app) throw new Error('Deze code hoort niet bij deze app');
      const ks = await deriveKeys(p.master);
      // The link's app parameter is only a claim: the space itself must belong to this app (PROTOCOL §5.3).
      const info = await rpc.check(p.space, ks.auth);
      if (info?.app !== app) throw new Error('Deze code hoort niet bij deze app');
      creds = { space: p.space, master: p.master, cursor: 0, lastFull: 0, pairedAt: new Date().toISOString() };
      keys = ks;
      for (const { coll, doc } of allDocs) {
        outbox[`${coll}/${doc.id}`] = doc;
        known[`${coll}/${doc.id}`] = doc.updatedAt;
      }
      save();
      await cycle(true);
      return creds;
    },
    /** The QR text for the tablet (and for another phone of the same app). */
    link() {
      return creds ? pairLink({ app, space: creds.space, master: creds.master }) : null;
    },
    /** Stop syncing here; with wipeCloud the cloud copy is deleted (every linked device stops). */
    async leave(wipeCloud = false) {
      if (creds && wipeCloud) await rpc.deleteSpace(creds.space, (await getKeys()).auth);
      creds = null;
      keys = null;
      known = {};
      outbox = {};
      save();
      onStatus({ phase: 'off' });
    },
  };
}
