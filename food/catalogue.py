"""Builds the big list of foods (app/src/main/assets/catalogue.tfc) from USDA FoodData Central, which is public domain.

  python -I food/catalogue.py <folder with the FDC csv zips> <out file>

The zips are the csv downloads of Branded, FNDDS (survey) and SR Legacy from fdc.nal.usda.gov; sr_legacy may be an
unpacked folder. What it does: one row per barcode, clean names, no values that cannot be true, no two rows that say the same.
The order of the rows is the order in which they are offered: plain foods, then packets of Indian brands, then the rest.

File (big endian):  "TFC1", then counts and offsets, then
  rows    blocks of 128 lines, deflated     name \t brand \t class \t grams of a serving \t unit \t grams of that unit \t eight values \t allergens \t FDC number
  words   blocks of 128 words, deflated     word \t number of rows \t bytes of its list
  lists   row numbers of each word: the first as it is, then the steps, 7 bits a byte
  ids     sorted FDC numbers with their row
Catalogue.kt reads it; the two must change together.
"""
import csv, glob, io, os, re, struct, sys, unicodedata, zipfile, zlib
from collections import defaultdict

SRC, OUT = sys.argv[1:3]; EACH = 128; MOST = 180_000
NUT = {'1008': 0, '1003': 1, '1005': 2, '1004': 3, '1079': 4, '2000': 5, '1258': 6, '1093': 7, '1063': 5, '2047': 0, '2048': 0, '208': 0, '203': 1, '205': 2, '204': 3, '291': 4, '269': 5, '606': 6, '307': 7}  # the survey uses the old numbers
ALLERGENS = 'gluten milk egg peanut nuts soy fish shellfish sesame mustard'.split()
csv.field_size_limit(10**8)

class Source:
    """A zip or a folder of csv files."""
    def __init__(s, path):
        s.z = zipfile.ZipFile(path) if path.endswith('.zip') else None; s.path = path
        s.names = {i.split('/')[-1]: i for i in s.z.namelist()} if s.z else {os.path.basename(f): f for f in glob.glob(path + '/*.csv')}
    def open(s, n): return io.TextIOWrapper(s.z.open(s.names[n]) if s.z else open(s.names[n], 'rb'), 'utf8', errors='replace', newline='')
    def rows(s, n): return csv.DictReader(s.open(n))
    def values(s, want):
        out = {}; f = s.open('food_nutrient.csv'); h = next(csv.reader([f.readline()])); a, b, c = h.index('fdc_id'), h.index('nutrient_id'), h.index('amount')
        for l in f:
            p = l.split(',', 4)
            if len(p) < 4: continue
            q = p[b].strip('"'); k = NUT.get(q)
            if k is None: continue
            i = p[a].strip('"')
            if i not in want: continue
            v = out.setdefault(i, [None] * 8)
            if v[k] is None or q not in ('1063', '2047', '2048'): v[k] = float(p[c].strip('"\r\n') or 0)
        return out

# ---- values
def true(v):
    """The rule of Nutrition.plausible, and a little stricter: nobody can check a packet they cannot see."""
    if any(v[i] is None for i in range(4)) or any(x is not None and x < 0 for x in v): return False
    k, p, c, f, fibre, sugar, sat, salt = v
    if k > 902 or p + c + f > 101 or abs(p * 4 + c * 4 + f * 9 - k) > max(20, k * .2): return False
    if sat is not None and sat > f + .6 or sugar is not None and sugar > c + 1 or fibre is not None and fibre > c + 1 or salt is not None and salt > 39000: return False
    return True
def num(x):
    if x is None: return ''
    x = round(x) if x >= 10 else round(x, 1); return str(int(x)) if x == int(x) else f'{x:g}'.removeprefix('0') if x < 1 else f'{x:g}'
def same(v): return tuple(None if x is None else round(x / 25) if i == 0 else None if i > 3 else round(x / 4) for i, x in enumerate(v))

