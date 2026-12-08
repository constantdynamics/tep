#!/usr/bin/env node
// Copies the events of Geschiedeniskanalen (the web app "Tijdlijn") into the Android apps as one JSON file.
//
//   node --experimental-strip-types tools/tijdlijn-data.mjs <path to a geschiedeniskanalen checkout>
//
// Reads src/data/events.ts and src/version.ts there (Node 22.6 or newer strips the TypeScript types), keeps the
// last copy of a duplicated id (as the web app does), drops references to events that do not exist, checks the
// categories and regions, and writes geschiedenis/src/main/assets/geschiedenis/events.json.
import { readFileSync, writeFileSync, mkdirSync, rmSync } from 'node:fs';
import { join, dirname, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const CATEGORIES = new Set(['kunst', 'oorlogen', 'uitvindingen', 'wetenschap', 'ontdekkingen', 'politiek', 'religie',
  'economie', 'gezondheid', 'natuur', 'sport', 'filosofie', 'architectuur', 'sociale-bewegingen', 'kolonialisme', 'media', 'leiders', 'personen']);
const REGIONS = new Set(['europa', 'azie', 'afrika', 'amerika', 'oceanie', 'midden-oosten', 'centraal-azie',
  'zuidoost-azie', 'latijns-amerika', 'caraiben', 'noord-afrika']);
const UNCERTAINTY = new Set(['exact', 'approximate', 'estimated']);

const repo = process.argv[2];
if (!repo) {
  console.error('Usage: node --experimental-strip-types tools/tijdlijn-data.mjs <path to geschiedeniskanalen>');
  process.exit(2);
}
const here = dirname(fileURLToPath(import.meta.url));
const out = resolve(here, '../geschiedenis/src/main/assets/geschiedenis/events.json');

// events.ts reads import.meta.env (Vite); outside Vite that does not exist.
const source = readFileSync(join(repo, 'src/data/events.ts'), 'utf8').replaceAll('import.meta.env.DEV', 'false');
const tmpDir = join(repo, 'src/data/.tijdlijn-export');
mkdirSync(tmpDir, { recursive: true });
const tmp = join(tmpDir, 'events.ts');
writeFileSync(tmp, source.replaceAll("from '../types'", "from '../../types'"));
let events;
try {
  ({ historicalEvents: events } = await import(pathToFileURL(tmp).href));
} finally {
  rmSync(tmpDir, { recursive: true, force: true });
}

const versionTs = readFileSync(join(repo, 'src/version.ts'), 'utf8');
const appVersion = /APP_VERSION\s*=\s*'([^']+)'/.exec(versionTs)?.[1] ?? '?';
const dataUpdated = /DATA_UPDATED\s*=\s*'([^']+)'/.exec(versionTs)?.[1] ?? '?';

const problems = [];
const ids = new Set(events.map((e) => e.id));
let droppedRefs = 0;
const refs = (list) => {
  const kept = (list ?? []).filter((id) => ids.has(id));
  droppedRefs += (list ?? []).length - kept.length;
  return kept;
};

const clean = events.map((e) => {
  if (!CATEGORIES.has(e.category)) problems.push(`${e.id}: unknown category ${e.category}`);
  if (!REGIONS.has(e.region)) problems.push(`${e.id}: unknown region ${e.region}`);
  if (!Number.isInteger(e.start) || !Number.isInteger(e.end)) problems.push(`${e.id}: years must be whole numbers`);
  if (e.end < e.start) problems.push(`${e.id}: ends before it starts`);
  const o = {
    id: e.id,
    name: e.name,
    start: e.start,
    end: e.end,
    category: e.category,
    region: e.region,
    description: e.description,
    image: e.image,
    funFacts: e.funFacts ?? [],
    popularityScore: e.popularityScore ?? 50,
    uncertaintyLevel: UNCERTAINTY.has(e.uncertaintyLevel) ? e.uncertaintyLevel : 'exact',
    relatedEvents: refs(e.relatedEvents),
  };
  const extra = (e.categories ?? []).filter((c) => c !== e.category && CATEGORIES.has(c));
  if (extra.length) o.categories = extra;
  if (e.subCategory) o.subCategory = e.subCategory;
  if (e.teaserQuestion) o.teaserQuestion = e.teaserQuestion;
  if (e.wikipediaUrl) o.wikipediaUrl = e.wikipediaUrl;
  if (e.tags?.length) o.tags = e.tags;
  const causes = refs(e.causes);
  const effects = refs(e.effects);
  if (causes.length) o.causes = causes;
  if (effects.length) o.effects = effects;
  return o;
});

if (problems.length) {
  console.error(problems.join('\n'));
  process.exit(1);
}

const doc = {
  meta: { source: 'geschiedeniskanalen', appVersion, dataUpdated, count: clean.length },
  events: clean,
};
mkdirSync(dirname(out), { recursive: true });
writeFileSync(out, JSON.stringify(doc) + '\n');
console.log(`${clean.length} events (web app ${appVersion}, data ${dataUpdated}); ${droppedRefs} references to missing events dropped → ${out}`);
