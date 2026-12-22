"""Modèles JSON, blockstates et modèles d'items de la phase 1.

Usage : python3 art/make_models.py
Les coordonnées sont en pixels (un bloc = 16). L'avant d'un bloc orientable est
au nord (z = 0), comme pour le four de Minecraft ; le blockstate fait tourner.
"""
import json

from common import ASSETS_DIR
from mcmodel import FACE_VERTICES

MOD = "siliciumcraft"
BLOCK_PARENT = "minecraft:block/block"      # apporte les transformations d'affichage
FACING_ROTATION = {"north": 0, "east": 90, "south": 180, "west": 270}
ALL_FACES = ("north", "south", "east", "west", "up", "down")


def write(path, data):
    target = ASSETS_DIR / f"{path}.json"
    target.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(data, indent=2, ensure_ascii=False)
    target.write_text(_compact(text) + "\n", encoding="utf-8")


def _compact(text):
    """Remet les listes de nombres sur une seule ligne, pour rester lisible."""
    import re
    return re.sub(r"\[\s+([-\d.,\s]+?)\s+\]", lambda m: "[" + re.sub(r"\s+", " ", m.group(1)) + "]", text)


def number(value):
    return int(value) if float(value).is_integer() else round(value, 4)


def face(direction, lo, hi, uv_of, texture, cull=None):
    """Face d'un pavé dont les UV viennent d'une fonction (x, y, z) → (u, v).

    Minecraft ne connaît qu'un rectangle et une rotation par quarts de tour ; on
    cherche la combinaison qui donne les quatre UV voulus.
    """
    corners = [tuple((lo, hi)[v[i]][i] for i in range(3)) for v in FACE_VERTICES[direction]]
    wanted = [uv_of(*corner) for corner in corners]
    for turns in range(4):
        by_index = {(i + turns) % 4: wanted[i] for i in range(4)}
        (u0, v0), (u1, v1) = by_index[0], by_index[2]
        if by_index[1] == (u0, v1) and by_index[3] == (u1, v0):
            result = {"uv": [number(c) for c in (u0, v0, u1, v1)], "texture": texture}
            if turns:
                result["rotation"] = turns * 90
            if cull:
                result["cullface"] = cull
            return result
    raise ValueError(f"UV non rectangulaires sur la face {direction}")


def region(direction, lo, hi, u, v, texture, cull=None):
    """Face lue droite (non retournée) dans la texture à partir du coin (u, v)."""
    maps = {
        "up": lambda x, y, z: (u + x - lo[0], v + z - lo[2]),
        "down": lambda x, y, z: (u + x - lo[0], v + hi[2] - z),
        "north": lambda x, y, z: (u + hi[0] - x, v + hi[1] - y),
        "south": lambda x, y, z: (u + x - lo[0], v + hi[1] - y),
        "west": lambda x, y, z: (u + z - lo[2], v + hi[1] - y),
        "east": lambda x, y, z: (u + hi[2] - z, v + hi[1] - y),
    }
    return face(direction, lo, hi, maps[direction], texture, cull)


def box(lo, hi, faces, **extra):
    return {"from": [number(c) for c in lo], "to": [number(c) for c in hi], **extra, "faces": faces}


def block_model(name, **content):
    write(f"models/block/{name}", {"parent": BLOCK_PARENT, **content})


def tex(name):
    return f"{MOD}:block/{name}"


# --------------------------------------------------------------------------- câble

def cable_strands(z0, z1):
    """Tronçon de torsade 6×6 le long de z, hélice continue d'une face à l'autre."""
    lo, hi = (5, 5, z0), (11, 11, z1)
    # Le dessous est à 12 px du dessus sur le périmètre : la bande est décalée de 4.
    shift = 4 if z1 <= 11 else 0
    return {
        "up": face("up", lo, hi, lambda x, y, z: (z, x - 5), "#cable"),
        "east": face("east", lo, hi, lambda x, y, z: (z, 6 + 11 - y), "#cable"),
        "down": face("down", lo, hi, lambda x, y, z: (z + shift, 11 - x), "#cable"),
        "west": face("west", lo, hi, lambda x, y, z: (16 - z, 6 + 11 - y), "#cable"),
    }