# ---- names
SMALL = set('and or with in of the a an for to on from n by de la le &'.split()); KEEP = {'bbq', 'usa', 'uht', 'blt', 'xl', 'ipa', 'nfs', 'ii', 'iii', 'iv', 'tv'}
SHOUT = re.compile(r"[™®©*]|\(tm\)|\(r\)", re.I)
def fold(s): return ''.join(c for c in unicodedata.normalize('NFKD', s) if not unicodedata.combining(c)).replace('’', "'").replace('œ', 'oe').replace('–', '-').replace('ø', 'o')
def words(s): return re.findall(r"[a-z0-9%.]+", fold(s).lower().replace("'", '').replace('.', ' '))
def root(w):
    """Keep in step with Catalogue.root."""
    if len(w) > 4 and w.endswith('ies'): return w[:-3] + 'y'
    if len(w) > 4 and w.endswith(('ches', 'shes', 'sses', 'xes', 'oes')): return w[:-2]
    if len(w) > 3 and w.endswith('s') and not w.endswith(('ss', 'us', 'is')): return w[:-1]
    return w
BRAND_END = re.compile(r"[,.]?\s*\b(inc|llc|l l c|ltd|co|corp|corporation|company|limited|pvt|gmbh|lp|l\.p|llp|usa|u\.s\.a|s\.a|plc|international|enterprises|industries|foods group|holdings)\b\.?", re.I)
def title(s): return ' '.join(w if any(c.isdigit() for c in w) or w.lower() in KEEP and w.isupper() else w[:1].upper() + w[1:].lower() if w.isupper() or w.islower() else w for w in s.split())
def brandname(name, owner):
    b = fold(name or '').strip() or BRAND_END.sub('', fold(owner or '')).strip(' ,.')
    b = SHOUT.sub('', b).split(',')[0].strip(); return '' if len(b) > 32 or not re.search('[A-Za-z]', b) or words(b) in (['unbranded'], ['none'], ['n', 'a'], ['n/a'], ['no', 'brand'], ['not', 'a', 'branded', 'item']) else title(b)
DROP = re.compile(r"\b(\d+([./]\d+)?\s*(oz|ounce|ounces|lb|lbs|pound|g|gr|grams|ml|fl oz|count|ct|pack|pk|ea|pc|pcs)\b\.?|upc\b.*|item\s*#.*|net wt.*|\d{5,})", re.I)
def clean(d, brand, owner):
    s = SHOUT.sub('', fold(d)); s = DROP.sub('', s); bw = [root(w) for w in words(brand)]; ow = [root(w) for w in words(BRAND_END.sub('', owner or ''))]; parts = []; seen = set()
    for p in re.split(r'\s*[,;:|]\s*', s):
        w = [root(x) for x in words(p)]
        if not w: continue
        if parts == [] and bw and w[:len(bw)] == bw: # the brand stands in front of its own column
            p = ' '.join(p.split()[len(brand.split()):]) if len(p.split()) > len(brand.split()) else ''; w = w[len(bw):]
        if not w or w == bw or w == ow or all(x in seen for x in w): continue
        # "BANANA CHIPS, BANANA": the second only repeats; "VANILLA, VANILLA ICE CREAM": the first does.
        if parts and all(x in w for x in seen): parts = []
        parts.append(p.strip(" -.'\"")); seen |= set(w)
    s = ', '.join(p for p in parts if p); s = re.sub(r'\s+', ' ', s).strip(' ,-.')
    s = re.sub(r"\b(flavou?red|artificially|naturally)\b\s*(and|&)\s*(?=artificially|naturally)", '', s, flags=re.I)
    if s.isupper() or sum(c.isupper() for c in s) > len(s) * .5: s = s.lower()
    s = ' '.join(w.lower() if len(w) > 1 and w[1:].islower() else w for w in s.split()); return s[:1].upper() + s[1:]

