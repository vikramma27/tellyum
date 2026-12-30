// Usage: node food/build.mjs <folder with the USDA SR Legacy CSV files> [--show]
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { NUTRIENTS, ALLERGENS, DIETS, CATS, STATES, UNITS, LOOKS, norm, round, compute } from './lib.mjs';

const here = path.dirname(fileURLToPath(import.meta.url));
const out = path.join(here, '../core/src/main/resources/foods.json');
const usda = process.argv[2];
const show = process.argv.includes('--show');
if (!usda) { console.error('Give the USDA CSV folder.'); process.exit(1); }
const errors = [];
const fail = m => errors.push(m);

const csvRow = l => [...l.matchAll(/("(?:[^"]|"")*"|[^,]*)(?:,|$)/g)].map(m => m[1].startsWith('"') ? m[1].slice(1, -1).replace(/""/g, '"') : m[1]);
const table = (file, cols, each) => {
  const lines = fs.readFileSync(path.join(usda, file), 'utf8').split(/\r?\n/);
  const head = csvRow(lines[0]);
  const at = cols.map(c => { const i = head.indexOf(c); if (i < 0) throw new Error(`${file}: no column ${c}`); return i; });
  for (let i = 1; i < lines.length; i++) if (lines[i]) { const r = csvRow(lines[i]); each(at.map(k => r[k])); }
};
const rows = (file, n) => fs.readFileSync(path.join(here, file), 'utf8').split(/\r?\n/)
  .filter(l => l && !l.startsWith('#')).map(l => { const r = l.split('|'); if (r.length !== n) fail(`${file}: ${r[0]} has ${r.length} fields, not ${n}`); return r.map(x => (x ?? '').trim()); });
const list = (s, sep) => s ? s.split(sep).map(x => x.trim()).filter(Boolean) : [];
const pair = s => { const i = s.lastIndexOf(' '); return [s.slice(0, i), Number(s.slice(i + 1))]; };

const SETS = {
  '@curry': 'cup 205,katori 150,ladle 80,bowl 250,tbsp 15',
  '@rice': 'cup 155,bowl 240,plate 300,ladle 80,katori 125',
  '@poriyal': 'cup 130,katori 100,ladle 50,tbsp 12',
  '@chutney': 'tbsp 16,ladle 60,katori 140,cup 200',
  '@drink': 'tumbler 155,cup 205,glass 255',
  '@sundal': 'cup 145,katori 115,handful 40,bowl 200',
  '@podi': 'tbsp 8,tsp 2.7',
};
const units = s => list(s, ',').flatMap(u => u.startsWith('@') ? list(SETS[u] ?? (fail(`unit set ${u}`), ''), ',') : [u]).map(pair);

// direct*.txt, recipes*.txt: more than one file each, so that the lists stay readable. aliases*.txt: id|name;name for foods that stand elsewhere.
const files = k => fs.readdirSync(here).filter(f => new RegExp(`^${k}(-[a-z]+)?\\.txt$`).test(f)).sort();
const direct = files('direct').flatMap(f => rows(f, 15)), dishes = files('recipes').flatMap(f => rows(f, 15));
for (const [id, more] of files('aliases').flatMap(f => rows(f, 2))) {
  const d = direct.find(r => r[0] === id), r = d ?? dishes.find(x => x[0] === id), k = d ? 4 : 3;
  if (r) r[k] = [r[k], more].filter(Boolean).join(';'); else fail(`aliases: no food ${id}`);
}

// USDA rows we need
const want = new Map(direct.map(r => [r[1], { n: {} }]));
table('food.csv', ['fdc_id', 'data_type', 'description'], ([id, t, d]) => { if (want.has(id) && t === 'sr_legacy_food') want.get(id).d = d; });
table('food_nutrient.csv', ['fdc_id', 'nutrient_id', 'amount'], ([id, k, a]) => { if (want.has(id) && a !== '') want.get(id).n[k] = Number(a); });

// cofid.txt: rows of the British table, already in our order of nutrients. Empty: not known.
for (const [code, d, ...v] of rows('cofid.txt', 10)) { const x = want.get(`cofid:${code}`); if (x) { x.d = d; NUTRIENTS.forEach((k, i) => { if (v[i] !== '') x.n[k] = Number(v[i]); }); } }

const foods = new Map();
const add = f => { if (foods.has(f.id)) fail(`duplicate id ${f.id}`); foods.set(f.id, f); };
const sortAllergens = s => ALLERGENS.filter(a => s.has(a));
const make = (id, en, ta, alias, cat, state, prep, look, diet, allergens, u, def, note) => {
  const f = { id, en, ta, alias: [...new Set(list(alias, ';'))].filter(a => norm(a) !== norm(en) && norm(a) !== norm(ta)), cat, state, prep, look, diet, allergens, n: null, units: units(u), def: pair(def) };
  if (note) f.note = note;
  return f;
};

for (const [id, fdc, en, ta, alias, cat, state, prep, look, diet, al, u, def, est, note] of direct) {
  const src = want.get(fdc);
  if (!src.d) { fail(`${id}: no row ${fdc} in the sources`); continue; }
  for (const a of list(al, ',')) if (!ALLERGENS.includes(a)) fail(`${id}: allergen ${a}`);
  const f = make(id, en, ta, alias, cat, state, prep, look, diet, sortAllergens(new Set(list(al, ','))), u, def, note);
  f.n = NUTRIENTS.map((k, i) => round(src.n[k] ?? null, i));
  if (f.n[0] === null) fail(`${id}: no energy value`);
  f.src = fdc.startsWith('cofid:') ? fdc : `fdc:${fdc}`;
  f.conf = est === 'E' ? 'estimated' : 'measured';
  add(f);
}

const byId = new Map(dishes.map(r => [r[0], r]));
if (byId.size !== dishes.length) for (const r of dishes) if (byId.get(r[0]) !== r) fail(`duplicate recipe ${r[0]}`);
const busy = new Set();
const get = id => {
  if (foods.has(id)) return foods.get(id);
  if (!byId.has(id)) { fail(`unknown ingredient ${id}`); return null; }
  if (busy.has(id)) { fail(`recipe loop at ${id}`); return null; }
  busy.add(id);
  const [, en, ta, alias, cat, state, prep, look, flags, u, def, yieldG, loss, items, note] = byId.get(id);
  const recipe = { yield: Number(yieldG), items: list(items, ',').map(pair) };
  for (const [i, g] of recipe.items) if (!(g > 0)) fail(`${id}: bad amount for ${i}`);
  const parts = recipe.items.map(([i, g]) => [get(i), g]);
  if (parts.some(p => !p[0])) { busy.delete(id); return null; }
  const solid = recipe.items.reduce((s, x) => s + x[1], 0);
  const need = recipe.yield / (1 - Number(loss) / 100) - solid;
  const water = need < 3 ? 0 : Math.ceil(need / 5) * 5;
  if (water >= 5) recipe.items.push(['water', water]);
  if (recipe.yield > solid + Math.max(water, 0) + 0.5) fail(`${id}: yield ${recipe.yield} is more than what goes in (${solid + water})`);
  const fl = new Set(list(flags, ','));
  const al = new Set(parts.flatMap(p => p[0].allergens));
  if (fl.has('hing')) al.add('gluten');
  for (const x of fl) if (x[0] === '+') al.add(x.slice(1)); else if (!['hing', 'est', 'veg'].includes(x)) fail(`${id}: flag ${x}`);
  const diet = DIETS[Math.max(fl.has('veg') ? 1 : 0, ...parts.map(p => DIETS.indexOf(p[0].diet)))];
  const f = make(id, en, ta, alias, cat, state, prep, look, diet, sortAllergens(al), u, def, note);
  f.n = compute(recipe, i => foods.get(i));
  f.src = 'recipe';
  f.conf = fl.has('est') || parts.some(([p, g]) => p.conf === 'estimated' && g / solid >= 0.02) ? 'estimated' : 'calculated';
  f.recipe = recipe;
  add(f);
  return f;
};
for (const r of dishes) get(r[0]);

// Every name must lead to one food only.
const owner = new Map();
for (const f of foods.values()) {
  if (!f.ta || !/[\u0B80-\u0BFF]/.test(f.ta)) fail(`${f.id}: no Tamil name`);
  if (!f.units.length) fail(`${f.id}: no units`);
  for (const [u, g] of f.units) if (!UNITS.has(u) || !(g > 0)) fail(`${f.id}: unit ${u} ${g}`);
  if (new Set(f.units.map(u => u[0])).size !== f.units.length) fail(`${f.id}: unit given twice`);
  if (!f.units.some(u => u[0] === f.def[0]) || !(f.def[1] > 0)) fail(`${f.id}: default unit ${f.def}`);
  if (!CATS.has(f.cat)) fail(`${f.id}: cat ${f.cat}`);
  if (!STATES.has(f.state)) fail(`${f.id}: state ${f.state}`);
  if (!LOOKS.has(f.look)) fail(`${f.id}: look ${f.look}`);
  if (!DIETS.includes(f.diet)) fail(`${f.id}: diet ${f.diet}`);
  for (const a of new Set([f.en, f.ta, ...f.alias].map(norm))) {
    if (owner.has(a)) fail(`name "${a}" is in both ${owner.get(a)} and ${f.id}`);
    owner.set(a, f.id);
  }
}

// cook.txt: which foods are ingredients. maybe.txt: what a word means in a kitchen, likeliest first. names*.txt: other languages, never used to guess at a slip of the finger.
const text = f => fs.readFileSync(path.join(here, f), 'utf8').split(/\r?\n/).filter(l => l && !l.startsWith('#'));
const not = new Set();
for (const l of text('cook.txt')) for (const id of l.replace(/^not:/, '').trim().split(/\s+/)) {
  if (l.startsWith('not:')) { not.add(id); continue; }
  const f = foods.get(id); if (!f) fail(`cook: no food ${id}`); else if (f.cook) fail(`cook: ${id} twice`); else f.cook = true;
}
for (const f of foods.values()) if (f.state === 'raw' && !f.cook && !not.has(f.id)) fail(`cook: is ${f.id} an ingredient?`);
const said = new Set();
for (const [words, ids] of rows('maybe.txt', 2)) for (const w of new Set(list(words, ';').map(norm))) {
  if (said.has(w)) fail(`maybe: "${w}" twice`); said.add(w);
  ids.split(' ').forEach((id, i) => { const f = foods.get(id); if (!f?.cook) fail(`maybe: ${id} is no ingredient`); else (f.said ??= {})[w] = i; });
}
for (const [id, more] of files('names').flatMap(f => rows(f, 2))) {
  const f = foods.get(id); if (!f) { fail(`names: no food ${id}`); continue; }
  for (const n of new Set(list(more, ';').map(norm))) {
    if (owner.get(n) === id || said.has(n)) continue;
    if (owner.has(n)) {
      // A dish keeps its name at the table; in the kitchen the word means the raw thing.
      if (foods.get(owner.get(n)).cook) fail(`names: "${n}" for ${id} is already ${owner.get(n)}`); else { said.add(n); (f.said ??= {})[n] = 0; }
      continue;
    }
    owner.set(n, id); (f.other ??= []).push(n);
  }
}

if (show) for (const f of foods.values()) console.log([f.id, f.src === 'recipe' ? '' : `${f.src} ${want.get(f.src.replace('fdc:', '')).d}`, f.n.join(' '), f.conf].join(' | '));
if (errors.length) { console.error(errors.join('\n')); console.error(`${errors.length} errors, nothing written`); process.exit(1); }
const order = ['id', 'en', 'ta', 'alias', 'other', 'said', 'cook', 'cat', 'state', 'prep', 'look', 'diet', 'allergens', 'n', 'units', 'def', 'src', 'conf', 'note', 'recipe'];
const line = f => JSON.stringify(Object.fromEntries(order.filter(k => f[k] !== undefined).map(k => [k, f[k]])));
fs.mkdirSync(path.dirname(out), { recursive: true });
fs.writeFileSync(out, `{"version":1,"generated":"2026-12-29","foods":[\n${[...foods.values()].map(line).join(',\n')}\n]}\n`);
console.log(`${foods.size} foods written`);
