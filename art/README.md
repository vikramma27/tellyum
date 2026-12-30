# Tellyum food artwork

Every picture is original and procedural: shapes are signed distance fields, materials are noise functions, light is a small
WebGL2 path tracer. No photos, downloaded models, textures or AI image generators are used.

## Files
- `core.js`: camera (55 degrees), lights, path tracer, shared ingredients
- `dishes.js`: one entry per food id; `scenes.js`: banana leaf, table, app icon
- `walk.js`: the painted clay walkers of the steps page (five body shapes, eight moments of a step each) and what stands along their road; goes to `assets/walk`
- `render.mjs`: draws in headless Chrome or Edge, one picture at a time; `export.py`: PNG to WebP within the size budget
- `compose.py`: builds `preview.png` and `sheet.png`; `ids.txt`: list of ids; `build/`: raw PNG output, not versioned

## Render again
Needs Node 22+, Python 3 with Pillow, and Chrome or Edge. No npm packages. Run inside `art/`:

    node render.mjs sambar --spp 64        # quick draft into build/
    node render.mjs sambar --final         # full quality, writes ../app/src/main/assets/dishes/sambar.webp
    node render.mjs all --final            # everything
    python compose.py preview sheet --final

A big shader may take the graphics driver too long on its first compile (`context lost`): start it again, the second time it is cached.

The default graphics backend is Vulkan. `ANGLE=gl` or `ANGLE=d3d11` work as fallbacks but compile very slowly.
`BROWSER_EXE` can point at another Chromium browser.

## Conventions
A 384 px frame covers 18.6 cm; the 1440 px leaf uses the same pixels per centimetre, so a dish at natural scale is
384/1440 of the leaf width. Dish shadows are baked in as black with alpha. Transparent glasses are partly see-through.
