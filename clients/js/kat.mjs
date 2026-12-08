// Prints the appsync known-answer values (PROTOCOL.md §7). Run: node clients/js/kat.mjs
import { deriveKeys, seal, open, toB64u, opaqueKey, pairLink, parsePairLink } from './appsync.js';
const master = toB64u(Uint8Array.from({ length: 32 }, (_, i) => i));
const keys = await deriveKeys(master);
const doc = { id: 'h1', updatedAt: '2026-12-08T09:30:00.000Z', deletedAt: null, name: 'Hardlopen' };
const iv = Uint8Array.from({ length: 12 }, (_, i) => i);
const wire = await seal(keys, 'habits', doc, { iv });
const o = await open(keys, wire);
const space = '0f1e2d3c-4b5a-4987-a6b5-c4d3e2f10123';
const link = pairLink({ app: 'habitracer', space, master });
console.log(JSON.stringify({ master, auth: keys.auth, k: await opaqueKey(keys, 'habits', 'h1'), doc, iv: Buffer.from(iv).toString('hex'), blob: wire.blob, open: o, link, parsed: parsePairLink(link) }, null, 2));