def copper_cable():
    textures = {"particle": tex("copper_cable"), "cable": tex("copper_cable"), "joint": tex("copper_cable_joint")}
    end = region("north", (5, 5, 0), (11, 11, 5), 8, 0, "#joint", "north")
    arm = box((5, 5, 0), (11, 11, 5), {"north": end, **cable_strands(0, 5)})
    straight = box((5, 5, 5), (11, 11, 11), cable_strands(5, 11))
    lo, hi = (4.5, 4.5, 4.5), (11.5, 11.5, 11.5)
    joint = box(lo, hi, {d: region(d, lo, hi, 0, 0, "#joint") for d in ALL_FACES})
    block_model("copper_cable_arm", textures=textures, elements=[arm])
    block_model("copper_cable_straight", textures=textures, elements=[straight])
    block_model("copper_cable_joint", textures=textures, elements=[joint])

    # Inventaire : un tronçon complet avec son manchon, agrandi pour rester lisible.
    whole = box((5, 5, 0), (11, 11, 16), {
        "north": region("north", (5, 5, 0), (11, 11, 16), 8, 0, "#joint"),
        "south": region("south", (5, 5, 0), (11, 11, 16), 8, 0, "#joint"),
        **cable_strands(0, 16)})
    block_model("copper_cable_inventory", textures=textures, elements=[whole, joint], display={
        "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.85, 0.85, 0.85]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.35, 0.35, 0.35]},
        "fixed": {"rotation": [0, 90, 0], "translation": [0, 0, 0], "scale": [0.75, 0.75, 0.75]},
    })

    # Trois cas « tout droit » : pas de manchon, la torsade traverse le bloc.
    axes = {
        "z": ({"north", "south"}, {}),
        "x": ({"east", "west"}, {"y": 90}),
        "y": ({"up", "down"}, {"x": 90}),
    }
    sides = ("north", "east", "south", "west", "up", "down")
    parts = []
    for pair, rotation in axes.values():
        when = {side: "true" if side in pair else "false" for side in sides}
        parts.append({"when": when, "apply": {"model": tex("copper_cable_straight"), **rotation}})
    # Manchon dans tous les autres cas : bout, angle, dérivation, câble isolé.
    # « Pas tout droit » = pour chaque axe, un côté manque ou un autre axe est relié.
    not_straight = []
    for pair, _ in axes.values():
        others = [side for side in sides if side not in pair]
        not_straight.append({"OR": [{side: "false"} for side in sides if side in pair]
                             + [{side: "true"} for side in others]})
    parts.append({"when": {"AND": not_straight}, "apply": {"model": tex("copper_cable_joint")}})
    arm_rotation = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270},
                    "up": {"x": 270}, "down": {"x": 90}}
    for side in sides:
        parts.append({"when": {side: "true"}, "apply": {"model": tex("copper_cable_arm"), **arm_rotation[side]}})
    write("blockstates/copper_cable", {"multipart": parts})
    write("models/item/copper_cable", {"parent": tex("copper_cable_inventory")})


# --------------------------------------------------------------------------- lampe

