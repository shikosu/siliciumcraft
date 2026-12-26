"""Contrôle des ressources : JSON lisibles, références existantes, états couverts.

Usage : python3 art/validate.py   (code de sortie 1 à la moindre erreur)
"""
import itertools
import math
import sys

from PIL import Image

import mcmodel
from common import ASSETS_DIR

FACING = ("north", "south", "east", "west")
BOOLEAN = ("true", "false")
BLOCK_STATES = {
    "hand_crank_dynamo": {"facing": FACING},
    "copper_cable": {d: BOOLEAN for d in ("north", "east", "south", "west", "up", "down")},
    "lamp": {"lit": BOOLEAN},
    "fe_to_grid_converter": {"facing": FACING},
    "grid_to_fe_converter": {"facing": FACING},
    "electronic_workbench": {"facing": FACING},
    "test_bench": {"facing": FACING},
    "logic_workbench": {"facing": FACING},
    "pcb": {"facing": FACING, "lit": BOOLEAN},
    **{m: {"facing": FACING, "lit": BOOLEAN}
       for m in ("laminating_press", "etching_station", "cnc_drill", "soldering_station",
                 "diffusion_furnace", "arc_furnace", "crystal_puller", "wafer_saw", "contact_aligner",
                 "wafer_stepper", "excimer_scanner", "process_station", "chip_tester",
                 "clean_room_filter", "combustion_generator")},
    **{c: {d: BOOLEAN for d in ("north", "east", "south", "west", "up", "down")}
       for c in ("signal_cable", "bus_cable_8", "bus_cable_16", "bus_cable_32")},
    **{m: {"facing": FACING, "lit": BOOLEAN}
       for m in ("chassis", "terminal", "rom_burner", "certification_bench")},
    **{m: {"facing": FACING, "lit": BOOLEAN} for m in ("coil_winder", "vacuum_pump")},
    "contactor": {"facing": FACING, "closed": BOOLEAN},
    "audio_rack": {"facing": FACING, "lit": BOOLEAN},
    "audio_speaker": {"facing": FACING},
    "challenge_bench": {"facing": FACING},
    **{m: {"facing": FACING} for m in ("seven_segment", "led_matrix")},
    "lead_battery": {"facing": FACING, "charge": ("0", "1", "2", "3", "4")},
    "circuit_breaker": {"facing": FACING, "closed": BOOLEAN},
    "power_cable": {d: BOOLEAN for d in ("north", "east", "south", "west", "up", "down")},
    "wire_drawer": {"facing": FACING, "lit": BOOLEAN},
    "conveyor": {"facing": FACING, "left": BOOLEAN, "right": BOOLEAN, "running": BOOLEAN},
    "conveyor_sorter": {"facing": FACING, "running": BOOLEAN},
    "conveyor_motor": {"facing": FACING, "lit": BOOLEAN},
    "optical_sensor": {"facing": FACING, "lit": BOOLEAN},
    "robotic_arm": {"facing": FACING, "lit": BOOLEAN},
    "screen_printer": {"facing": FACING, "lit": BOOLEAN},
    "pick_and_place": {"facing": FACING, "lit": BOOLEAN, "part": ("0", "1", "2")},
    "reflow_oven": {"facing": FACING, "lit": BOOLEAN, "part": ("0", "1", "2")},
    "depaneler": {"facing": FACING, "lit": BOOLEAN},
    "supervision_station": {"facing": FACING, "lit": BOOLEAN},
    "reel_winder": {"facing": FACING, "lit": BOOLEAN},
    "inserter": {"facing": FACING, "lit": BOOLEAN, "part": ("0", "1", "2")},
    "wave_solderer": {"facing": FACING, "lit": BOOLEAN, "part": ("0", "1", "2")},
    "etching_line": {"facing": FACING, "lit": BOOLEAN, "part": ("0", "1", "2")},
    "spindle_drill": {"facing": FACING, "lit": BOOLEAN, "part": ("0", "1", "2")},
    "passives_line": {"facing": FACING, "lit": BOOLEAN, "part": ("0", "1", "2")},
    "discretes_line": {"facing": FACING, "lit": BOOLEAN, "part": ("0", "1", "2")},
    **{m: {"facing": FACING, "lit": BOOLEAN, "part": ("0", "1", "2")}
       for m in ("pod_loader", "photo_cell", "process_cell", "wafer_prober")},
    "ceiling_rail": {d: BOOLEAN for d in ("north", "east", "south", "west")},
    "hoist_dock": {"facing": FACING, "lit": BOOLEAN},
    "network_cable": {d: BOOLEAN for d in ("north", "east", "south", "west", "up", "down")},
}
# Pièces mobiles sans blockstate, tournées par le code : elles peuvent dépasser du bloc.
PART_MODELS = tuple(f"robotic_arm_{part}" for part in ("turret", "lower", "upper", "tool")) + (
    "screen_printer_squeegee", "pick_and_place_head", "depaneler_saw", "inserter_head",
    "spindle_drill_gantry", "hoist_vehicle", "hoist_gripper", "hoist_belt", "wafer_pod_closed", "wafer_pod_empty")
