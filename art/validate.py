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
       for m in ("laminating_press", "etching_station", "cnc_drill", "soldering_station")},
    **{c: {d: BOOLEAN for d in ("north", "east", "south", "west", "up", "down")}
       for c in ("signal_cable", "bus_cable_8", "bus_cable_16", "bus_cable_32")},
}
# Budget propre à certains blocs ; les autres suivent MAX_TRIANGLES.
TRIANGLE_BUDGETS = {"electronic_workbench": 400, "test_bench": 400, "logic_workbench": 400}
ITEMS = ("copper_wire", "resistor", "battery", "multimeter", "schematic_plan", "logic_plan", "invention_sheet",
         "capacitor", "inductor", "switch", "diode", "npn", "pnp", "nmos", "pmos",
         "laminate", "copper_clad", "etched_board", "drilled_board")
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


def check_quads(where, quads):
    """UV dans la texture, transparence cohérente avec le render_type, normales définies."""
    for quad in quads:
        check_texture(quad.texture, where)
        check(all(-1e-6 <= c <= 1 + 1e-6 for uv in quad.uv for c in uv), f"{where} : UV hors de la texture {quad.uv}")
        check(all(-1e-4 <= c <= 1 + 1e-4 for p in quad.pos for c in p), f"{where} : sommet hors du bloc {quad.pos}")
        check(any(mcmodel.normal_of(quad.pos)), f"{where} : face dégénérée")
        image = Image.open(mcmodel.asset_path(quad.texture, "textures", ".png")).convert("RGBA")
        if quad.render_type.endswith("solid"):
            us, vs = [u * image.width for u, _ in quad.uv], [v * image.height for _, v in quad.uv]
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
            check_quads(f"{block} {state}", quads)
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

    for path in sorted((ASSETS_DIR / "textures").rglob("*.png")):
        check(path in used_textures, f"texture jamais utilisée : {path.relative_to(ASSETS_DIR)}")
    for path in sorted((ASSETS_DIR / "models").rglob("*.json")):
        check(path in used_models, f"modèle jamais utilisé : {path.relative_to(ASSETS_DIR)}")
    for error in dict.fromkeys(errors):
        print("ERREUR", error)
    print("Validation :", f"{len(set(errors))} erreur(s)" if errors else "tout est cohérent")
    sys.exit(1 if errors else 0)


if __name__ == "__main__":
    main()
