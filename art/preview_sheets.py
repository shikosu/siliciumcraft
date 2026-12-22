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
    "electronic_workbench": ["electronic_workbench__avant", "electronic_workbench__face",
                             "electronic_workbench__inventaire", "electronic_workbench__arriere"],
    "test_bench": ["test_bench__avant", "test_bench__face", "test_bench__inventaire", "test_bench__arriere"],
    "logic_workbench": ["logic_workbench__avant", "logic_workbench__face",
                        "logic_workbench__inventaire", "logic_workbench__arriere"],
}
COLUMNS = 3
GAP = 6


def main():
    source = Path(sys.argv[1])
    PREVIEWS_DIR.mkdir(exist_ok=True)
    for sheet, names in SHEETS.items():
        images = [Image.open(source / f"{name}.png").convert("RGB") for name in names]
        w, h = images[0].size
        columns = 2 if len(images) == 4 else COLUMNS
        rows = -(-len(images) // columns)
        board = Image.new("RGB", (columns * (w + GAP) - GAP, rows * (h + GAP) - GAP), (30, 30, 34))
        for i, image in enumerate(images):
            board.paste(image, ((i % columns) * (w + GAP), (i // columns) * (h + GAP)))
        board.save(PREVIEWS_DIR / f"{sheet}.png", optimize=True)
    for name in ("scene", "scene_dos", "scene_phase2", "scene_phase3"):
        Image.open(source / f"{name}.png").convert("RGB").save(PREVIEWS_DIR / f"{name}.png", optimize=True)


if __name__ == "__main__":
    main()