# Gabarits (en pixels) que le code suppose : pièces de la phase 14 et rail.
PART_BOUNDS = {"hoist_vehicle": ((3, 6, 3), (13, 11.5, 13)), "hoist_gripper": ((4, 0, 4), (12, 3, 12)),
               "hoist_belt": ((7.5, 0, 7.5), (8.5, 16, 8.5)), "wafer_pod_closed": ((3, 0, 3), (13, 9, 13)),
               "wafer_pod_empty": ((3, 0, 3), (13, 9, 13))}
# Cases à platine de chargement : (bloc, case).
PORTS = {("pod_loader", "1"), ("pod_loader", "2"), ("photo_cell", "1"), ("photo_cell", "2"),
         ("process_cell", "1"), ("process_cell", "2"), ("wafer_prober", "1"), ("wafer_prober", "2")}
# Volume (en pixels) du dock, avant au nord, où se gare le chariot.
DOCK_FREE = ((3, 0, 0), (13, 11, 13))
# Blocs contrôlés contre les faces confondues (phases 5 à 7).
NO_OVERLAP = ("diffusion_furnace", "arc_furnace", "crystal_puller", "wafer_saw", "contact_aligner",
              "wafer_stepper", "excimer_scanner", "process_station", "chip_tester",
              "clean_room_filter", "combustion_generator",
              "chassis", "terminal", "rom_burner", "certification_bench",
              "coil_winder", "vacuum_pump", "contactor",
              "lead_battery", "circuit_breaker", "wire_drawer",
              "conveyor", "conveyor_sorter", "conveyor_motor", "optical_sensor", "robotic_arm",
              "screen_printer", "pick_and_place", "reflow_oven", "depaneler", "supervision_station", "reel_winder",
              "inserter", "wave_solderer", "etching_line", "spindle_drill",
              "passives_line", "discretes_line",
              "pod_loader", "photo_cell", "process_cell", "wafer_prober", "ceiling_rail", "hoist_dock",
              "audio_rack", "audio_speaker", "seven_segment", "led_matrix", "challenge_bench")
# Budget propre à certains blocs ; les autres suivent MAX_TRIANGLES. Les cylindres faits
# de tranches coûtent plus cher que les pavés des premières machines.
TRIANGLE_BUDGETS = {"electronic_workbench": 400, "test_bench": 400, "logic_workbench": 400,
                    "diffusion_furnace": 900, "arc_furnace": 700, "crystal_puller": 700, "wafer_saw": 700,
                    "contact_aligner": 700, "wafer_stepper": 700, "process_station": 900,
                    "combustion_generator": 700,
                    "chassis": 500, "certification_bench": 600,
                    "coil_winder": 900, "vacuum_pump": 900, "contactor": 500,
                    "wire_drawer": 900,
                    "conveyor_motor": 900, "robotic_arm": 600,
                    "screen_printer": 900, "pick_and_place": 900, "reflow_oven": 600, "depaneler": 700,
                    "supervision_station": 500, "reel_winder": 600,
                    "inserter": 900, "wave_solderer": 700, "etching_line": 900, "spindle_drill": 900,
                    "passives_line": 900, "discretes_line": 900,
                    "pod_loader": 900, "photo_cell": 900, "process_cell": 900, "wafer_prober": 900,
                    "ceiling_rail": 400, "hoist_dock": 600}
