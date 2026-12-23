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
    **{block: [f"{block}__avant", f"{block}_lit__avant", f"{block}__face",
               f"{block}_lit__arriere", f"{block}__arriere", f"{block}__inventaire"]
       for block in ("pcb", "laminating_press", "etching_station", "cnc_drill", "soldering_station")},
    "bus_cables": [f"{cable}{view}" for view in ("_droit__avant", "_complet__avant", "__inventaire")
                   for cable in ("signal_cable", "bus_cable_8", "bus_cable_16", "bus_cable_32")],
    **{block: [f"{block}__avant", f"{block}_lit__avant", f"{block}__inventaire",
               f"{block}__face", f"{block}_lit__face"]
       for block in ("diffusion_furnace", "arc_furnace", "crystal_puller", "wafer_saw", "contact_aligner",
                     "wafer_stepper", "excimer_scanner", "process_station", "chip_tester",
                     "combustion_generator")},
    "clean_room_filter": ["clean_room_filter__dessous", "clean_room_filter_lit__dessous",
                          "clean_room_filter__inventaire", "clean_room_filter__avant", "clean_room_filter_lit__avant"],
    "clean_suit": ["clean_suit__avant", "clean_suit__arriere"],
    **{block: [f"{block}__avant", f"{block}_lit__avant", f"{block}__inventaire",
               f"{block}__arriere", f"{block}_lit__arriere", f"{block}_lit__face"]
       for block in ("chassis", "terminal", "rom_burner", "certification_bench")},
    **{block: [f"{block}__avant", f"{block}_lit__avant", f"{block}__inventaire",
               f"{block}__arriere", f"{block}_lit__arriere", f"{block}_lit__face"]
       for block in ("coil_winder", "vacuum_pump")},
    "contactor": [f"contactor{state}__{view}" for view in ("avant", "profil", "arriere")
                  for state in ("", "_closed")],
}
COLUMNS = 3
GAP = 6


def main():
    source = Path(sys.argv[1])
    PREVIEWS_DIR.mkdir(exist_ok=True)
    for sheet, names in SHEETS.items():
        if not all((source / f"{name}.png").is_file() for name in names):
            continue                                  # rendu partiel
        images = [Image.open(source / f"{name}.png").convert("RGB") for name in names]
        w, h = images[0].size
        columns = 2 if len(images) in (2, 4) or sheet == "contactor" else 4 if len(images) == 12 else COLUMNS
        rows = -(-len(images) // columns)
        board = Image.new("RGB", (columns * (w + GAP) - GAP, rows * (h + GAP) - GAP), (30, 30, 34))
        for i, image in enumerate(images):
            board.paste(image, ((i % columns) * (w + GAP), (i // columns) * (h + GAP)))
        board.save(PREVIEWS_DIR / f"{sheet}.png", optimize=True)
    for name in ("scene", "scene_dos", "scene_phase2", "scene_phase3", "scene_phase4", "scene_phase5", "scene_phase5_lit",
                 "scene_phase6", "scene_phase6_lit", "scene_phase6_cables",
                 "scene_phase7", "scene_phase7_lit"):
        if not (source / f"{name}.png").is_file():
            continue
        Image.open(source / f"{name}.png").convert("RGB").save(PREVIEWS_DIR / f"{name}.png", optimize=True)


if __name__ == "__main__":
    main()
