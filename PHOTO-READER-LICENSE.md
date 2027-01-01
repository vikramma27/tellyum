# Terms of the photo reader

The Apache License 2.0 in [LICENSE](LICENSE) covers the code of Tellyum. It does **not** cover the trained photo reader, which is these three files:

- `app/src/main/assets/menu.bin`, in this repository and in the app
- `eyes.onnx` and `finder.onnx`, in the release [photo-reader-1](https://github.com/vikramma27/tellyum/releases/tag/photo-reader-1), which the app downloads

## What you may do

As far as the rights are ours, these files are offered under [Creative Commons Attribution-NonCommercial-ShareAlike 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/legalcode.en):

- use, share and change them for purposes that are not commercial,
- name Tellyum and link to this page,
- pass on what you make of them under the same terms.

**Not for commercial use.** Whoever wants that has to train the reader again on photos that allow it. The code for the training is in [eyes/](eyes/README.md) and is under the Apache License 2.0.

## What we cannot promise

The reader learnt from public photo collections. Some of them allow only non-commercial use, and some state no licence at all. They are listed one by one in [NOTICES.md](NOTICES.md). We can give you only the rights that are ours, and nothing here speaks for the people who took or collected those photos. The photos themselves are not in this repository, the app or the files.

The two models it grew from, SigLIP 2 by Google and D-FINE by Peng and others, are under the Apache License 2.0, and their own files stay so.

The files come as they are, without any warranty.

## Everything else

Food tables, voices, listeners, fonts and libraries by others keep their own licences: see [NOTICES.md](NOTICES.md).
