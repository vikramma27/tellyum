# How the app learnt to read a photo

Two small models do it: a **finder** that frames every food, and a **recogniser** that names each frame. What they do in the app: [docs/12-photos.md](../docs/12-photos.md). This folder holds everything needed to make them again, except the photos.

## The way (`train/`)

| Step | Script | What it does |
|---|---|---|
| 1 | `fetch_sets.py sets.txt`, `fetch_commons.py`, `tables.py` | Fetches the public photo collections of `sets.txt` and freely licensed photos from Wikimedia Commons with their photographers, and makes them small |
| 2 | `boxes.py` | Brings frames and outlines of different collections into one form |
| 3 | `fingerprints.py` | A fingerprint for each photo, to find the same photo twice |
| 4 | `dishmap.py`, `classes.py` | Which class of which collection is which food of the app; decided by hand |
| 5 | `split.py` | Sets photographers aside for the test. No photo of theirs is learnt from |
| 6 | `check_names.py`, `check_rare_names.py`, `cut_out.py`, `named_by_eye.py` | For photos searched by name: drops those whose name looks wrong, cuts single foods out of photos of whole meals, and keeps the ones confirmed by eye |
| 7 | `held_back.py`, `copies.py` | Holds the same photos back in every round, and looks for copies of test photos |
| 8 | `index.py` | One list without doubles, without photos that carry two contradicting names, and without any test photo |
| 9 | `names.py` | Turns every food's names into the first row of numbers for it |
| 10 | `train_finder.py`, `train_names.py` | The training. A laptop card with 4 GB is enough |
| 11 | `plates.py`, `rules.py`, `company.py` | Scores the whole way, from photo to list of foods, on plates whose foods were written down by eye |
| 12 | `blend.py`, `measure.py` | Mixes two rounds, and measures the recogniser alone, South Indian dishes apart |
| 13 | `export_finder.py`, `fold_finder.py`, `export_names.py`, `shrink_test.py`, `pack.py` | The files for the phone, compared with the originals, and put into the app |
| 14 | `exam.py` | The sealed exam, once |

The scripts expect the photos in `packs/` and work files in `work/`. Look into each before running it; downloads are large.

## Before version 1.1

`dishes.json`, `fetch.py`, `sheets.py`, `sorted.json`, `embed.py`, `names.py`, `learn.py` and `export.py` made the list of version 1.0, which could only name one dish per photo. The photos sorted by eye for it are still used: half to learn from, half as a test. [credits.tsv](credits.tsv) names each one.

## Whose photos

The collections with their makers and licences are in [NOTICES.md](../NOTICES.md). Some allow only non-commercial use, and a few state no licence. Tellyum is free and non-commercial; whoever wants to sell something made from this must train again without those. The photos themselves are neither here nor in the app.
