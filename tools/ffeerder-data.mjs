#!/usr/bin/env node
// Copies the tips of Ffeerder (formerly the web app "Te Laat Geleerd") into the Android apps as one JSON file.
//
//   node tools/ffeerder-data.mjs <path to a Ffeerder checkout>
//
// Reads data/categories.json and data/tips/*.json there, checks every tip (ids, category, lengths, tags, no emoji)
// and writes lessen/src/main/assets/lessen/tips.json. Stops with a list of problems instead of writing a bad file.
import { readFileSync, writeFileSync, readdirSync, mkdirSync } from 'node:fs';
import { join, dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const repo = process.argv[2];
if (!repo) {
  console.error('Usage: node tools/ffeerder-data.mjs <path to Ffeerder>');
  process.exit(2);
}
const here = dirname(fileURLToPath(import.meta.url));
const out = resolve(here, '../lessen/src/main/assets/lessen/tips.json');

const { categories, tags } = JSON.parse(readFileSync(join(repo, 'data/categories.json'), 'utf8'));
const dir = join(repo, 'data/tips');
const tips = readdirSync(dir).filter((f) => f.endsWith('.json')).sort()
  .flatMap((f) => JSON.parse(readFileSync(join(dir, f), 'utf8')));

const problems = [];
const catIds = new Set(categories.map((c) => c.id));
const ICONS = new Set(['geld', 'woning', 'gezondheid', 'mobiliteit', 'opvoeding', 'tuin', 'werk', 'sport', 'juridisch', 'overig', 'ouders']);
for (const c of categories) {
  if (!ICONS.has(c.icon)) problems.push(`category ${c.id}: unknown icon ${c.icon}`);
  if (!/^#[0-9A-F]{6}$/i.test(c.color)) problems.push(`category ${c.id}: bad color ${c.color}`);
}
// Pictographs and dingbats: Ffeerder shows monochrome icons, never emoji.
const EMOJI = /[\u{1F000}-\u{1FAFF}\u{2600}-\u{27BF}\u{2B00}-\u{2BFF}\u{FE0F}]/u;
const seen = new Set();
const titles = new Set();
for (const t of tips) {
  const at = `tip ${t.id}`;
  if (!Number.isInteger(t.id) || t.id < 1) problems.push(`${at}: bad id`);
  if (seen.has(t.id)) problems.push(`${at}: duplicate id`);
  seen.add(t.id);
  if (titles.has(t.title)) problems.push(`${at}: duplicate title`);
  titles.add(t.title);
  if (!catIds.has(t.categoryId)) problems.push(`${at}: unknown category ${t.categoryId}`);
  const len = (field, max) => {
    if (typeof t[field] !== 'string' || !t[field].trim()) problems.push(`${at}: ${field} missing`);
    else if (t[field].length > max) problems.push(`${at}: ${field} longer than ${max}`);
  };
  len('title', 60);
  len('shortText', 200);
  len('why', 450);
  len('watch', 300);
  if (!Array.isArray(t.how) || t.how.length < 3 || t.how.length > 5) problems.push(`${at}: how needs 3 to 5 steps`);
  else t.how.forEach((s, i) => { if (typeof s !== 'string' || !s.trim() || s.length > 140) problems.push(`${at}: step ${i + 1}`); });
  if (!Array.isArray(t.tags) || t.tags.length < 2 || t.tags.length > 4) problems.push(`${at}: needs 2 to 4 tags`);
  else t.tags.forEach((g) => { if (!(g in tags)) problems.push(`${at}: unknown tag ${g}`); });
  if (EMOJI.test(JSON.stringify(t))) problems.push(`${at}: contains an emoji`);
}
if (problems.length) {
  console.error(problems.join('\n'));
  process.exit(1);
}

tips.sort((a, b) => a.id - b.id);
const data = {
  format: 1,
  categories,
  tags,
  tips: tips.map(({ id, categoryId, title, shortText, why, how, watch, tags: tg }) => ({ id, categoryId, title, shortText, why, how, watch, tags: tg })),
};
mkdirSync(dirname(out), { recursive: true });
writeFileSync(out, JSON.stringify(data) + '\n');
const per = categories.map((c) => `${c.name} ${tips.filter((t) => t.categoryId === c.id).length}`).join(', ');
console.log(`${tips.length} tips written to ${out}\n${per}`);
