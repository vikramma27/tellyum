"""Takes the rows named in direct*.txt out of the British food table into cofid.txt.
Usage: python -I food/cofid.py "<McCance_Widdowsons_Composition_of_Foods_Integrated_Dataset_2021.xlsx>"
Tr (a trace) counts as nothing, N (there, but not measured) stays unknown. Carbohydrate there leaves out the fibre; ours holds it, so fibre is added where it is known.
Starch there is counted as the sugar it turns into, a tenth heavier than it is; ours is by weight.
"""
import glob, os, re, sys, zipfile, xml.etree.ElementTree as E
N = '{http://schemas.openxmlformats.org/spreadsheetml/2006/main}'; R = '{http://schemas.openxmlformats.org/officeDocument/2006/relationships}id'
here = os.path.dirname(os.path.abspath(__file__)); z = zipfile.ZipFile(sys.argv[1])
words = [''.join(t.text or '' for t in s.iter(N + 't')) for s in E.fromstring(z.read('xl/sharedStrings.xml'))]
to = {r.get('Id'): r.get('Target') for r in E.fromstring(z.read('xl/_rels/workbook.xml.rels'))}

def sheet(part):
    s = next(s for s in E.fromstring(z.read('xl/workbook.xml')).iter(N + 'sheet') if part in s.get('name')); rows = []
    for r in E.fromstring(z.read('xl/' + to[s.get(R)].lstrip('/').removeprefix('xl/'))).iter(N + 'row'):
        d = {}
        for c in r.iter(N + 'c'):
            v = c.find(N + 'v')
            if v is not None: d[re.match('[A-Z]+', c.get('r'))[0]] = words[int(v.text)] if c.get('t') == 's' else v.text
        rows.append(d)
    head = {v: k for k, v in rows[0].items()}
    return head, {r['A']: r for r in rows if 'A' in r}

def num(x):
    x = (x or '').strip()
    if x == 'Tr': return 0.0
    try: return float(x)
    except ValueError: return None

h, main = sheet('Proximates'); hs, salts = sheet('Inorganics'); out = []
need = sorted({m for f in glob.glob(os.path.join(here, 'direct*.txt')) for m in re.findall(r'\|cofid:([\d-]+)\|', open(f, encoding='utf8').read())})
for code in need:
    r = main[code]; g = lambda name: num(r.get(h[name])); fibre = g('AOAC fibre (g)')
    if fibre is None: fibre = g('NSP (g)')
    carb = g('Carbohydrate (g)'); starch = g('Starch (g)') or 0; carb = None if carb is None else carb - starch + starch / 1.1; sat = g('Satd FA /100g fd (g)'); fat = g('Fat (g)')
    v = [g('Energy (kcal) (kcal)'), g('Protein (g)'), None if carb is None else carb + (fibre or 0), fat, fibre, g('Total sugars (g)'), sat, num(salts[code].get(hs['Sodium (mg)']))]
    out.append('|'.join([code, r['B'].strip()] + ['' if x is None else f'{round(x, 3):g}' for x in v]))
open(os.path.join(here, 'cofid.txt'), 'w', encoding='utf8', newline='\n').write('# From McCance and Widdowson\'s Composition of Foods Integrated Dataset 2021, Public Health England, Open Government Licence v3.0. Made by cofid.py.\n# code|name there|kcal|protein|carbohydrate with fibre|fat|fibre|sugar|saturated fat|sodium, per 100 g\n' + '\n'.join(out) + '\n')
print(len(out), 'rows')
