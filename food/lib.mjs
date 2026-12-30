// Shared by build.mjs and check.mjs: allowed values and the recipe arithmetic.
export const NUTRIENTS = [1008, 1003, 1005, 1004, 1079, 2000, 1258, 1093];
export const NAMES = ['kcal', 'protein', 'carbs', 'fat', 'fibre', 'sugar', 'satfat', 'sodium'];
const set = s => new Set(s.trim().split(/[\s,]+/));
export const CATS = set('tiffin rice curry veg bread snack sweet fruit vegetable dairy egg meat fish drink legume grain nut oil condiment western');
export const STATES = set('raw cooked ready');
export const DIETS = ['vegan', 'veg', 'egg', 'fish', 'meat']; // mildest first
export const ALLERGENS = 'gluten milk egg peanut nuts soy fish shellfish sesame mustard'.split(' ');
export const UNITS = set('piece cup bowl katori plate ladle tbsp tsp glass tumbler slice handful small medium large pinch leaf sprig bunch packet bottle can');
export const CONFS = set('measured calculated estimated');
export const LOOKS = set(`idli dosa uttapam vada pongal rice biryani colourrice curdrice sambar rasam curry_red curry_brown
 curry_green dal curd chutney_white chutney_green chutney_red poriyal sundal chapati parotta poori idiyappam puttu appam
 paniyaram upma kali porridge egg_boiled egg_fried bread meat_piece fish_fry salad fruit_banana fruit_apple fruit_mango
 fruit_orange fruit_round fruit_berries fruit_melon vegetable nuts sweet_ball sweet_square jamun halwa payasam snack_fried
 murukku biscuit coffee tea milk buttermilk juice water soda pizza burger noodles sandwich cheese powder oil plate`);

// Same rule as Foods.norm in the app, so names that differ only in punctuation also count as the same.
export const norm = s => s.normalize('NFC').toLowerCase().replace(/[^\p{L}\p{M}\p{N}. ]+/gu, ' ').replace(/\s+/g, ' ').replace(/([கசதப])் \1/g, ' $1').trim().replace(/^\.+|\.+$/g, '');

const dec = (x, d) => Number(x.toFixed(d));
export function round(v, i) {
  if (v === null) return null;
  if (i === 0) return dec(v, v >= 10 ? 0 : 1);
  if (i === 7) return dec(v, v >= 10 ? 0 : 1);
  return dec(v, v >= 10 ? 1 : 2);
}

// Per-100 g values from raw ingredients. foodOf(id) must give a food with its published n.
// A missing nutrient makes the total null unless the ingredients lacking it are each under 2% of raw weight (water not counted).
export function compute(recipe, foodOf) {
  const raw = recipe.items.reduce((s, [id, g]) => s + (id === 'water' ? 0 : g), 0);
  return NUTRIENTS.map((_, i) => {
    let sum = 0;
    for (const [id, g] of recipe.items) {
      const v = foodOf(id).n[i];
      if (v === null) { if (g / raw >= 0.02) return null; } else sum += v * g / 100;
    }
    return round(sum / recipe.yield * 100, i);
  });
}