# ---- units
UNIT = [(r'\bcups?\b|\bcup\b', 'cup'), (r'\btbsps?\b|tablespoons?', 'tbsp'), (r'\btsps?\b|teaspoons?', 'tsp'), (r'\bbottles?\b', 'bottle'), (r'\bcans?\b', 'can'), (r'\bpackets?\b|\bpouch|\bpackages?\b|\bpkgs?\b|\bbags?\b|\bpacks?\b|\bcontainers?\b|\bsachets?\b|\btray\b|\bbox\b', 'packet'), (r'\bslices?\b', 'slice'), (r'\bonz\b|\boz\b|ounces?|grams?|\bg\b|\bgrm\b|\bml\b|\bfl\b|\bservings?\b|\babout\b|\blbs?\b|\binch', None), (r'[a-z]{3,}', 'piece')]
def amount(h):
    m = re.match(r'\s*(\d+)\s+(\d+)\s*/\s*(\d+)', h)
    if m: return int(m[1]) + int(m[2]) / max(1, int(m[3]))
    m = re.match(r'\s*(\d+)\s*/\s*(\d+)', h)
    if m: return int(m[1]) / max(1, int(m[2]))
    m = re.match(r'\s*(\d*\.?\d+)', h); return float(m[1]) if m else None
def household(h, grams):
    h = re.sub(r'\(.*', '', h.lower()); a = amount(h)
    if not a: return '', ''
    for r, u in UNIT:
        if re.search(r, h):
            if u is None: return '', ''
            g = grams / a; low, high = dict(cup=(10, 330), tbsp=(2, 35), tsp=(.5, 12), slice=(4, 250)).get(u, (.3, 900)); return (u, num(g)) if low <= g <= high else ('', '')
    return '', ''

# ---- what kind of food, for its picture: the letter is known to Catalogue.kt
KIND = [(r'\b(soda|water|drink|juice|nectar|beverage|cola|lemonade|punch|smoothie)', 'd'), (r'\btea\b', 't'), (r'coffee|espresso|latte|cappuccino', 'k'), (r'beer|wine|liquor|cocktail|alcohol', 'd'), (r'ice cream|frozen yogurt|gelato|sorbet|candy|chocolate|gum\b|dessert|pudding|syrup|sugar|frosting|topping|cake|pie\b|pastr|muffin|sweet roll|doughnut|brownie', 's'), (r'cookie|biscuit|cracker', 'b'), (r'\bpizza', 'z'), (r'yogurt|curd', 'y'), (r'cheese', 'c'), (r'\bmilk|cream\b|dairy', 'm'), (r'\begg', 'e'), (r'fish|seafood|shrimp|tuna|salmon|shellfish|crab', 'f'), (r'chicken|poultry|turkey|beef|pork|lamb|meat|sausage|bacon|hotdog|ham\b|pepperoni|salami|frankfurter', 'h'), (r'soup|stew|chili|broth', 'o'), (r'pasta|noodle|macaroni', 'n'), (r'sandwich|burger|wrap|burrito|taco', 'w'), (r'bread|bun|roll|bagel|tortilla|naan', 'r'), (r'rice|grain|cereal|oat|flour|corn meal|quinoa', 'g'), (r'nut|seed', 'u'), (r'chip|pretzel|snack|popcorn|\bbar', 'p'), (r'oil|butter|margarine|shortening', 'l'), (r'bean|lentil|legume|\bpea', 'j'), (r'fruit|berr|apple|banana', 'q'), (r'vegetable|tomato|potato|salad', 'v'), (r'sauce|dressing|dip|salsa|ketchup|spice|seasoning|pickle|relish|jam|jelly|spread|gravy|vinegar|condiment|herb', 'x')]
KIND = [(re.compile(r), k) for r, k in KIND]
def kind(cat, name):
    for t in (cat.lower(), name.lower()):
        for r, k in KIND:
            if r.search(t): return k
    return 'a'
