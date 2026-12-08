#!/usr/bin/env node
// Builds the world map of the Tijdlijn from Natural Earth (public domain, naturalearthdata.com).
//
//   node tools/tijdlijn-map.mjs <ne_50m_admin_0_countries.geojson>
//
// The file is in https://github.com/nvkelso/natural-earth-vector/tree/master/geojson. This keeps the outline of
// every country (holes and Antarctica left out), simplified to about 3 km, with its Dutch name and the regions of the
// web app it belongs to, and for each view of the map a grid of dots that says which country lies under each dot (the
// phone's dot map). It writes geschiedenis/src/main/assets/geschiedenis/world.bin, read by WorldGeometry.kt.
//
// Format, big-endian: "TLKM", version (u8); the region ids (u8 count, then u16 length + UTF-8 each); the countries,
// largest first (u16 count; each: name as u16 length + UTF-8, region bits u16, flags u8, rings u16, and each ring as
// u16 points followed by longitude and latitude in hundredths of a degree as i16); the views (u8 count; each: id u8,
// the Equal Earth bounds as four f32, columns u16, rows u16, and per dot a u16: 0xFFFF for sea, else the country
// index, with bit 15 set east of 60° E).
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const input = process.argv[2];
if (!input) {
  console.error('Usage: node tools/tijdlijn-map.mjs <ne_50m_admin_0_countries.geojson>');
  process.exit(2);
}
const here = dirname(fileURLToPath(import.meta.url));
const out = resolve(here, '../geschiedenis/src/main/assets/geschiedenis/world.bin');

// The regions of the web app, in the order of their bits.
const REGIONS = ['europa', 'azie', 'afrika', 'amerika', 'oceanie', 'midden-oosten', 'centraal-azie', 'zuidoost-azie',
  'latijns-amerika', 'caraiben', 'noord-afrika'];
const NOT_MIDDLE_EAST = new Set(['Armenia', 'Azerbaijan', 'Georgia']);
function regionsOf(p) {
  const r = new Set();
  const c = p.CONTINENT, s = p.SUBREGION, n = p.NAME;
  if (c === 'Europe') r.add('europa');
  if (c === 'Asia') r.add('azie');
  if (c === 'Africa') r.add('afrika');
  if (c === 'North America' || c === 'South America') r.add('amerika');
  if (c === 'Oceania') r.add('oceanie');
  if ((s === 'Western Asia' && !NOT_MIDDLE_EAST.has(n)) || n === 'Iran') r.add('midden-oosten');
  if (s === 'Central Asia' || n === 'Afghanistan' || n === 'Mongolia') r.add('centraal-azie');
  if (s === 'South-Eastern Asia') r.add('zuidoost-azie');
  if (c === 'South America' || s === 'Central America') r.add('latijns-amerika');
  if (s === 'Caribbean') r.add('caraiben');
  if (s === 'Northern Africa') r.add('noord-afrika');
  // Russia is Europe up to the Urals and Asia beyond (60° E); the map splits it there.
  if (n === 'Russia') { r.add('europa'); r.add('azie'); }
  return REGIONS.reduce((bits, id, i) => (r.has(id) ? bits | (1 << i) : bits), 0);
}
// Shorter than Natural Earth's Dutch names, for the caption under the map.
const NAMES = {
  'United States of America': 'Verenigde Staten', 'United Kingdom': 'Verenigd Koninkrijk',
  'Dem. Rep. Congo': 'Congo-Kinshasa', 'Congo': 'Congo-Brazzaville', 'Central African Rep.': 'Centraal-Afrikaanse Republiek',
  'Bosnia and Herz.': 'Bosnië en Herzegovina', 'Dominican Rep.': 'Dominicaanse Republiek', 'Czechia': 'Tsjechië',
  'Netherlands': 'Nederland', 'Vatican': 'Vaticaanstad', 'China': 'China', 'United Arab Emirates': 'Ver. Arabische Emiraten',
};