def lamp_body(filament):
    """Socle, douille et filament (découpe nette, donc render_type cutout)."""
    low_lo, low_hi = (1, 0, 1), (15, 2, 15)
    up_lo, up_hi = (2, 2, 2), (14, 6, 14)
    cap_lo, cap_hi = (5, 6, 5), (11, 8, 11)
    sides = ("north", "south", "east", "west")

    low = {d: region(d, low_lo, low_hi, 0, 0, "#side") for d in sides}
    low["up"] = region("up", low_lo, low_hi, 0, 0, "#base")
    low["down"] = region("down", low_lo, low_hi, 0, 0, "#base", "down")
    up = {d: region(d, up_lo, up_hi, 0, 2, "#side") for d in sides}
    up["up"] = region("up", up_lo, up_hi, 1, 1, "#base")
    cap = {d: region(d, cap_lo, cap_hi, 0, 6, "#socket") for d in sides}
    cap["up"] = region("up", cap_lo, cap_hi, 0, 0, "#socket")

    # Quatre bornes à hauteur de câble : un câble voisin arrive au contact du laiton.
    terminals = []
    for side, lo, hi, cheeks in (("north", (5, 2, 0), (11, 8, 2), ("east", "west")),
                                 ("south", (5, 2, 14), (11, 8, 16), ("east", "west")),
                                 ("west", (0, 2, 5), (2, 8, 11), ("north", "south")),
                                 ("east", (14, 2, 5), (16, 8, 11), ("north", "south"))):
        opposite = {"north": "south", "south": "north", "west": "east", "east": "west"}[side]
        top = ((lambda x, y, z, lo=lo: (8 + x - lo[0], 6 + z - lo[2])) if side in ("north", "south")
               else (lambda x, y, z, lo=lo: (8 + z - lo[2], 6 + x - lo[0])))
        terminals.append(box(lo, hi, {
            side: region(side, lo, hi, 8, 0, "#socket", side),
            opposite: region(opposite, lo, hi, 8, 0, "#socket"),
            "up": face("up", lo, hi, top, "#socket"),
            "down": face("down", lo, hi, top, "#socket"),
            **{d: region(d, lo, hi, 14, 0, "#socket") for d in cheeks}}))

    # Deux plans croisés à 45° ; chacun est visible des deux côtés.
    plane_lo, plane_hi = (4.5, 7.5, 8), (11.5, 14.5, 8)
    plane = {d: region(d, plane_lo, plane_hi, 0, 0, "#filament") for d in ("north", "south")}
    filaments = [box(plane_lo, plane_hi, plane, shade=False,
                     rotation={"origin": [8, 8, 8], "axis": "y", "angle": angle}) for angle in (45, -45)]
    return {
        "parent": BLOCK_PARENT,
        "render_type": "minecraft:cutout",
        "textures": {"particle": tex("lamp_base"), "base": tex("lamp_base"),
                     "side": tex("lamp_side"), "socket": tex("lamp_socket"), "filament": tex(filament)},
        "elements": [box(low_lo, low_hi, low), box(up_lo, up_hi, up), box(cap_lo, cap_hi, cap),
                     *terminals, *filaments],
    }