HAS = [r'wheat|barley|\brye\b|malt|semolina|durum|spelt|triticale|gluten(?!.free)', r'\bmilk|cheese|butter(?!nut| bean)|cream(?! of tartar)|whey|casein|lactose|yogurt|curd|ghee|paneer', r'\begg', r'peanut|groundnut', r'almond|cashew|walnut|pecan|pistachio|hazelnut|macadamia|brazil nut|pine nut|tree nut|filbert', r'\bsoy', r'\bfish|anchov|salmon|tuna|\bcod\b|tilapia|pollock|sardine', r'shrimp|crab|lobster|prawn|shellfish|clam|oyster|mussel|squid|scallop', r'sesame|tahini', r'mustard']
HAS = [re.compile(r, re.I) for r in HAS]
def has(t): return ''.join('%x' % i for i, r in enumerate(HAS) if r.search(re.sub(r'(coconut|soy|almond|oat|rice|cocoa|peanut|nut|shea|cashew) ?(milk|butter|cream)|cocoa butter', lambda m: m[1] or '', t, flags=re.I)))
INDIAN = re.compile(r"\b(haldiram|mtr|gits|ashoka|swad|deep|parle|britannia|nanak|patak|priya|aachi|sakthi|shan|everest|mdh|laxmi|bikano|bikaji|bikanervala|tasty bite|kohinoor|daawat|amul|gopi|vadilal|chitale|lijjat|bambino|savorit|a2b|grand sweets|krishna sweets|telugu foods|24 mantra|idhayam|anil|udupi|udhayam|narasus|bru|mother'?s recipe|nilon|kissan|sundrop|act ii|hot heads|garvi gujarat|surati|raja foods|kawan|rani|jabsons|balaji|kurkure|lay'?s india|gulab|vandevi|brahmins|double horse|eastern|nirapara|periyar|ruchi|kitchen treasures|maiyas|id fresh|iyer|mirch masala|taj mahal|sukhi|maya kaimal|frontier soups?)\b", re.I)
INDISH = re.compile(r"\b(idli|idly|dosa|dosai|sambar|sambhar|rasam|murukku|chakli|chakri|sev|bhujia|namkeen|mixture|samosa|pakora|pakoda|bhaji|vada|paneer|biryani|biriyani|masala|tikka|korma|curry|dal|daal|dhal|naan|paratha|parantha|roti|chapati|chapathi|papad|papadum|ladoo|laddu|barfi|burfi|halwa|gulab|jamun|rasgulla|rasmalai|kheer|jalebi|mysore|peda|soan|papdi|chana|chole|rajma|aloo|palak|methi|bhel|poha|upma|khichdi|basmati|ghee|lassi|chutney|achar|raita|kulfi|chai|gajak|chikki|khakhra|thepla|dhokla|khaman|kachori|mathri|puri|poori|ponni|sona masoori|urad|toor|moong|jaggery|kaju|badam|pista|rava|sooji|idiyappam|appam|puttu|pongal|vermicelli)\b", re.I)

rows = {}   # key -> row; row = [tier, count of words, -popular, name, brand, kind, serving, unit, unit grams, values, allergens, fdc id]
stats = defaultdict(int)
def put(tier, name, brand, k, serve, unit, ug, v, al, fdc):
    w = [root(x) for x in words(name)]
    if not w or len(name) < 3 or len(name) > 90 or len(w) > 14: stats['name of no use'] += 1; return
    key = (' '.join(sorted(set(w))), brand.lower())
    old = rows.get(key)
    if old: stats['same name and brand'] += 1; old[2] -= 1; return
    rows[key] = [tier, len(w), 0, name, brand, k, serve, unit, ug, v, al, fdc]

# ---- plain foods: FNDDS (dishes as eaten) and SR Legacy (single foods)
BABY = re.compile(r'infant formula|toddler|baby ?food|human milk|\balaska native\b|\(navajo\)|\(apache\)|\(hopi\)|\(northern plains|\(southwest\)|\(shoshone', re.I)
def plain(s):
    s = re.sub(r'^(Beverages|Snacks|Candies|Spices|Cereals ready-to-eat|Fast foods?|Restaurant), (?=.)', '', fold(s)); s = re.sub(r"\s*\((includes|formerly)[^)]*\)", '', s, flags=re.I); s = re.sub(r",?\s*(NFS|NS as to [^,]*|not further specified|all commercial varieties|commercially prepared|year round average|unprepared|USDA[^,]*|UPC[^,]*)", '', s); s = re.sub(r'\s+', ' ', s).strip(' ,')
    s = ', '.join(p.lower() if p.isupper() and len(p) > 4 else p for p in s.split(', ')); return s[:1].upper() + s[1:]