// Equal Earth (Šavrič, Patterson and Jenny 2018), on the unit sphere.
const A1 = 1.340264, A2 = -0.081106, A3 = 0.000893, A4 = 0.003796, M = Math.sqrt(3) / 2;
function project(lon, lat) {
  const l = lon * Math.PI / 180, t = Math.asin(M * Math.sin(lat * Math.PI / 180));
  const t2 = t * t, t6 = t2 * t2 * t2;
  return [2 * Math.sqrt(3) * l * Math.cos(t) / (3 * (9 * A4 * t6 * t2 + 7 * A3 * t6 + 3 * A2 * t2 + A1)),
    t * (A1 + A2 * t2 + t6 * (A3 + A4 * t2))];
}
function unproject(x, y) {
  let t = y;
  for (let i = 0; i < 20; i++) {
    const t2 = t * t, t6 = t2 * t2 * t2;
    const f = t * (A1 + A2 * t2 + t6 * (A3 + A4 * t2)) - y;
    t -= f / (A1 + 3 * A2 * t2 + t6 * (7 * A3 + 9 * A4 * t2));
  }
  const t2 = t * t, t6 = t2 * t2 * t2;
  const lon = x * 3 * (9 * A4 * t6 * t2 + 7 * A3 * t6 + 3 * A2 * t2 + A1) / (2 * Math.sqrt(3) * Math.cos(t));
  return [lon * 180 / Math.PI, Math.asin(Math.sin(t) / M) * 180 / Math.PI];
}

// Douglas–Peucker on a closed ring, in degrees.
function simplify(ring, tol) {
  const pts = ring.slice(0, -1);
  if (pts.length < 4) return pts;
  const keep = new Uint8Array(pts.length);
  keep[0] = 1;
  let far = 0, best = -1;
  for (let i = 1; i < pts.length; i++) {
    const d = (pts[i][0] - pts[0][0]) ** 2 + (pts[i][1] - pts[0][1]) ** 2;
    if (d > best) { best = d; far = i; }
  }
  keep[far] = 1;
  const stack = [[0, far], [far, pts.length]];
  while (stack.length) {
    const [a, b] = stack.pop();
    const p = pts[a], q = pts[b % pts.length];
    let idx = -1, dmax = tol;
    for (let i = a + 1; i < b; i++) {
      const d = segDist(pts[i], p, q);
      if (d > dmax) { dmax = d; idx = i; }
    }
    if (idx >= 0) { keep[idx] = 1; stack.push([a, idx], [idx, b]); }
  }
  return pts.filter((_, i) => keep[i]);
}
function segDist([x, y], [x1, y1], [x2, y2]) {
  const dx = x2 - x1, dy = y2 - y1, l = dx * dx + dy * dy;
  const t = l ? Math.max(0, Math.min(1, ((x - x1) * dx + (y - y1) * dy) / l)) : 0;
  return Math.hypot(x - x1 - t * dx, y - y1 - t * dy);
}
const area = (r) => Math.abs(r.reduce((s, [x, y], i) => { const [x2, y2] = r[(i + 1) % r.length]; return s + x * y2 - x2 * y; }, 0) / 2);

const doc = JSON.parse(readFileSync(input, 'utf8'));
const countries = [];
for (const f of doc.features) {
  const p = f.properties;
  if (p.CONTINENT === 'Antarctica') continue;
  const polys = f.geometry.type === 'MultiPolygon' ? f.geometry.coordinates : [f.geometry.coordinates];
  const outer = polys.map((pl) => pl[0]);
  const biggest = Math.max(...outer.map(area));
  const rings = [];
  for (const r of outer) {
    const a = area(r);
    if (a < 0.01 && a < biggest) continue; // islets; a country's own main island always stays
    const s = simplify(r, 0.03).map(([x, y]) => [Math.round(x * 100), Math.round(Math.max(-89.99, Math.min(89.99, y)) * 100)]);
    const dedup = s.filter((pt, i) => i === 0 || pt[0] !== s[i - 1][0] || pt[1] !== s[i - 1][1]);
    if (dedup.length >= 3) rings.push(dedup);
  }
  if (!rings.length) continue;
  countries.push({
    name: NAMES[p.NAME] ?? p.NAME_NL ?? p.NAME, regions: regionsOf(p), flags: p.NAME === 'Russia' ? 1 : 0, rings,
    area: rings.reduce((s, r) => s + area(r), 0),
  });
}
// Largest first, so enclaves (Lesotho, San Marino) are drawn over the country around them.
countries.sort((a, b) => b.area - a.area);

