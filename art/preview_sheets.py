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
    "lead_battery": [f"lead_battery{c}__{view}" for view in ("avant", "face")
                     for c in ("", "_1", "_2", "_3", "_4")] + [f"lead_battery_4__{view}" for view in
                     ("arriere", "profil", "dessus")] + ["lead_battery__inventaire"] * 2,
    **{block: [f"{block}{state}__{view}" for view in ("avant", "face", "profil", "dessus", "arriere")
               for state in ("", suffix)] + [f"{block}__inventaire"] * 2
       for block, suffix in (("circuit_breaker", "_closed"), ("wire_drawer", "_lit"))},
    "power_cable": [f"power_cable_{c}__{view}" for c in ("droit", "angle", "complet", "isole")
                    for view in ("avant", "arriere")] + ["power_cable__inventaire"],
    "conveyor": [f"conveyor{s}__{view}" for s in ("", "_left", "_right") for view in ("avant", "dessus", "profil", "face")],
    "conveyor_sorter": [f"conveyor_sorter__{view}" for view in
                        ("avant", "dessus", "face", "profil", "arriere", "dessous", "inventaire", "avant")],
    **{block: [f"{block}{state}__{view}" for state in ("", "_lit")
               for view in ("avant", "face", "profil", "dessus", "arriere", "inventaire") if not (state and view == "inventaire")]
              + [f"{block}__inventaire"]
       for block in ("conveyor_motor", "optical_sensor", "robotic_arm")},
    "items_blocks_phase9": [f"{block}__inventaire" for block in
                            ("conveyor", "conveyor_sorter", "conveyor_motor", "optical_sensor", "robotic_arm")],
    "robotic_arm_parts": [f"robotic_arm_{part}__{view}" for view in ("vue", "profil")
                          for part in ("turret", "lower", "upper", "tool")],
    "robotic_arm_assembly": [f"arm_{pose}__{view}" for view in ("profil", "vue") for pose in ("plie", "tendu", "droit")],
    # Phase 10 : une planche par machine, quatre vues par ligne.
    **{block: [f"{block}{state}__{view}" for state in ("", "_lit")
               for view in ("avant", "face", "dessus", "arriere")]
              + [f"{block}__entree", f"{block}_lit__entree", f"{block}__dessous", f"{block}__inventaire"]
       for block in ("screen_printer", "pick_and_place", "reflow_oven", "depaneler",
                     "supervision_station", "reel_winder")},
    "network_cable": ["network_cable_droit__avant", "network_cable_complet__avant", "network_cable__inventaire"],
    "moving_parts_phase10": [f"{name}__vue" for name in
                             ("screen_printer_squeegee", "pick_and_place_head", "depaneler_saw")],
    **{block: [f"{block}{state}__{view}" for state in ("", "_lit")
               for view in ("avant", "face", "dessus", "arriere")]
              + [f"{block}__entree", f"{block}_lit__entree", f"{block}__dessous", f"{block}__inventaire"]
       for block in ("inserter", "wave_solderer")},
    **{block: [f"{block}{state}__{view}" for state in ("", "_lit")
               for view in ("avant", "face", "dessus", "arriere")]
              + [f"{block}__entree", f"{block}_lit__entree", f"{block}__dessous", f"{block}__inventaire"]
       for block in ("etching_line", "spindle_drill")},
    **{block: [f"{block}{state}__{view}" for state in ("", "_lit")
               for view in ("avant", "face", "dessus", "arriere")]
              + [f"{block}__entree", f"{block}_lit__entree", f"{block}__dessous", f"{block}__inventaire"]
       for block in ("passives_line", "discretes_line")},
    **{block: [f"{block}{state}__{view}" for state in ("", "_lit")
               for view in ("avant", "face", "dessus", "arriere")]
              + [f"{block}__entree", f"{block}_lit__entree", f"{block}__dessous", f"{block}__inventaire"]
       for block in ("pod_loader", "photo_cell", "process_cell", "wafer_prober")},
    "ceiling_rail": [f"ceiling_rail_{c}__{view}" for c in ("droit", "virage", "te", "croix", "bout", "isole")
                     for view in ("vue", "dessous")] + ["ceiling_rail__inventaire", "ceiling_rail__inventaire"],
    "hoist_dock": [f"hoist_dock{state}__{view}" for state in ("", "_lit")
                   for view in ("avant", "face", "dessous", "arriere")] + ["hoist_dock__inventaire", "hoist_dock__gare"],
    "moving_parts_phase14": [f"{name}__vue" for name in
                             ("hoist_vehicle", "hoist_gripper", "wafer_pod_closed", "wafer_pod_empty")]
                            + ["hoist_attelage__face", "hoist_attelage__vue", "wafer_pod__inventaire",
                               "wafer_pod_closed__inventaire"],
    "moving_parts_phase12": ["spindle_drill_gantry__vue", "spindle_drill_gantry__face",
                             "spindle_drill_gantry__course", "spindle_drill_gantry__course_basse"],
    "challenge_bench": [f"challenge_bench__{view}" for view in ("avant", "face", "inventaire", "arriere")],
    "moving_parts_phase11": ["inserter_head__vue", "inserter_head__face", "inserter_head__course",
                             "inserter_head__course_basse"],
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
        phase10 = sheet in ("screen_printer", "pick_and_place", "reflow_oven", "depaneler",
                            "supervision_station", "reel_winder", "inserter", "wave_solderer",
                            "etching_line", "spindle_drill",
                            "passives_line", "discretes_line",
                            "pod_loader", "photo_cell", "process_cell", "wafer_prober", "hoist_dock",
                            "moving_parts_phase14", "ceiling_rail")
        images = [image.resize((w, h), Image.LANCZOS) if image.size != (w, h) else image for image in images]
        columns = 4 if phase10 else 4 if sheet in ("conveyor", "conveyor_sorter", "robotic_arm_parts") else 6 if sheet in ("conveyor_motor", "optical_sensor", "robotic_arm") else 5 if sheet == "lead_battery" else 2 if sheet in ("circuit_breaker", "wire_drawer") else 2 if len(images) in (2, 4) or sheet == "contactor" else 4 if len(images) == 12 else COLUMNS
        rows = -(-len(images) // columns)
        board = Image.new("RGB", (columns * (w + GAP) - GAP, rows * (h + GAP) - GAP), (30, 30, 34))
        for i, image in enumerate(images):
            board.paste(image, ((i % columns) * (w + GAP), (i // columns) * (h + GAP)))
        board.save(PREVIEWS_DIR / f"{sheet}.png", optimize=True)
    for name in ("scene", "scene_dos", "scene_phase2", "scene_phase3", "scene_phase4", "scene_phase5", "scene_phase5_lit",
                 "scene_phase6", "scene_phase6_lit", "scene_phase6_cables",
                 "scene_phase7", "scene_phase7_lit",
                 "scene_phase8", "scene_phase8_lit", "scene_phase8_dos", "scene_phase8_lit_dos",
                 "scene_phase9", "scene_phase9_lit",
                 "scene_phase10", "scene_phase10_lit", "scene_phase10_face", "scene_phase10_face_lit",
                 "scene_phase11", "scene_phase11_lit", "scene_phase11_face", "scene_phase11_face_lit",
                 "scene_phase12", "scene_phase12_lit", "scene_phase12_face", "scene_phase12_face_lit",
                 "scene_phase13", "scene_phase13_lit", "scene_phase13_face", "scene_phase13_face_lit",
                 "scene_phase14", "scene_phase14_lit", "scene_phase14_face", "scene_phase14_face_lit"):
        if not (source / f"{name}.png").is_file():
            continue
        Image.open(source / f"{name}.png").convert("RGB").save(PREVIEWS_DIR / f"{name}.png", optimize=True)


if __name__ == "__main__":
    main()