PORTION = [('cup', 'cup'), ('tablespoon', 'tbsp'), ('teaspoon', 'tsp'), ('slice', 'slice'), ('bottle', 'bottle'), ('can', 'can'), ('piece', 'piece'), ('small', 'small'), ('medium', 'medium'), ('large', 'large')]
def generic(path, types, tier):
    s = Source(path); food = {r['fdc_id']: r for r in s.rows('food.csv') if r['data_type'] in types}; val = s.values(food); por = {}
    cats = {}
    if 'wweia_food_category.csv' in s.names: cats = {r[k0]: r[k1] for r in s.rows('wweia_food_category.csv') for k0, k1 in [list(r)[:2]]}
    elif 'food_category.csv' in s.names: cats = {r['id']: r['description'] for r in s.rows('food_category.csv')}
    unit = {r['id']: r['name'] for r in s.rows('measure_unit.csv')} if 'measure_unit.csv' in s.names else {}
    for r in s.rows('food_portion.csv'):
        if r['fdc_id'] not in food: continue
        t = ' '.join([unit.get(r['measure_unit_id'], '') if r['measure_unit_id'] != '9999' else '', r['portion_description'], r['modifier'] if not r['modifier'].isdigit() else '']).strip().lower()
        g = float(r['gram_weight'] or 0); a = float(r['amount'] or 0) or amount(t) or 1
        if g <= 0: continue
        for w, u in PORTION:
            if re.search(r'\b' + w + r's?\b', t) and not re.search(r'fl oz|guideline', t): por.setdefault(r['fdc_id'], (u, g / a)); break
    for i, r in food.items():
        v = val.get(i); d = r['description']
        if not v: stats['no values'] += 1; continue
        if BABY.search(d): stats['baby or tribal food'] += 1; continue
        if v[0] is None and None not in v[1:4]: v[0] = v[1] * 4 + v[2] * 4 + v[3] * 9
        if any(x is None for x in v[:4]) or any(x is not None and x < 0 for x in v) or v[0] > 902: stats['values cannot be true'] += 1; continue
        c = cats.get(r['food_category_id'], ''); u, g = por.get(i, ('', 0)); u, g = (u, g) if .3 <= g <= 900 else ('', 0)
        # SR: "Restaurant, ..." and names in capitals carry their brand inside.
        put(tier, plain(d), '', kind(c, d), num(g) if g else '100', u, num(g) if g else '', v, has(d), int(i))
        stats['plain'] += 1
def find(*n):
    for x in n:
        l = sorted(glob.glob(os.path.join(SRC, x)))
        if l: return l[-1]
    sys.exit('not found: ' + ' '.join(n))
generic(find('survey_food_csv*.zip'), {'survey_fndds_food'}, 0); generic(find('sr_legacy*', '*sr_legacy*.zip'), {'sr_legacy_food'}, 1)

# ---- packets
s = Source(find('branded_food_csv*.zip')); best = {}
for r in s.rows('branded_food.csv'):
    i = r['fdc_id']; g = (r['gtin_upc'] or '').lstrip('0') or 'x' + i; k = (r['available_date'] or r['modified_date'] or '', int(i))
    if g not in best or best[g][0] < k: best[g] = (k, i, (r['brand_owner'], r['brand_name'], r['serving_size'], r['serving_size_unit'], r['household_serving_fulltext'] or '', r['branded_food_category'] or '', (r['ingredients'] or '')))
kept = {v[1]: v[2] for v in best.values()}; stats['barcodes'] = len(kept); del best
desc = {r['fdc_id']: r['description'] for r in s.rows('food.csv') if r['fdc_id'] in kept}; val = s.values(kept)
SKIP = re.compile(r'baby|infant|pet |vitamin|supplement|toddler|dog |cat food', re.I); count = defaultdict(int); found = []
for i, (owner, bn, size, unit, house, cat, ing) in kept.items():
    v = val.get(i)
    if not v or not true(v): stats['values cannot be true'] += 1; continue
    if SKIP.search(cat): stats['baby food or supplement'] += 1; continue
    b = brandname(bn, owner); n = clean(desc.get(i, ''), b, owner)
    if v[0] == 0 and not re.search(r'water|soda|tea|coffee|salt|gum|drink|beverage|sweet|seltzer|cola|vinegar|spice|season|herb', cat + ' ' + n, re.I): stats['nothing in it'] += 1; continue
    try: g = float(size)
    except ValueError: g = 0
    if unit.lower() not in ('g', 'grm', 'ml', 'mlt', 'mg') or not .5 <= g <= 900: g = 0
    u, ug = household(house, g) if g else ('', '')
    count[' '.join(sorted({root(x) for x in words(n)}))] += 1
    tier = 2 if INDIAN.search(b + ' ' + (owner or '')) else 3 if INDISH.search(n) else 4
    found.append((tier, n, b, kind(cat, n), num(g) if g else '100', u, ug, v, has(ing), int(i)))