function inside(ring, lon, lat) {
  let c = false;
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
    const [x1, y1] = ring[j], [x2, y2] = ring[i];
    if ((y1 > lat) !== (y2 > lat) && lon < (x2 - x1) * (lat - y1) / (y2 - y1) + x1) c = !c;
  }
  return c;
}
for (const c of countries) {
  c.boxes = c.rings.map((r) => [Math.min(...r.map((p) => p[0])), Math.max(...r.map((p) => p[0])), Math.min(...r.map((p) => p[1])), Math.max(...r.map((p) => p[1]))]);
}
// The smallest country under the point, so an enclave wins over the country around it.
function countryAt(lon, lat) {
  const x = lon * 100, y = lat * 100;
  for (let i = countries.length - 1; i >= 0; i--) {
    const c = countries[i];
    for (let k = 0; k < c.rings.length; k++) {
      const [x0, x1, y0, y1] = c.boxes[k];
      if (x < x0 || x > x1 || y < y0 || y > y1) continue;
      if (inside(c.rings[k], x, y)) return i;
    }
  }
  return -1;
}

// The views of WorldMap.kt: the world, and Europe for events there. Their bounds come from a 2° grid, as the app's.
const VIEWS = [
  { id: 0, lon0: -180, lon1: 180, lat0: -58, lat1: 84, cols: 120 },
  { id: 1, lon0: -14, lon1: 40, lat0: 34, lat1: 62, cols: 104 },
];
for (const v of VIEWS) {
  let x0 = Infinity, x1 = -Infinity, y0 = Infinity, y1 = -Infinity;
  for (let lo = v.lon0; lo <= v.lon1; lo += 2) {
    for (let la = v.lat0; la <= v.lat1; la += 2) {
      const [x, y] = project(lo, la);
      x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, -y); y1 = Math.max(y1, -y);
    }
  }
  Object.assign(v, { x0, x1, y0, y1 });
  const pitch = (x1 - x0) / v.cols;
  v.rows = Math.round((y1 - y0) / pitch);
  v.cells = new Uint16Array(v.cols * v.rows).fill(0xffff);
  for (let r = 0; r < v.rows; r++) {
    for (let c = 0; c < v.cols; c++) {
      const [lon, lat] = unproject(x0 + (c + 0.5) * pitch, -(y0 + (r + 0.5) * pitch));
      if (!(lon >= -180 && lon <= 180)) continue;
      const i = countryAt(lon, lat);
      if (i >= 0) v.cells[r * v.cols + c] = i | (lon >= 60 ? 0x8000 : 0);
    }
  }
}

const parts = [];
const u8 = (n) => parts.push(Buffer.from([n]));
const u16 = (n) => { const b = Buffer.alloc(2); b.writeUInt16BE(n); parts.push(b); };
const i16 = (n) => { const b = Buffer.alloc(2); b.writeInt16BE(n); parts.push(b); };
const f32 = (n) => { const b = Buffer.alloc(4); b.writeFloatBE(n); parts.push(b); };
const str = (s) => { const b = Buffer.from(s, 'utf8'); u16(b.length); parts.push(b); };
parts.push(Buffer.from('TLKM'));
u8(1);
u8(REGIONS.length);
REGIONS.forEach(str);
u16(countries.length);
for (const c of countries) {
  str(c.name); u16(c.regions); u8(c.flags); u16(c.rings.length);
  for (const r of c.rings) { u16(r.length); for (const [x, y] of r) { i16(x); i16(y); } }
}
u8(VIEWS.length);
for (const v of VIEWS) {
  u8(v.id); f32(v.x0); f32(v.y0); f32(v.x1); f32(v.y1); u16(v.cols); u16(v.rows);
  const b = Buffer.alloc(v.cells.length * 2);
  v.cells.forEach((n, i) => b.writeUInt16BE(n, i * 2));
  parts.push(b);
}
const bin = Buffer.concat(parts);
writeFileSync(out, bin);
const points = countries.reduce((s, c) => s + c.rings.reduce((t, r) => t + r.length, 0), 0);
console.log(`${countries.length} countries, ${points} points, views ${VIEWS.map((v) => `${v.cols}×${v.rows}`).join(', ')}: ${bin.length} bytes → ${out}`);
