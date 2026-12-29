# How the app learnt to recognise dishes

The app looks at a photo with SigLIP 2 (base, 224 pixels, Apache-2.0, by Google), which turns a picture into 768 numbers. `app/src/main/assets/menu.bin` then says which dish those numbers mean. This folder makes that file.

1. `fetch.py dishes.json pics 32` fetches freely licensed photos from Wikimedia Commons, slowly, and notes photographer and licence.
2. `sheets.py page.png "Idlis" "Dosas"` lays them out. Each was sorted by eye, without looking at what the model said: does it show the dish, and which one? `sorted.json` holds the answers.
3. `embed.py <picture model> 224 numbers.npz only` turns the photos into numbers, `names.py` does the same for the names of all dishes.
4. `learn.py numbers.npz` learns, and measures: photos of one photographer are never in both learning and test.
5. `export.py numbers.npz menu.bin` learns from everything and writes the file.

The photos themselves are not in this repository or in the app. [credits.tsv](credits.tsv) names each one that was used. The numbers reached are in [docs/06-ai.md](../docs/06-ai.md).
