// node --test clients/js/appsync.test.mjs — KAT (PROTOCOL.md §7) and the sync engine against an in-memory server.
import test from 'node:test';
import assert from 'node:assert/strict';
import { deriveKeys, seal, open, toB64u, fromB64u, opaqueKey, parsePairLink, createSync, stamp, isCanonicalTs } from './appsync.js';

const KAT = {
  master: 'AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8',
  auth: 'yJHoijrBa6_h7tTv2fJqaL-Wwl5WFyuU-4wLaiXAWVs',
  k: '2oUdDqqvYPF-uV96KrLiCdWaIATsdoXa',
  blob: '1.AAECAwQFBgcICQoLpNQhM5d3QAVFax68YBYS1lRMW2fovcIrqmD3CMLvNgnACHgf449ypjhVZlUZ6GiFfa2DyYCm0sSOrMGHbWgPrpXNktQ5eh0ogOHo5rQ28qdiceHfQ4WdXfy9nIAV4a3mUUq9659FvIe7hbnG6npLcyWDvxSzBk-OeQ',
};

test('known-answer values', async () => {
  const keys = await deriveKeys(KAT.master);
  assert.equal(keys.auth, KAT.auth);
  assert.equal(await opaqueKey(keys, 'habits', 'h1'), KAT.k);
  const doc = { id: 'h1', updatedAt: '2026-12-08T09:30:00.000Z', deletedAt: null, name: 'Hardlopen' };
  const wire = await seal(keys, 'habits', doc, { iv: Uint8Array.from({ length: 12 }, (_, i) => i) });
  assert.equal(wire.blob, KAT.blob);
  assert.deepEqual(await open(keys, wire), { ok: true, coll: 'habits', doc });
  assert.equal((await open(keys, { ...wire, updated_at: '2026-12-08T09:30:00.001Z' })).why, 'tag');
});

test('base64url is strict', () => {
  assert.equal(fromB64u('AAE', 2)?.length, 2);
  assert.equal(fromB64u('AAF'), null); // non-zero trailing bits
  assert.equal(fromB64u('AA=='), null);
  assert.equal(toB64u(new Uint8Array([255, 254])), '__4');
});

test('pair links', () => {
  assert.equal(parsePairLink('tep://koppel?v=1&app=habitracer&s=0f1e2d3c-4b5a-4987-a6b5-c4d3e2f10123&m=' + KAT.master)?.app, 'habitracer');
  assert.equal(parsePairLink('tep://koppel?v=2&app=habitracer&s=0f1e2d3c-4b5a-4987-a6b5-c4d3e2f10123&m=' + KAT.master), null);
  assert.equal(parsePairLink('https://example.com'), null);
});

test('stamp is canonical and monotonic', () => {
  const future = new Date(Date.now() + 60_000).toISOString();
  const s = stamp(future);
  assert.ok(isCanonicalTs(s));
  assert.ok(s > future);
});

// In-memory server with the SQL semantics (last writer wins on updated_at, rev per space).
function fakeServer() {
  const spaces = new Map();
  const hash = (a) => a;
  return {
    async createSpace(auth, app) {
      const id = crypto.randomUUID();
      spaces.set(id, { auth: hash(auth), app, rev: 0, docs: new Map() });
      return id;
    },
    async check(space, auth) {
      const s = spaces.get(space);
      if (!s || s.auth !== auth) throw Object.assign(new Error('auth'), { kind: 'auth' });
      return { app: s.app, rev: s.rev, docs: s.docs.size };
    },
    async push(space, auth, docs) {
      const s = spaces.get(space);
      if (!s || s.auth !== auth) throw new Error('auth');
      const results = docs.map((d) => {
        const old = s.docs.get(d.k);
        if (old && old.updated_at === d.updated_at) return 'ok';
        if (old && old.updated_at > d.updated_at) return 'stale';
        s.docs.set(d.k, { ...d, rev: ++s.rev });
        return 'ok';
      });
      return { results, rev: s.rev };
    },
    async pull(space, auth, since, limit = 500) {
      const s = spaces.get(space);
      if (!s || s.auth !== auth) throw new Error('auth');
      const all = [...s.docs.values()].filter((d) => d.rev > since).sort((a, b) => a.rev - b.rev);
      const docs = all.slice(0, limit);
      const rev = docs.length ? docs[docs.length - 1].rev : since;
      return { docs, rev, more: all.length > docs.length };
    },
    async deleteSpace(space) {
      spaces.delete(space);
      return { ok: true };
    },
  };
}
const memStore = () => {
  const m = new Map();
  return { get: (k) => m.get(k) ?? null, set: (k, v) => m.set(k, v), remove: (k) => m.delete(k) };
};

test('two devices converge, last writer wins, tombstones travel', async () => {
  const rpc = fakeServer();
  const seenA = [];
  const seenB = [];
  const a = createSync({ app: 'habitbattle', store: memStore(), rpc, onRemote: (c) => seenA.push(...c) });
  const b = createSync({ app: 'habitbattle', store: memStore(), rpc, onRemote: (c) => seenB.push(...c) });
  const h1 = { id: 'h1', updatedAt: stamp(), deletedAt: null, name: 'Houding' };
  await a.createSpace([{ coll: 'habits', doc: h1 }]);
  await b.join(a.link());
  assert.deepEqual(seenB.map((x) => x.doc.name), ['Houding']);

  const h1b = { ...h1, updatedAt: stamp(h1.updatedAt), name: 'Rechtop' };
  b.put('habits', h1b);
  await b.syncNow();
  await a.syncNow();
  assert.equal(seenA.at(-1).doc.name, 'Rechtop');

  // Concurrent edits: the later updatedAt wins on both sides.
  const early = { ...h1b, updatedAt: stamp(h1b.updatedAt), name: 'A-versie' };
  const late = { ...h1b, updatedAt: stamp(early.updatedAt), name: 'B-versie' };
  a.put('habits', early);
  b.put('habits', late);
  await b.syncNow();
  await a.syncNow();
  await b.syncNow();
  assert.equal(seenA.at(-1).doc.name, 'B-versie');

  const gone = { ...late, updatedAt: stamp(late.updatedAt), deletedAt: stamp(late.updatedAt) };
  a.put('habits', gone);
  await a.syncNow();
  await b.syncNow();
  assert.ok(seenB.at(-1).doc.deletedAt);
});

test('a join with the wrong app is refused', async () => {
  const rpc = fakeServer();
  const a = createSync({ app: 'habitracer', store: memStore(), rpc, onRemote: () => {} });
  await a.createSpace([]);
  const b = createSync({ app: 'habitbattle', store: memStore(), rpc, onRemote: () => {} });
  await assert.rejects(b.join(a.link()));
  // A link whose app parameter was changed still points at a habitracer space: refused, nothing stored.
  await assert.rejects(b.join(a.link().replace('app=habitracer', 'app=habitbattle')));
  assert.equal(b.paired, false);
});
