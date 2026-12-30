# Tellyum food data

Two lists. `foods.json` holds the dishes and foods chosen and named by hand, in English and Tamil; it always comes first. `catalogue.tfc` holds the rest of the world: plain foods and packets from USDA FoodData Central, searched on the disk.

`foods.json` is built from hand-written tables, the USDA dataset and a few rows of the British one. Nothing in it is typed in as a nutrition value.

## Source and licence

- USDA FoodData Central, SR Legacy, April 2018 CSV. Public domain (CC0 1.0). Suggested citation: U.S. Department of Agriculture, Agricultural Research Service. FoodData Central. fdc.nal.usda.gov.
- Download: https://fdc.nal.usda.gov/fdc-datasets/FoodData_Central_sr_legacy_food_csv_2018-04.zip
- McCance and Widdowson's Composition of Foods Integrated Dataset 2021 (CoFID), Public Health England, for things USDA lacks: parwal, kantola, tinda, hilsa, rohu, catla, pomfret, red rice and others. "Contains public sector information licensed under the Open Government Licence v3.0." Download: gov.uk, "Composition of foods integrated dataset (CoFID)". Only the rows in use are kept, in `cofid.txt`.
- Foundation Foods was looked at and not used: it has no ragi, paneer, jaggery or urad either, and many of its rows lack energy, sugar or saturated fat.
- ICMR-NIN / IFCT tables and calorie websites were not used. They are copyrighted.
- Recipes, household weights and Tamil names were written for this project. The household weights (one idli = 39 g and so on) are typical sizes, not USDA data.

## Files

- `direct.txt`: one line per food taken from one FDC id, or from one CoFID row (`cofid:13-277`).
- `recipes.txt`: one line per dish, with raw ingredients in grams, cooked yield and cooking loss.
- `direct-*.txt`, `recipes-*.txt`: more of the same, by theme (spices, pot, meals, snacks, sweets, world, kitchen). `aliases*.txt`: more spellings, `id|name;name`.
- `cook.txt`: which foods are ingredients, decided one by one. The search while writing a recipe shows only these. The build stops when a raw food is in neither of its two lists.
- `names*.txt`: names in Hindi, Telugu, Malayalam, Kannada, Marathi, Bengali, British and American English, `id|name;name`. They match only when written exactly so; a misspelt word is never taken for one of them.
- `maybe.txt`: `word;word|id id`. What a word means in a kitchen: "corn flour" is the starch or ground maize, "karamani" the dry bean or the long pod. Likeliest first; all of them are offered.
- `cofid.py`: takes the rows in use from the CoFID spreadsheet into `cofid.txt`. Needed only when a new row is used.
- `core/src/test/resources/kitchen.txt`: 610 things that Indian kitchens cook with, each by its English, romanised and Tamil name, and some in four more languages. A core test looks up every name.
- `catalogue.py`: builds `app/src/main/assets/catalogue.tfc`.
- `build.mjs`: reads both tables and the CSVs, writes `core/src/main/resources/foods.json`. Same input, same output.
- `check.mjs`: checks the finished file by itself. `--table` prints every dish for reading.
- `lib.mjs`: allowed values, rounding and the recipe sum.

## Rebuild

    node food/build.mjs "<folder with food.csv and food_nutrient.csv>"
    node food/check.mjs

Add `--show` to the build to print each food with its USDA description. The build stops, and writes nothing, on a name used by two foods, an unknown ingredient, a missing Tamil name or missing units.

The big list, from the csv downloads of Branded Foods, FNDDS (survey) and SR Legacy in one folder (about five minutes):

    python -I food/catalogue.py "<folder with the zips>" app/src/main/assets/catalogue.tfc

It keeps one row per barcode; leaves out rows whose energy does not fit their protein, carbohydrate and fat, baby food and supplements; removes the brand and the pack size from names; and keeps at most three makers of the same thing. Order: plain foods, packets of Indian brands and Indian dishes, other packets. A single word never finds a packet by itself.

Foundation Foods (October 2026) was downloaded too, but the csv file came without its table of foods.

## Method