ITEMS = ("copper_wire", "resistor", "battery", "multimeter", "schematic_plan", "logic_plan", "invention_sheet",
         "capacitor", "inductor", "switch", "diode", "npn", "pnp", "nmos", "pmos",
         "laminate", "copper_clad", "etched_board", "drilled_board",
         "raw_silicon", "silicon_ingot", "refined_silicon_ingot", "wafer", "photoresist", "process_gas",
         "mask_blank", "mask_set", "dip_package", "qfp_package", "chip", "silicon_scrap", "quartz_crystal",
         "clean_suit_helmet", "clean_suit_chestplate", "clean_suit_leggings", "clean_suit_boots",
         "cpu_card", "ram_card", "rom_card", "io_card", "power_card", "program_tape", "macro_plan",
         "relay", "transformer", "vacuum_diode", "triode", "zener", "led", "potentiometer", "capacitor_hv",
         "buzzer", "tube_grid", "regulator", "op_amp", "teach_pendant",
         "laminate_panel", "copper_clad_panel", "etched_panel", "drilled_panel", "pasted_panel",
         "populated_panel", "assembled_panel", "stencil", "solder_paste", "empty_reel", "component_reel", "chip_qfp",
         "inserted_panel", "wave_soldered_panel", "solder_bar",
         "capacitor_polarized", "op_amp_audio", "speaker", "jack", "ota", "jfet_n", "jfet_p",
         "rack_module", "audio_cable")
# Calques d'armure : lus par le jeu d'après le matériau, aucun modèle ne les cite.
ARMOR_LAYERS = ("clean_suit_layer_1", "clean_suit_layer_2")
VANILLA_PARENTS = {"minecraft:block/block", "minecraft:item/generated", "minecraft:item/handheld"}
MAX_TRIANGLES = 500
MAX_TEXTURE_PX = 32

errors, used_textures, used_models = [], set(), set()


def check(condition, message):
    if not condition:
        errors.append(message)
    return condition


def triangles(quads):
    return sum(1 if q.pos[2] == q.pos[3] else 2 for q in quads)


# Textures découpées : les pavés qui les portent ne cachent pas ce qui est derrière.
SEE_THROUGH = ("machine_quartz", "machine_mask", "machine_discs", "rom_burner_reel", "vacuum_pump_gauge", "vacuum_pump_gauge_on",
               "line_glass", "printer_stencil", "inserter_tube", "reel_face", "depaneler_disc",
               "etch_spray_on", "etch_water_on",
               "discrete_quartz", "passive_pane", "passive_reel", "passive_reel_on", "discrete_reel", "discrete_reel_on",
               "discrete_disc", "discrete_disc_on",
               "semi_pane", "semi_spin", "semi_spin_on", "semi_expose", "semi_expose_on", "semi_plasma",
               "semi_plasma_on", "semi_probe_wafer", "semi_map", "semi_map_on")


def solid_boxes(model):
    """Bornes (en blocs) des pavés opaques et droits du modèle."""
    boxes = []
    for element in model.elements or []:
        textures = {mcmodel.texture_of(model, f["texture"]).rsplit("/", 1)[1] for f in element["faces"].values()}
        if "rotation" not in element and not textures & set(SEE_THROUGH):
            boxes.append(([c / 16 for c in element["from"]], [c / 16 for c in element["to"]]))
    return boxes


def visible_overlap(a, b, solids):
    """Vrai si les deux faces, de même sens et dans le même plan, se recouvrent à l'air libre."""
    normal = mcmodel.normal_of(a.pos)
    if sum(x * y for x, y in zip(normal, mcmodel.normal_of(b.pos))) < 0.999:
        return False
    axis = max(range(3), key=lambda i: abs(normal[i]))
    if abs(normal[axis]) < 0.999 or abs(a.pos[0][axis] - b.pos[0][axis]) > 1e-4:
        return False
    spans = []
    for i in range(3):
        if i == axis:
            spans.append([a.pos[0][axis] + 1e-3 * normal[axis]])
            continue
        low = max(min(p[i] for p in a.pos), min(p[i] for p in b.pos))
        high = min(max(p[i] for p in a.pos), max(p[i] for p in b.pos))
        if high - low < 1e-4:
            return False
        spans.append([low + (high - low) * k / 16 for k in range(1, 16, 2)])
    # Un point juste devant le recouvrement, hors de tout pavé : la face se voit.
    return any(not any(all(lo[i] < p[i] < hi[i] for i in range(3)) for lo, hi in solids)
               for p in itertools.product(*spans) if p[1] > 0)


def check_overlaps(where, quads, solids):
    for a, b in itertools.combinations(quads, 2):
        if (a.texture, a.uv) != (b.texture, b.uv) and visible_overlap(a, b, solids):
            check(False, f"{where} : faces confondues vers {mcmodel.nearest_direction(mcmodel.normal_of(a.pos))} "
                         f"en {[round(c * 16, 2) for c in a.pos[0]]} et {[round(c * 16, 2) for c in b.pos[0]]}")


