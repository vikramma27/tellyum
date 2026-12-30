// Usage: node food/check.mjs [--table]   Checks core/src/main/resources/foods.json on its own, without the USDA files.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { NAMES, CATS, STATES, DIETS, ALLERGENS, UNITS, CONFS, LOOKS, norm, compute } from './lib.mjs';

const file = path.join(path.dirname(fileURLToPath(import.meta.url)), '../core/src/main/resources/foods.json');
const text = fs.readFileSync(file, 'utf8');
const db = JSON.parse(text);
const errors = [], warnings = [];
const byId = new Map(db.foods.map(f => [f.id, f]));
const bad = (f, m) => errors.push(`${f.id}: ${m}`);
const KEYS = new Set(['id', 'en', 'ta', 'alias', 'other', 'said', 'cook', 'cat', 'state', 'prep', 'look', 'diet', 'allergens', 'n', 'units', 'def', 'src', 'conf', 'note', 'recipe']);

if (db.version !== 1 || !/^\d{4}-\d\d-\d\d$/.test(db.generated)) errors.push('header is wrong');
if (byId.size !== db.foods.length) errors.push('duplicate ids');
if (text.trim().split('\n').length !== db.foods.length + 2) errors.push('not one food per line');

const owner = new Map();
for (const f of db.foods) {
  for (const k of Object.keys(f)) if (!KEYS.has(k)) bad(f, `unknown field ${k}`);
  for (const k of ['id', 'en', 'ta', 'prep', 'src']) if (typeof f[k] !== 'string' || !f[k]) bad(f, `no ${k}`);
  if (!/^[a-z0-9_]+$/.test(f.id)) bad(f, 'id characters');
  if (!/^[\u0B80-\u0BFF\u200c\d\s().,/-]+$/.test(f.ta)) bad(f, `Tamil name "${f.ta}"`);
  if (!CATS.has(f.cat)) bad(f, `cat ${f.cat}`);
  if (!STATES.has(f.state)) bad(f, `state ${f.state}`);
  if (!LOOKS.has(f.look)) bad(f, `look ${f.look}`);
  if (!DIETS.includes(f.diet)) bad(f, `diet ${f.diet}`);
  if (!CONFS.has(f.conf)) bad(f, `conf ${f.conf}`);
  if (!Array.isArray(f.alias) || !f.alias.length) bad(f, 'no alias');
  for (const a of f.allergens) if (!ALLERGENS.includes(a)) bad(f, `allergen ${a}`);
  if (f.diet === 'vegan' && f.allergens.some(a => ['milk', 'egg', 'fish', 'shellfish'].includes(a))) bad(f, 'vegan with an animal allergen');
  if (['fish', 'shellfish'].some(a => f.allergens.includes(a)) && !['fish', 'meat'].includes(f.diet)) bad(f, 'fish allergen but not fish diet');
  if (f.conf === 'estimated' && f.src !== 'recipe' && !f.note) bad(f, 'estimated without a note');
  if (!f.units.length) bad(f, 'no units');
  for (const [u, g] of f.units) if (!UNITS.has(u) || !(g > 0 && g <= 1000)) bad(f, `unit ${u} ${g}`);
  if (!f.units.some(u => u[0] === f.def[0]) || !(f.def[1] > 0)) bad(f, 'default unit');
  if (f.cook && f.state === 'cooked' && f.id !== 'egg_boiled') bad(f, 'a cooked thing among the ingredients');
  for (const a of new Set([f.en, f.ta, ...f.alias, ...(f.other ?? [])].map(norm))) {
    if (owner.has(a)) bad(f, `name "${a}" also in ${owner.get(a)}`);
    owner.set(a, f.id);
  }

  // Numbers
  if (f.n.length !== 8 || f.n[0] === null) bad(f, 'needs 8 values and an energy value');
  f.n.forEach((v, i) => { if (v !== null && !(Number.isFinite(v) && v >= 0)) bad(f, `${NAMES[i]} ${v}`); });
  const [kcal, p, c, fat, fib, sug, sat] = f.n;
  if (kcal > 902) bad(f, `energy ${kcal}`);
  if (p + c + fat > 101) bad(f, `macros add to ${p + c + fat} g`);
  if (fib > c + 0.1) bad(f, 'fibre above carbs');
  if (sug > c * 1.06 + 0.6) bad(f, 'sugar above carbs'); // USDA milk itself lists 5.05 g sugar in 4.78 g carbs
  if (sat > fat + 0.1) bad(f, 'saturated above total fat');
  // 4/4/9, then the same with fibre at 2 kcal/g: USDA's own factors for fibre-rich, sour or very light foods sit lower than 4/4/9.
  const e = 4 * p + 4 * c + 9 * fat, lo = e - 2 * (fib ?? 0);
  if (kcal > 25 && (kcal > e * 1.15 || kcal < lo * 0.85)) (f.src === 'recipe' && f.prep !== 'dried' /* USDA counts little energy in leaves */ ? errors : warnings).push(`${f.id}: energy ${kcal}, macros give ${Math.round(lo)}-${Math.round(e)}`);

  if (f.src === 'recipe') {
    if (!f.recipe) { bad(f, 'no recipe'); continue; }
    const missing = f.recipe.items.filter(([i]) => !byId.has(i));
    if (missing.length) { bad(f, `unknown ingredient ${missing}`); continue; }
    if (f.recipe.items.some(x => !(x[1] > 0)) || !(f.recipe.yield > 0)) bad(f, 'recipe amounts');
    const total = f.recipe.items.reduce((s, x) => s + x[1], 0);
    if (f.recipe.yield > total + 0.5) bad(f, `yield ${f.recipe.yield} from ${total} g`);
    const again = compute(f.recipe, i => byId.get(i));
    if (JSON.stringify(again) !== JSON.stringify(f.n)) bad(f, `recipe gives ${again}, file has ${f.n}`);
    for (const [i] of f.recipe.items) {
      const x = byId.get(i);
      for (const a of x.allergens) if (!f.allergens.includes(a)) bad(f, `allergen ${a} from ${i} is missing`);
      if (DIETS.indexOf(x.diet) > DIETS.indexOf(f.diet)) bad(f, `diet ${f.diet} but ${i} is ${x.diet}`);
    }
    if (f.n[0] < 25 || f.n[7] > 2000) warnings.push(`${f.id}: look again: ${f.n[0]} kcal, sodium ${f.n[7]}`);
  } else if (!/^(fdc:\d+|cofid:\d+-\d+)$/.test(f.src) || f.recipe) bad(f, `src ${f.src}`);
}