# At most three makers of the same thing with the same values: "Cola" of forty shops helps nobody.
makers = defaultdict(int); alike = set(); found.sort(key=lambda r: (r[0], -r[9]))
for r in found:
    k = ' '.join(sorted({root(x) for x in words(r[1])})); a = (k, same(r[7]))
    if r[0] == 4 and (makers[k] >= 3 or a in alike): stats['same thing of another maker'] += 1; continue
    makers[k] += 1; alike.add(a); put(*r)
for k, r in rows.items(): r[2] = -count.get(k[0], 0)
L = sorted(rows.values(), key=lambda r: (r[0], r[1] if r[0] < 4 else 0, r[2] if r[0] < 4 else (r[1] - min(3, -r[2]), r[2]), len(r[3]), r[3]))[:MOST]
L.sort(key=lambda r: (min(r[0], 1) if r[0] < 2 else r[0], r[1], r[2], len(r[3]), r[3], r[4]))
tiers = [sum(1 for r in L if r[0] < t) for t in (2, 4, 5)]

# ---- writing
def pack(b): c = zlib.compressobj(9, zlib.DEFLATED, -15); return c.compress(b) + c.flush()
def blocks(lines):
    data = bytearray(); at = []
    for i in range(0, len(lines), EACH): at.append(len(data)); data += pack('\n'.join(lines[i:i + EACH]).encode())
    at.append(len(data)); return data, at
def seven(x):
    o = bytearray()
    while x > 127: o.append(x & 127 | 128); x >>= 7
    o.append(x); return o
index = defaultdict(list); lines = []
for n, r in enumerate(L):
    lines.append('\t'.join([r[3], r[4], r[5], r[6], r[7], r[8], ','.join(num(x) for x in r[9]), r[10], str(r[11])]))
    for w in {root(x) for x in words(r[3] + ' ' + r[4])}: index[w].append(n)
R, ra = blocks(lines); W = sorted(index); lists = bytearray(); wl = []; starts = []
for j, w in enumerate(W):
    if j % EACH == 0: starts.append(len(lists))
    b = bytearray(); last = 0
    for x in index[w]: b += seven(x - last); last = x
    lists += b; wl.append(f'{w}\t{len(index[w])}\t{len(b)}')
B, ba = blocks(wl); first = '\n'.join(W[::EACH]).encode(); ids = sorted((r[11], n) for n, r in enumerate(L)); I = bytearray(); ia = []
for j, (f, n) in enumerate(ids):
    if j % EACH == 0: ia += [f, len(I)]; last = f
    I += seven(f - last) + struct.pack('>I', n)[1:]; last = f
ints = lambda l: struct.pack('>%dI' % len(l), *l)
head = [len(L), *tiers, len(W), len(ra), len(ba), len(starts), len(ia), len(first), len(R), len(B), len(lists), len(I)]
with open(OUT, 'wb') as o: o.write(b'TFC1' + ints(head) + ints(ra) + ints(ba) + ints(starts) + ints(ia) + first + R + B + lists + I)
print(dict(stats)); print('foods', len(L), 'plain', tiers[0], 'Indian', tiers[1] - tiers[0], 'words', len(W)); print('bytes', os.path.getsize(OUT), dict(rows=len(R), words=len(B), lists=len(lists), ids=len(I)))
if len(sys.argv) > 3: open(sys.argv[3], 'w', encoding='utf8', newline='\n').write('\n'.join(lines))