def check_port(where, quads):
    """Platine 12×12 centrée, dessus à y = 16, et rien au-dessus sauf les ergots (≤ 16,3)."""
    tops = [q for q in quads if q.texture.endswith("/semi_deck")]
    check(len(tops) == 1 and all(abs(p[1] - 1) < 1e-6 for p in tops[0].pos)
          and sorted({(round(p[0] * 16, 3), round(p[2] * 16, 3)) for p in tops[0].pos})
          == [(2, 2), (2, 14), (14, 2), (14, 14)], f"{where} : platine de chargement absente ou mal placée")
    check(all(p[1] <= 16.3 / 16 for q in quads for p in q.pos), f"{where} : relief au-dessus de y = 16,3")


def check_free_volume(where, model, low, high):
    for element in model.elements or []:
        inside = all(element["from"][i] < high[i] - 1e-4 and element["to"][i] > low[i] + 1e-4 for i in range(3))
        check(not inside, f"{where} : pavé dans le volume libre {element['from']} {element['to']}")


def check_box(where, quads, low, high):
    check(all(low[i] - 1e-4 <= p[i] * 16 <= high[i] + 1e-4 for q in quads for p in q.pos for i in range(3)),
          f"{where} : sort du gabarit {low}..{high}")


def check_overrides(item):
    """Modèles de rechange d'un item (prédicats fournis par le client)."""
    data = mcmodel.load_json(ASSETS_DIR / "models/item" / f"{item}.json")
    for override in data.get("overrides", []):
        check_model_chain(override["model"])


def check_armor():
    for name in ARMOR_LAYERS:
        path = ASSETS_DIR / "textures/models/armor" / f"{name}.png"
        if check(path.is_file(), f"calque d'armure absent : {name}"):
            used_textures.add(path)
            check(Image.open(path).size == (64, 32), f"{name} : un calque d'armure fait 64×32")


def check_texture(identifier, where):
    path = mcmodel.asset_path(identifier, "textures", ".png")
    if check(path.is_file(), f"{where} : texture absente {identifier}"):
        used_textures.add(path)


def check_model_chain(identifier):
    used_models.add(mcmodel.asset_path(identifier, "models", ".json"))
    model = mcmodel.load_model(identifier)
    for parent in model.parents:
        if mcmodel.split_id(parent)[0] == mcmodel.NAMESPACE:
            used_models.add(mcmodel.asset_path(parent, "models", ".json"))
        else:
            check(parent in VANILLA_PARENTS, f"{identifier} : parent vanilla inattendu {parent}")
    check_textures(model)
    return model


def check_textures(model):
    """Textures du modèle et, pour un modèle composite, de chacun de ses enfants."""
    check("particle" in model.textures or "layer0" in model.textures, f"{model.name} : pas de texture de particules")
    for reference in model.textures.values():
        check_texture(mcmodel.texture_of(model, reference), model.name)
    for name, child in (model.loader or {}).get("children", {}).items():
        check_textures(mcmodel.resolve_model(child, f"{model.name}#{name}"))


def is_animated(path):
    return path.with_name(path.name + ".mcmeta").is_file()


def check_quads(where, quads, bounds=(0, 1)):
    """UV dans la texture, transparence cohérente avec le render_type, normales définies."""
    for quad in quads:
        check_texture(quad.texture, where)
        check(all(-1e-6 <= c <= 1 + 1e-6 for uv in quad.uv for c in uv), f"{where} : UV hors de la texture {quad.uv}")
        check(all(bounds[0] - 1e-4 <= c <= bounds[1] + 1e-4 for p in quad.pos for c in p), f"{where} : sommet hors du bloc {quad.pos}")
        check(any(mcmodel.normal_of(quad.pos)), f"{where} : face dégénérée")
        image = Image.open(mcmodel.asset_path(quad.texture, "textures", ".png")).convert("RGBA")
        height = image.width if is_animated(mcmodel.asset_path(quad.texture, "textures", ".png")) else image.height
        if quad.render_type.endswith("solid"):
            us, vs = [u * image.width for u, _ in quad.uv], [v * height for _, v in quad.uv]
            box = (math.floor(min(us) + 1e-3), math.floor(min(vs) + 1e-3),
                   math.ceil(max(us) - 1e-3), math.ceil(max(vs) - 1e-3))
            check(image.crop(box).getextrema()[3][0] == 255, f"{where} : pixels transparents en rendu « solid »")