if (process.argv.includes('--table')) for (const f of db.foods) if (f.recipe) {
  const dry = f.n[1] + f.n[2] + f.n[3] + f.n[7] * 2.54 / 1000;
  const put = f.recipe.items.reduce((s, x) => s + x[1], 0);
  console.log(`${f.id} kcal ${f.n[0]} P${f.n[1]} C${f.n[2]} F${f.n[3]} fib ${f.n[4]} sug ${f.n[5]} sat ${f.n[6]} Na ${f.n[7]} | water~${Math.round(100 - dry)}% | in ${Math.round(put)} (water ${f.recipe.items.find(x => x[0] === 'water')?.[1] ?? 0}) out ${f.recipe.yield} | ${f.def[1]} ${f.def[0]}=${Math.round(f.n[0] * f.def[1] * f.units.find(u => u[0] === f.def[0])[1] / 100)} kcal | ${f.diet} ${f.allergens}${f.conf === 'estimated' ? ' EST' : ''}`);
}
const count = k => Object.entries(db.foods.reduce((o, f) => (o[f[k]] = (o[f[k]] ?? 0) + 1, o), {})).map(x => x.join(' ')).join(', ');
console.log(`${db.foods.length} foods, ${owner.size} names. By category: ${count('cat')}. By confidence: ${count('conf')}.`);
NAMES.forEach((n, i) => { const k = db.foods.filter(f => f.n[i] === null).length; if (k) console.log(`${n} not known for ${k} foods`); });
if (warnings.length) console.log(`Warnings (${warnings.length}):\n  ${warnings.join('\n  ')}`);
if (errors.length) { console.error(`ERRORS (${errors.length}):\n  ${errors.join('\n  ')}`); process.exit(1); }
console.log('OK, no errors.');