def lamp():
    for name, filament, glass in (("lamp", "lamp_filament", "lamp_glass"),
                                  ("lamp_lit", "lamp_filament_lit", "lamp_glass_lit")):
        bulb = {
            "parent": BLOCK_PARENT,
            "loader": "neoforge:obj",
            "render_type": "minecraft:translucent",
            "model": f"{MOD}:models/block/lamp_bulb.obj",
            "flip_v": True,
            "textures": {"particle": tex(glass), "glass": tex(glass)},
        }
        if name == "lamp_lit":
            # Ka = 1 dans ce .mtl : NeoForge rend alors le verre émissif et non ombré.
            bulb["mtl_override"] = f"{MOD}:models/block/lamp_bulb_lit.mtl"
        # Deux rendus différents dans un même bloc : un enfant par render_type.
        block_model(name, loader="neoforge:composite", textures={"particle": tex("lamp_base")},
                    children={"body": lamp_body(filament), "bulb": bulb},
                    item_render_order=["body", "bulb"])
    write("blockstates/lamp", {"variants": {
        "lit=false": {"model": tex("lamp")},
        "lit=true": {"model": tex("lamp_lit")},
    }})
    write("models/item/lamp", {"parent": tex("lamp"), "display": {
        "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.67, 0.67, 0.67]}}})


# ------------------------------------------------------------------- convertisseurs

def converter(name, kind):
    """Bac entre deux plaques ; dessus : bobines (coil) ou cellules rouges (cell)."""
    def plate(z0, z1, outer, texture, inner):
        lo, hi = (0, 0, z0), (16, 16, z1)
        return box(lo, hi, {
            outer: region(outer, lo, hi, 0, 0, texture, outer),
            inner: region(inner, lo, hi, 0, 0, "#inner"),
            "up": region("up", lo, hi, 0, 0, "#bed", "up"),
            "down": region("down", lo, hi, 0, 0, "#bed", "down"),
            "west": face("west", lo, hi, lambda x, y, z: (z, 16 - y), "#side", "west"),
            "east": face("east", lo, hi, lambda x, y, z: (z, 16 - y), "#side", "east"),
        })

    lo, hi = (0, 0, 3), (16, 11, 13)
    bed = box(lo, hi, {
        "up": region("up", lo, hi, 0, 3, "#bed"),
        "down": region("down", lo, hi, 0, 3, "#bed", "down"),
        # u = z des deux côtés : les chevrons pointent toujours vers l'avant.
        "west": face("west", lo, hi, lambda x, y, z: (z, 16 - y), "#side", "west"),
        "east": face("east", lo, hi, lambda x, y, z: (z, 16 - y), "#side", "east"),
    })
    elements = [plate(0, 3, "north", "#front", "south"), plate(13, 16, "south", "#back", "north"), bed]

    if kind == "coil":
        core_lo, core_hi = (2, 11, 5), (14, 14, 11)
        elements.append(box(core_lo, core_hi, {
            "up": region("up", core_lo, core_hi, 4, 4, "#part"),
            **{d: region(d, core_lo, core_hi, 4, 4, "#part") for d in ("north", "south", "east", "west")}}))
        for x0 in (3, 9):
            coil_lo, coil_hi = (x0, 11, 4), (x0 + 4, 15, 12)
            elements.append(box(coil_lo, coil_hi, {
                "up": region("up", coil_lo, coil_hi, 0, 0, "#part"),
                **{d: region(d, coil_lo, coil_hi, 0, 8, "#part") for d in ("north", "south")},
                **{d: region(d, coil_lo, coil_hi, 4, 0, "#part") for d in ("east", "west")}}))
    else:
        for x0 in (2, 6.5, 11):
            cell_lo, cell_hi = (x0, 11, 4), (x0 + 3, 15, 12)
            elements.append(box(cell_lo, cell_hi, {
                "up": region("up", cell_lo, cell_hi, 0, 0, "#part"),
                "west": face("west", cell_lo, cell_hi, lambda x, y, z: (3 + 15 - y, z - 4), "#part"),
                "east": face("east", cell_lo, cell_hi, lambda x, y, z: (3 + 15 - y, z - 4), "#part"),
                **{d: region(d, cell_lo, cell_hi, 8, 0, "#part") for d in ("north", "south")}}))

    block_model(name, textures={
        "particle": tex(f"{name}_side"), "front": tex(f"{name}_front"), "back": tex(f"{name}_back"),
        "side": tex(f"{name}_side"), "bed": tex(f"{name}_bed"), "inner": tex(f"{name}_inner"),
        "part": tex(f"{name}_{kind}")}, elements=elements)
    facing_block(name)


def facing_block(name):
    write(f"blockstates/{name}", {"variants": {
        f"facing={facing}": {"model": tex(name), **({"y": angle} if angle else {})}
        for facing, angle in FACING_ROTATION.items()}})
    write(f"models/item/{name}", {"parent": tex(name)})


# -------------------------------------------------------------------------- dynamo

def hand_crank_dynamo():
    name = "hand_crank_dynamo"
    block_model(name, loader="neoforge:obj", model=f"{MOD}:models/block/{name}.obj", flip_v=True,
                textures={"particle": tex(name), "dynamo": tex(name)})
    facing_block(name)


# --------------------------------------------------------------------------- items

def flat_items():
    for name in ("copper_wire", "resistor", "battery"):
        write(f"models/item/{name}", {"parent": "minecraft:item/generated",
                                      "textures": {"layer0": f"{MOD}:item/{name}"}})
    # Le multimètre est un outil : il se tient en main comme tel.
    write("models/item/multimeter", {"parent": "minecraft:item/handheld",
                                     "textures": {"layer0": f"{MOD}:item/multimeter"}})


if __name__ == "__main__":
    copper_cable()
    lamp()
    converter("fe_to_grid_converter", "coil")
    converter("grid_to_fe_converter", "cell")
    hand_crank_dynamo()
    flat_items()