- `n` is per 100 g as eaten: kcal, protein g, carbohydrate g, fat g, fibre g, sugar g, saturated fat g, sodium mg. Carbohydrate is USDA's "by difference" figure and includes fibre. CoFID leaves fibre out and counts starch as sugar, so `cofid.py` turns that back; "Tr" becomes 0, and "N" stays unknown.
- Dish value = sum of (ingredient per 100 g x grams) / cooked yield. The sum uses the rounded values in the file, so the app gets the same answer when a recipe is edited.
- Water added = yield / (1 - loss) minus the other ingredients, rounded up to 5 g. It is listed as the ingredient `water`.
- A dish can use another dish (masala dosa uses dosa and potato masala).
- A nutrient USDA does not give is `null`. It makes the dish total `null` unless each ingredient lacking it is under 2% of the raw weight, water not counted. That small amount is then counted as nothing.
- Diet and allergens of a dish come from its ingredients.
- `conf`: `measured` = one USDA or CoFID entry; `calculated` = recipe; `estimated` = a stand-in food, a dish with 2% or more of a stand-in, or a dish that varies a lot between cooks.

## Assumptions

- Oil in fried food is the oil absorbed. Sugar in syrup sweets is the syrup soaked up.
- No loss of nutrients in cooking is modelled, and no fat dripping off meat.
- Meat and fish dishes are weighed without bones or shell. Mutton is lean goat.
- Salt is about 1% of a dish as eaten. Home cooking varies, so treat sodium as rough.
- Restaurant versions usually have more oil, ghee and salt.
- USDA has only whole toor, urad, moong and chickpeas. Split, skinned dal has less fibre than shown.
- USDA has one common ripe mango, banana and guava each, not Indian varieties.

## Allergens

- Asafoetida (perungayam) is often sold mixed with wheat flour, so every dish marked `hing` is flagged for gluten. USDA has no asafoetida; its weight (well under 1 g) is not counted.
- Packaged and bakery foods list what is commonly present, which may be more than one brand contains. Oats and cornflakes are flagged for gluten.
- Oils are flagged for their source (sesame, peanut, mustard, soya).
- Coconut is not counted as a nut.
- The list covers the recipe as written. Other cooks add other things. The app should say: check the label, or ask the cook.

## Stand-ins

| Food | USDA entry used |
|---|---|
| Ragi flour | Millet flour |
| Ragi grain, kambu, thinai, samai, varagu, kuthiraivali, korale | Millet |
| Matta, kullakar, poongar, kattuyanam, karunguruvai, mappillai samba | Red rice from the Camargue |
| Karuppu kavuni, bamboo rice | Brown rice |
| Jaggery, nattu sakkarai, karuppatti | Brown sugar |
| Paneer | Queso blanco (salted; the paneer dishes add less salt to allow for it) |
| Vermicelli, plain wheat noodles | Dry pasta |
| Aval | Dry parboiled rice |
| Pottukadalai | Chickpea flour |
| Cluster beans | Green beans |
| Snake gourd | Bottle gourd |
| Elephant yam, karunai, rasavalli, raw panang kizhangu | True yam |
| Dosakai | Cucumber |
| Raw jackfruit | Ripe jackfruit |
| Agathi leaves | Drumstick leaves |
| Manathakkali, vallarai, mudakathan, thoothuvalai, pirandai and other healing greens | Amaranth leaves |
| Narthangai | Lime |
| Singhara flour | Dried chestnut |
| Nellikai (amla) | European gooseberry |
| Ayala | Pacific and jack mackerel |
| Karimeen | Tilapia |
| Kaala meen | Mullet |
| Vaalai | Seatrout |
| Thirukkai | Skate |
| Sheela | Spanish mackerel |
| Murrel | Pike |
| Karuvadu | Salted mackerel, dried cod or dried Bombay duck |
| Goat trotters | Pig's feet |
| Goat blood | Lamb spleen |

This table shows the usual ones. Every stand-in has its own note in the list, and the app shows it.

Ridge gourd (smooth luffa), vanjaram (Spanish mackerel) and mathi (European sardine) use close relatives and are marked `measured`.

## Known gaps

- Curry leaves are left out of the recipes. The weight is about 1 g a serving.
- Sugar is `null` for many dishes, because USDA gives no sugar figure for urad, toor, rava, goat and some vegetables. This includes kesari and rava laddu, which are high in sugar.
- Only eight nutrients are kept. Iron, calcium and vitamins are not in the file.
