"""Assemble les rendus de preview_blocks.py en planches dans art/previews/.

Usage : python3 art/preview_sheets.py DOSSIER_TEMPORAIRE
"""
import sys
from pathlib import Path

from PIL import Image

from common import PREVIEWS_DIR

SHEETS = {
    "hand_crank_dynamo": ["hand_crank_dynamo__avant", "hand_crank_dynamo__arriere", "hand_crank_dynamo__inventaire"],
    "converters": ["fe_to_grid_converter__avant", "fe_to_grid_converter__arriere", "fe_to_grid_converter__inventaire",
                   "grid_to_fe_converter__avant", "grid_to_fe_converter__arriere", "grid_to_fe_converter__inventaire"],
    "lamp": ["lamp__avant", "lamp_lit__avant", "lamp__inventaire"],
    "copper_cable": ["copper_cable_droit__avant", "copper_cable_angle__avant", "copper_cable_complet__avant",
                     "copper_cable_isole__avant", "copper_cable_droit__arriere", "copper_cable__inventaire"],
}
COLUMNS = 3
GAP = 6


def main():
    source = Path(sys.argv[1])
    PREVIEWS_DIR.mkdir(exist_ok=True)
    for sheet, names in SHEETS.items():
        images = [Image.open(source / f"{name}.png").convert("RGB") for name in names]
        w, h = images[0].size
        rows = -(-len(images) // COLUMNS)
        board = Image.new("RGB", (COLUMNS * (w + GAP) - GAP, rows * (h + GAP) - GAP), (30, 30, 34))
        for i, image in enumerate(images):
            board.paste(image, ((i % COLUMNS) * (w + GAP), (i // COLUMNS) * (h + GAP)))
        board.save(PREVIEWS_DIR / f"{sheet}.png", optimize=True)
    for name in ("scene", "scene_dos"):
        Image.open(source / f"{name}.png").convert("RGB").save(PREVIEWS_DIR / f"{name}.png", optimize=True)


if __name__ == "__main__":
    main()
