#!/bin/bash
# usage: sheet.sh <out.png> <image>... ; one overview image of several screenshots, each tile labelled with its
# file name. Tiles are 480 pixels wide (TILE=640 to change), at most 3 in a row (COLUMNS_MAX to change).
[ $# -ge 2 ] || { echo "usage: sheet.sh <out.png> <image>..." >&2; exit 1; }
TILE=${TILE:-480} COLUMNS_MAX=${COLUMNS_MAX:-3} exec python3 - "$@" <<'PY'
import math, os, sys
from PIL import Image, ImageDraw
out, paths = sys.argv[1], sys.argv[2:]
width = int(os.environ['TILE'])
columns = min(int(os.environ['COLUMNS_MAX']), math.ceil(math.sqrt(len(paths))))
tiles = []
for path in paths:
    image = Image.open(path).convert('RGB')
    tile = image.resize((width, max(1, round(image.height * width / image.width))), Image.LANCZOS)
    draw = ImageDraw.Draw(tile)
    label = os.path.basename(path)
    draw.rectangle(draw.textbbox((4, 4), label), fill='black')
    draw.text((4, 4), label, fill='white')
    tiles.append(tile)
height = max(tile.height for tile in tiles)
rows = math.ceil(len(tiles) / columns)
sheet = Image.new('RGB', (columns * width + (columns - 1) * 4, rows * height + (rows - 1) * 4), (90, 90, 90))
for i, tile in enumerate(tiles):
    sheet.paste(tile, ((i % columns) * (width + 4), (i // columns) * (height + 4)))
sheet.save(out)
print(out, f'{sheet.width}x{sheet.height}')
PY