def main():
    for path in sorted(ASSETS_DIR.rglob("*.json")):
        try:
            mcmodel.load_json(path)
        except ValueError as error:
            check(False, f"{path} : JSON illisible ({error})")
    for path in sorted((ASSETS_DIR / "textures").rglob("*.png")):
        size = Image.open(path).size
        if is_animated(path):
            check(size[0] == 16 and size[1] % 16 == 0, f"{path.name} : bande d'animation de taille {size}")
        elif path.stem not in ARMOR_LAYERS:
            check(size[0] == size[1] and size[0] in (16, MAX_TEXTURE_PX), f"{path.name} : taille {size}")

    for block, properties in BLOCK_STATES.items():
        count, most = 0, 0
        for values in itertools.product(*properties.values()):
            state = dict(zip(properties, values))
            variants = mcmodel.state_variants(block, state)
            check(variants, f"{block} {state} : aucun modèle")
            if "multipart" not in mcmodel.load_json(ASSETS_DIR / "blockstates" / f"{block}.json"):
                check(len(variants) == 1, f"{block} {state} : {len(variants)} variantes")
            if "facing" in state:
                # Le modèle a son avant au nord : la rotation doit l'amener du bon côté.
                front = mcmodel.rotate((0, 0, -1), "y", -variants[0].get("y", 0), origin=(0, 0, 0))
                check(mcmodel.nearest_direction(front) == state["facing"], f"{block} {state} : avant mal orienté")
            for variant in variants:
                check_model_chain(variant["model"])
            quads = mcmodel.state_quads(block, state)
            check(quads, f"{block} {state} : modèle vide")
            port = (block, state.get("part")) in PORTS
            check_quads(f"{block} {state}", quads, bounds=(0, 16.3 / 16) if port else (0, 1))
            if port and state["facing"] == "north":
                check_port(f"{block} {state}", quads)
            if block == "hoist_dock" and state["facing"] == "north":
                for variant in variants:
                    check_free_volume(f"{block} {state}", mcmodel.load_model(variant["model"]), *DOCK_FREE)
            if block == "ceiling_rail":
                check_box(f"{block} {state}", quads, (0, 11, 0), (16, 16, 16))
            if block in NO_OVERLAP and state.get("facing", "north") == "north":
                solids = [b for variant in variants for b in solid_boxes(mcmodel.load_model(variant["model"]))]
                check_overlaps(f"{block} {state}", quads, solids)
            most = max(most, triangles(quads))
            count += 1
        check(most < TRIANGLE_BUDGETS.get(block, MAX_TRIANGLES), f"{block} : {most} triangles")
        item = check_model_chain(f"{mcmodel.NAMESPACE}:item/{block}")
        check(mcmodel.model_quads(item), f"item {block} : modèle vide")
        print(f"{block:24} {count:3} états, {most:4} triangles au plus")
    for item in ITEMS:
        model = check_model_chain(f"{mcmodel.NAMESPACE}:item/{item}")
        check("layer0" in model.textures, f"item {item} : pas de layer0")
        print(f"{item:24} item plat")

    pod = check_model_chain(f"{mcmodel.NAMESPACE}:item/wafer_pod")
    check(mcmodel.model_quads(pod), "item wafer_pod : modèle vide")
    check_overrides("wafer_pod")

    for name in PART_MODELS:
        part = check_model_chain(f"{mcmodel.NAMESPACE}:block/{name}")
        quads = mcmodel.model_quads(part)
        check(quads, f"{name} : modèle vide")
        check_quads(name, quads, bounds=(-1, 2))
        if name in PART_BOUNDS:
            check_box(name, quads, *PART_BOUNDS[name])
        check_overlaps(name, quads, solid_boxes(part))
        check(triangles(quads) < MAX_TRIANGLES, f"{name} : {triangles(quads)} triangles")
        print(f"{name:24} pièce mobile, {triangles(quads):4} triangles")

    check_armor()
    for path in sorted((ASSETS_DIR / "textures").rglob("*.png")):
        if "gui" in path.relative_to(ASSETS_DIR).parts:
            continue  # images d'écran, citées par le code Java et non par un modèle
        check(path in used_textures, f"texture jamais utilisée : {path.relative_to(ASSETS_DIR)}")
    for path in sorted((ASSETS_DIR / "models").rglob("*.json")):
        check(path in used_models, f"modèle jamais utilisé : {path.relative_to(ASSETS_DIR)}")
    for error in dict.fromkeys(errors):
        print("ERREUR", error)
    print("Validation :", f"{len(set(errors))} erreur(s)" if errors else "tout est cohérent")
    sys.exit(1 if errors else 0)


if __name__ == "__main__":
    main()
