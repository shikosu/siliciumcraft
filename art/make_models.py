"""Modèles JSON, blockstates et modèles d'items (phases 1 et 2).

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


# ------------------------------------------------------------- blocs de la phase 2

SIDES = ("north", "south", "east", "west")


def patch(lo, hi, texture, side=(0, 0), skip=(), cull=(), per=None, **extra):
    """Pavé dont chaque face lit la texture à partir d'un coin donné.

    side : coin (u, v) commun à toutes les faces ; per : exceptions par face,
    {direction: (u, v)} ou {direction: (u, v, texture)} ; skip : faces cachées ;
    cull : faces posées sur le bord du bloc.
    """
    faces = {}
    for direction in ALL_FACES:
        if direction in skip:
            continue
        spot = (per or {}).get(direction, side)
        faces[direction] = region(direction, lo, hi, spot[0], spot[1],
                                  spot[2] if len(spot) > 2 else texture,
                                  direction if direction in cull else None)
    return box(lo, hi, faces, **extra)


def bench_frame():
    """Meuble commun aux établis : plateau, quatre pieds, tiroir et tablette."""
    elements = [patch((0, 9, 0), (16, 11, 16), "#side", (0, 0), cull=("north", "south", "east", "west"),
                      per={"up": (0, 0, "#top"), "down": (0, 0, "#top")})]
    for x in (1, 13):
        for z in (1, 13):
            elements.append(patch((x, 0, z), (x + 2, 9, z + 2), "#side", (10, 2), skip=("up",), cull=("down",),
                                  per={"down": (12, 2)}))
    elements.append(patch((3, 6, 1.5), (13, 9, 13), "#side", (0, 2), skip=("up",),
                          per={"down": (0, 0, "#top"), "east": (0, 2), "west": (0, 2), "south": (0, 2)}))
    elements.append(patch((3, 2, 2), (13, 3, 14), "#side", (0, 6),
                          per={"up": (0, 0, "#top"), "down": (0, 0, "#top"), "east": (0, 0), "west": (0, 0)}))
    return elements


def electronic_workbench():
    name = "electronic_workbench"
    part = "#parts"

    # Meuble commun, puis le dosseret.
    elements = bench_frame()
    elements.append(patch((0, 11, 15), (16, 14, 16), "#side", (0, 11), skip=("down",),
                          cull=("south", "east", "west"), per={"up": (0, 0), "east": (12, 2), "west": (12, 2)}))

    # Plaque d'essai, devant à gauche (les x élevés sont à gauche vu de face).
    elements.append(patch((7.5, 11, 1.5), (15.5, 12, 7.5), part, (0, 6), skip=("down",), per={"up": (0, 0)}))
    for lo, hi, top, side in (((11, 12, 3.5), (14, 13, 5.5), (8, 0), (8, 2)),      # circuit intégré
                              ((8.5, 12, 2.5), (10.5, 14, 4.5), (3, 7), (3, 9)),   # DEL rouge
                              ((8.5, 12, 5.5), (11.5, 13, 6.5), (0, 7), (0, 8))):  # résistance
        elements.append(patch(lo, hi, part, side, skip=("down",), per={"up": top}))

    # Bobine d'étain, devant à droite : deux flasques et le fil entre elles.
    for y in (11, 13):
        elements.append(patch((1.5, y, 2), (5.5, y + 1, 6), part, (12, 0), skip=("down",) if y == 11 else ()))
    elements.append(patch((2, 12, 2.5), (5, 13, 5.5), part, (12, 4), skip=("up", "down")))

    # Support du fer, derrière à droite, puis le fer incliné qui y repose.
    elements.append(patch((1.5, 11, 9.5), (5.5, 12, 13.5), part, (12, 8), skip=("down",)))
    elements.append(patch((3, 12, 10), (4.5, 12.5, 13), part, (8, 8), skip=("down",)))
    tilt = {"rotation": {"origin": [3, 12.3, 11.5], "axis": "z", "angle": 22.5}}
    elements.append(patch((1, 11.8, 11), (3, 12.8, 12), part, (12, 8), skip=("east",), **tilt))  # panne
    elements.append(patch((3, 11.55, 10.75), (4.5, 13.05, 12.25), part, (8, 8), **tilt))        # virole
    elements.append(patch((4.5, 11.3, 10.5), (8.5, 13.3, 12.5), part, (0, 11), **tilt,
                          per={"west": (5, 11), "east": (5, 11)}))                              # manche

    # Lampe d'établi, derrière à gauche : socle, tige, bras, abat-jour et ampoule.
    elements.append(patch((12, 11, 11.5), (15, 12, 14.5), part, (8, 8), skip=("down",)))
    elements.append(patch((13, 12, 12.5), (14, 15, 13.5), part, (12, 8), skip=("down", "up")))
    elements.append(patch((13, 15, 10), (14, 16, 13.5), part, (12, 8), cull=("up",)))
    elements.append(patch((11, 14, 8), (16, 15, 12), part, (8, 13), per={"up": (8, 12), "down": (8, 12)}))
    elements.append(patch((12, 15, 9), (15, 15.75, 11), part, (8, 12), skip=("down",)))
    elements.append(patch((12, 13.25, 9), (15, 14, 11), part, (0, 13), skip=("up",), shade=False,
                          neoforge_data={"block_light": 13, "sky_light": 13}))

    block_model(name, textures={
        "particle": tex(f"{name}_top"), "top": tex(f"{name}_top"), "side": tex(f"{name}_side"),
        "parts": tex(f"{name}_parts")}, elements=elements)
    facing_block(name)


def logic_workbench():
    name = "logic_workbench"
    part = "#parts"
    lit = {"shade": False, "neoforge_data": {"block_light": 12, "sky_light": 12}}
    elements = bench_frame()

    # Panneau arrière : la porte ET entre deux montants de bois.
    elements.append(patch((2, 11, 14), (14, 16, 16), "#side", (0, 11), skip=("down",), cull=("south", "up"),
                          per={"north": (0, 0, part), "up": (0, 0, "#top")}))
    for x in (0, 14):
        elements.append(patch((x, 11, 13.5), (x + 2, 16, 16), "#side", (0, 11), skip=("down",),
                              cull=("south", "up", "west" if x == 0 else "east"), per={"up": (12, 2)}))

    # Platine verte, mince et basse pour ne pas masquer la porte du panneau.
    elements.append(patch((1, 11, 1), (15, 11.5, 13), "#board", (0, 12), skip=("down",), per={"up": (0, 0)}))
    # Les x élevés sont à gauche vu de face.
    columns = (11.5, 8.5, 5.5, 2.5)
    # Rangée de DEL au fond : la sortie, 1 0 1 1.
    for x, on in zip(columns, (True, False, True, True)):
        u = 5 if on else 7
        elements.append(patch((x, 11.5, 9), (x + 2, 12.25, 11), part, (u, 7), skip=("down",),
                              per={"up": (u, 5)}, **(lit if on else {})))
    # Deux circuits DIP au milieu.
    for x in (2.5, 8.5):
        elements.append(patch((x, 11.5, 5), (x + 5, 12.25, 8), part, (0, 8), skip=("down",), per={"up": (0, 5)}))
    # Rangée d'interrupteurs devant : levier poussé au fond (1) ou tiré (0).
    for x, on in zip(columns, (True, True, False, True)):
        elements.append(patch((x, 11.5, 1.5), (x + 2, 12, 4.5), part, (9, 8), skip=("down",), per={"up": (9, 5)}))
        z = 3 if on else 1.5
        elements.append(patch((x + 0.5, 12, z), (x + 1.5, 13, z + 1.5), part, (11, 5), skip=("down",)))

    block_model(name, textures={
        "particle": tex("electronic_workbench_top"), "top": tex("electronic_workbench_top"),
        "side": tex("electronic_workbench_side"), "board": tex(f"{name}_board"), "parts": tex(f"{name}_parts")},
        elements=elements)
    facing_block(name)


def test_bench():
    name = "test_bench"
    part = "#parts"

    def screen_area(u0, v0, u1, v1):
        """Rectangle de la façade (colonnes u, lignes v) → bornes (x, y) du bloc."""
        return (16 - u1, 16 - v1), (16 - u0, 16 - v0)

    def on_front(u0, v0, u1, v1, z0, texture, spot, z1=1, **extra):
        (x0, y0), (x1, y1) = screen_area(u0, v0, u1, v1)
        return patch((x0, y0, z0), (x1, y1, z1), texture, spot, skip=("south",), **extra)

    # Coffret en tôle peinte.
    elements = [patch((0, 1, 1), (16, 15, 16), "#side", (0, 1), cull=("south", "east", "west"),
                      per={"north": (0, 1, "#front"), "south": (0, 1, "#back"),
                           "up": (0, 0, "#top"), "down": (0, 0, "#top")})]
    for x in (1, 13):
        for z in (2, 13):
            elements.append(patch((x, 0, z), (x + 2, 1, z + 2), part, (0, 8), skip=("up",), cull=("down",)))
    elements.append(patch((3, 15, 7), (13, 16, 10), part, (0, 6), cull=("up",), skip=("down",),
                          per={"east": (0, 6), "west": (0, 6)}))

    # Lunette ronde du tube : douze petits pavés en saillie (origine en u = 1, v = 2).
    ring = [(3, 0, 8, 1), (3, 10, 8, 11), (0, 3, 1, 8), (10, 3, 11, 8),
            (1, 1, 3, 2), (8, 1, 10, 2), (1, 9, 3, 10), (8, 9, 10, 10),
            (1, 2, 2, 3), (9, 2, 10, 3), (1, 8, 2, 9), (9, 8, 10, 9)]
    for u0, v0, u1, v1 in ring:
        elements.append(on_front(u0 + 1, v0 + 2, u1 + 1, v1 + 2, 0, part, (0, 0)))

    # Écran : cinq bandes jointives qui dessinent un disque, légèrement lumineuses.
    for u0, v0, u1, v1 in ((2, 1, 9, 2), (2, 9, 9, 10), (1, 3, 2, 8), (9, 3, 10, 8), (2, 2, 9, 9)):
        if (u0, v0) == (2, 1) or (u0, v0) == (2, 9):
            u0, u1 = 3, 8
        lo, hi = screen_area(u0 + 1, v0 + 2, u1 + 1, v1 + 2)
        elements.append(box((*lo, 0.9), (*hi, 1), {"north": region(
            "north", (*lo, 0.9), (*hi, 1), u0 - 1, v0 - 1, "#screen")},
            shade=False, neoforge_data={"block_light": 11, "sky_light": 11}))

    # Quatre boutons à droite.
    for v in (2, 5, 8, 11):
        elements.append(on_front(13, v, 15, v + 2, 0, part, (8, 0), per={"north": (6, 0)}))
    # En bas : deux bornes bananes et le voyant.
    elements.append(on_front(2, 13, 4, 15, 0, part, (10, 2), per={"north": (10, 0)}))
    elements.append(on_front(5, 13, 7, 15, 0, part, (12, 2), per={"north": (12, 0)}))
    elements.append(on_front(9, 13, 11, 15, 0.5, part, (14, 0), shade=False,
                             neoforge_data={"block_light": 12, "sky_light": 12}))

    block_model(name, textures={
        "particle": tex(f"{name}_side"), "front": tex(f"{name}_front"), "side": tex(f"{name}_side"),
        "back": tex(f"{name}_back"), "top": tex(f"{name}_top"), "screen": tex(f"{name}_screen"),
        "parts": tex(f"{name}_parts")}, elements=elements)
    facing_block(name)


# ------------------------------------------------------- phase 4 : carte (PCB)

GLOWING = {"shade": False, "neoforge_data": {"block_light": 13, "sky_light": 13}}


def lit_block(name, textures, elements_of, render_type=None):
    """Bloc orientable à propriété « lit » : deux modèles, huit variantes."""
    for model, lit in ((name, False), (f"{name}_lit", True)):
        elements = elements_of(lit)
        used = {f["texture"][1:] for e in elements for f in e["faces"].values()}
        block_model(model, **({"render_type": render_type} if render_type else {}),
                    textures={k: tex(v) for k, v in textures(lit).items() if k in used or k == "particle"},
                    elements=elements)
    write(f"blockstates/{name}", {"variants": {
        f"facing={facing},lit={'true' if lit else 'false'}":
            {"model": tex(f"{name}_lit" if lit else name), **({"y": angle} if angle else {})}
        for facing, angle in FACING_ROTATION.items() for lit in (False, True)}})
    write(f"models/item/{name}", {"parent": tex(name)})


def pcb():
    part = "#parts"

    def elements(lit):
        # Stratifié ; son chant est la première ligne de l'atlas.
        board = patch((0, 0, 0), (16, 1, 16), part, (0, 0), skip=("up", "down"), cull=SIDES)
        board["faces"]["up"] = region("up", (0, 0, 0), (16, 1, 16), 0, 0, "#board")
        board["faces"]["down"] = region("down", (0, 0, 0), (16, 1, 16), 0, 0, "#board", "down")
        result = [board]

        def add(lo, hi, side, top, **extra):
            result.append(patch(lo, hi, part, side, skip=("down",), per={"up": top}, **extra))

        # Contacts dorés au milieu de l'avant et des deux côtés.
        for k in (5, 7, 10):
            add((k, 1, 0), (k + 1, 1.5, 2), (10, 12), (10, 12))
            add((0, 1, k), (2, 1.5, k + 1), (10, 12), (10, 12))
            add((14, 1, k), (16, 1.5, k + 1), (10, 12), (10, 12))
        # Bornier d'alimentation à l'arrière : rouge puis noir.
        add((4.5, 1, 13), (8, 3, 16), (4, 10), (4, 7))
        add((8, 1, 13), (11.5, 3, 16), (8, 10), (8, 7))
        # Connecteur vertical central et ses quatre broches (seul point à 6 px).
        add((5.5, 1, 6), (10.5, 4, 10), (5, 12), (0, 12))
        for x in (6.5, 8.75):
            for z in (6.75, 8.5):
                add((x, 4, z), (x + 0.75, 6, z + 0.75), (10, 12), (10, 12))
        # Deux circuits DIP en long et un en large.
        for lo, hi in (((11, 1, 2.5), (13.5, 2.5, 8.5)), ((2.5, 1, 7), (5, 2.5, 13))):
            result.append(patch(lo, hi, part, (3, 3), skip=("down",),
                                per={"up": (0, 1), "west": (3, 1), "east": (3, 1)}))
        add((6, 1, 2), (10, 2.5, 4), (3, 1), (9, 1))
        # Condensateurs et résistances.
        for x, z, h in ((2.5, 2.5, 3.5), (11.5, 10.5, 3.5), (5.5, 11, 3)):
            add((x, 1, z), (x + 2, h, z + 2), (2, 7), (0, 7))
        for x, z in ((2.5, 5), (11.5, 9)):
            add((x, 1, z), (x + 2.5, 1.5, z + 1), (12, 7), (12, 7))
        # Voyant : à l'avant, à gauche vu de face.
        u = 14 if lit else 12
        add((13, 1, 1), (15, 2.5, 3), (u, 9), (u, 9), **(GLOWING if lit else {}))
        return result

    lit_block("pcb", lambda lit: {"particle": "pcb_board", "board": "pcb_board", "parts": "pcb_parts"}, elements)


# ---------------------------------------------------------- phase 4 : machines

def solid(lo, hi, material, skip=("down",), **extra):
    """Pavé d'une seule matière, lue depuis le coin haut gauche."""
    return patch(lo, hi, f"#{material}", skip=skip, **extra)


def lamp_box(lo, hi, lit, on="lamp_on", off="lamp_off", skip=()):
    return solid(lo, hi, on if lit else off, skip=skip, **(GLOWING if lit else {}))


def casing(lit):
    """Meuble commun : socle (z = 1 à 16), coffret arrière à prise, voyant et boutons."""
    lo, hi = (0, 0, 1), (16, 6, 16)
    base = patch(lo, hi, "#side", (0, 10), cull=("east", "west", "south", "down"),
                 per={"north": (0, 10, "#front"), "up": (0, 0, "#top"), "down": (0, 0, "#top")})
    # Le dos se lit à sa place dans la texture (u = x, v = 16 − y) : prise continue.
    base["faces"]["south"] = region("south", lo, hi, 0, 10, "#back", "south")
    lo, hi = (3, 6, 13), (13, 14, 16)
    cabinet = patch(lo, hi, "#side", (3, 2), skip=("down",), cull=("south",), per={"up": (0, 0, "#top")})
    cabinet["faces"]["south"] = region("south", lo, hi, 3, 2, "#back", "south")
    return [base, cabinet,
            lamp_box((12, 2, 0), (14, 4, 1), lit, skip=("south",)),          # voyant (à gauche vu de face)
            solid((4, 2.5, 0.5), (5.5, 4, 1), "red", skip=("south",)),
            solid((1.5, 2.5, 0.5), (3, 4, 1), "black", skip=("south",))]


MACHINE_TEXTURES = {
    "particle": "machine_side", "side": "machine_side", "front": "machine_front", "top": "machine_top",
    "back": "machine_back", **{m: f"machine_{m}" for m in (
        "steel", "iron", "black", "brass", "red", "copper", "lamp_off", "lamp_on", "heat", "uv_off", "uv_on")},
}


def machine(name, body, extra=lambda lit: {}):
    lit_block(name, lambda lit: {**MACHINE_TEXTURES, **extra(lit)}, lambda lit: casing(lit) + body(lit))


def laminating_press():
    def body(lit):
        # Plateau bas, stratifié, plateau haut (abaissé en marche) et vérin.
        top = 9 if lit else 11
        result = [solid((2, 6, 2), (14, 8, 12), "iron"),
                  solid((3, 8, 3), (13, 9, 11), "copper"),
                  solid((2, top, 2), (14, top + 2, 12), "iron", skip=()),
                  solid((6.5, top + 2, 6.5), (9.5, 14, 9.5), "steel", skip=("down", "up")),
                  solid((5.5, top + 2, 5.5), (10.5, top + 2.5, 10.5), "brass")]
        # Résistances chauffantes : un jonc autour de chaque plateau.
        for y in (6.75, top + 0.75):
            result.append(lamp_box((1.75, y, 1.75), (14.25, y + 0.5, 12.25), lit, "heat", "black"))
        # Colonnes, traverse haute et volant de réglage.
        for x in (0, 14):
            result.append(solid((x, 6, 6.5), (x + 2, 14, 9.5), "steel", skip=("down", "up")))
        result.append(solid((0, 14, 5.5), (16, 16, 10.5), "red", skip=(), cull=("up", "east", "west")))
        return result

    machine("laminating_press", body)


def etching_station():
    def body(lit):
        liquid = "#liquid"
        front = patch((1, 6, 2), (15, 11, 3), "#steel", per={"north": (0, 0, "#tank")}, skip=("down",))
        result = [front,
                  solid((1, 6, 10), (15, 11, 11), "steel"),
                  solid((1, 6, 3), (2, 11, 10), "steel", skip=("down", "north", "south")),
                  solid((14, 6, 3), (15, 11, 10), "steel", skip=("down", "north", "south")),
                  box((2, 6, 3), (14, 9.5, 10), {"up": region("up", (2, 6, 3), (14, 9.5, 10), 0, 0, liquid)}),
                  # Carte plongée dans le bain, tenue par une pince.
                  solid((5, 9.5, 6), (11, 12, 6.75), "copper"),
                  solid((7, 12, 5.75), (9, 12.75, 7), "black", skip=())]
        # Tube UV sous son réflecteur, porté par deux montants à l'arrière.
        for x in (0.5, 14):
            result.append(solid((x, 6, 11), (x + 1.5, 15, 12.5), "iron", skip=("down",)))
            result.append(solid((x, 13, 7), (x + 1.5, 15, 11), "black", skip=("south",)))
        result.append(solid((2, 14.5, 6.5), (14, 15.5, 12.5), "steel", skip=()))
        result.append(lamp_box((2, 13, 7.5), (14, 14.5, 9.5), lit, "uv_on", "uv_off", skip=("east", "west", "up")))
        return result

    machine("etching_station", body,
            lambda lit: {"liquid": "etching_station_liquid_on" if lit else "etching_station_liquid",
                         "tank": "etching_station_tank"})


def cnc_drill():
    def body(lit):
        drop = 1.5 if lit else 0
        # Table rainurée, carte et ses deux brides.
        result = [solid((2, 6, 2), (14, 6.75, 12), "iron"),
                  patch((3, 6.75, 3), (13, 7.25, 11), "#board", skip=("down",))]
        for x in (2.25, 12.25):
            result.append(solid((x, 7.25, 6), (x + 1.5, 7.75, 8), "brass"))
        # Portique : deux montants, traverse et vis d'entraînement.
        for x in (0, 14):
            result.append(solid((x, 6, 8), (x + 2, 12, 11), "steel", skip=("down", "up")))
        result.append(solid((0, 12, 8), (16, 15, 11), "steel", skip=(), cull=("east", "west")))
        result.append(solid((2, 13, 7.5), (14, 14, 8), "brass", skip=("south",)))
        # Chariot, moteur de broche, mandrin et foret (descendus en marche).
        result.append(solid((5.5, 11.5, 6.5), (10.5, 15.5, 8), "black", skip=("south",)))
        result.append(solid((6, 10.5 - drop, 3.5), (10, 14.5 - drop, 6.5), "red", skip=()))
        result.append(solid((6.5, 14.5 - drop, 4), (9.5, 15.5 - drop, 6), "black"))
        result.append(lamp_box((6.75, 9.75 - drop, 4), (9.25, 10.5 - drop, 6), lit, "lamp_on", "steel", skip=("up",)))
        result.append(solid((7.5, 8.75 - drop, 4.5), (8.5, 9.75 - drop, 5.5), "iron", skip=("up",)))
        result.append(solid((7.75, 7.75 - drop, 4.75), (8.25, 8.75 - drop, 5.25), "steel", skip=("up",)))
        return result

    machine("cnc_drill", body, lambda lit: {"board": "cnc_drill_board"})


def soldering_station():
    def body(lit):
        # Tapis antistatique.
        result = [patch((0.5, 6, 1.5), (15.5, 6.5, 12.5), "#mat", skip=("down",))]
        # Station de température : à gauche vu de face.
        result.append(patch((9, 6.5, 8), (15, 12.5, 13), "#iron", skip=("down",),
                            per={"north": (0, 0, "#panel"), "up": (0, 0, "#black")}))
        # Bobine d'étain à axe horizontal, basse pour dégager l'écran : flasques et fil.
        for x in (10, 13.5):
            result.append(solid((x, 6.5, 2), (x + 1, 9.5, 5), "black"))
        result.append(patch((11, 7, 2.5), (13.5, 9, 4.5), "#wire", skip=("east", "west")))
        # Support du fer et éponge métallique : à droite.
        result.append(solid((1.5, 6.5, 3), (6, 7.5, 8), "iron"))
        result.append(solid((3.5, 7.5, 4.25), (4.5, 9, 6.75), "brass"))
        result.append(solid((2, 6.5, 9), (6, 8, 12), "black"))
        result.append(solid((2.5, 8, 9.5), (5.5, 8.5, 11.5), "brass"))
        # Fer incliné : panne (rougie en marche), virole, manche.
        tilt = {"rotation": {"origin": [4, 9.5, 5.5], "axis": "z", "angle": 22.5}}
        tip = lamp_box((0.75, 9.25, 5), (2.75, 10.25, 6), lit, "heat", "steel", skip=("east",))
        tip["rotation"] = tilt["rotation"]
        result.append(tip)
        result.append(solid((2.75, 9, 4.75), (4.75, 10.5, 6.25), "steel", skip=(), **tilt))
        result.append(solid((4.75, 8.75, 4.5), (6.25, 11, 6.5), "black", skip=(), **tilt))
        result.append(solid((6.25, 8.75, 4.5), (8.75, 11, 6.5), "red", skip=("west",), **tilt))
        return result

    machine("soldering_station", body,
            lambda lit: {"mat": "soldering_station_mat", "wire": "soldering_station_wire",
                         "panel": "soldering_station_panel_on" if lit else "soldering_station_panel"})


# ------------------------------------------------------ phase 4 : câbles de bus

CABLE_WIDTHS = {"signal_cable": 4, "bus_cable_8": 6, "bus_cable_16": 8, "bus_cable_32": 10}


def bus_cable(name, width):
    """Multipart calqué sur le câble de cuivre : bras, tronçon droit, manchon."""
    low, high = (16 - width) / 2, (16 + width) / 2
    textures = {"particle": tex(name), "cable": tex(name), "joint": tex(f"{name}_joint"),
                "end": tex(f"{name}_end")}

    def strands(z0, z1):
        lo, hi = (low, low, z0), (high, high, z1)
        # v traverse la nappe ; son profil est symétrique, le sens est donc indifférent.
        return {
            "up": face("up", lo, hi, lambda x, y, z: (z, x - low), "#cable"),
            "down": face("down", lo, hi, lambda x, y, z: (z, high - x), "#cable"),
            "east": face("east", lo, hi, lambda x, y, z: (z, high - y), "#cable"),
            "west": face("west", lo, hi, lambda x, y, z: (16 - z, high - y), "#cable"),
        }

    def section(direction, z0, z1, cull=None):
        return region(direction, (low, low, z0), (high, high, z1), 0, 0, "#end", cull)

    arm = box((low, low, 0), (high, high, low), {"north": section("north", 0, low, "north"), **strands(0, low)})
    straight = box((low, low, low), (high, high, high), strands(low, high))
    lo, hi = (low - 0.5,) * 3, (high + 0.5,) * 3
    joint = box(lo, hi, {d: region(d, lo, hi, 0, 0, "#joint") for d in ALL_FACES})
    block_model(f"{name}_arm", textures=textures, elements=[arm])
    block_model(f"{name}_straight", textures=textures, elements=[straight])
    block_model(f"{name}_joint", textures=textures, elements=[joint])
    whole = box((low, low, 0), (high, high, 16), {
        "north": section("north", 0, 16), "south": section("south", 0, 16), **strands(0, 16)})
    # Les nappes larges sont réduites pour tenir dans la case d'inventaire.
    scale = {4: 0.85, 6: 0.8, 8: 0.7, 10: 0.625}[width]
    block_model(f"{name}_inventory", textures=textures, elements=[whole, joint], display={
        "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [scale] * 3},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.35, 0.35, 0.35]},
        "fixed": {"rotation": [0, 90, 0], "translation": [0, 0, 0], "scale": [0.75, 0.75, 0.75]},
    })

    sides = ("north", "east", "south", "west", "up", "down")
    axes = (({"north", "south"}, {}), ({"east", "west"}, {"y": 90}), ({"up", "down"}, {"x": 90}))
    parts, not_straight = [], []
    for pair, rotation in axes:
        parts.append({"when": {s: "true" if s in pair else "false" for s in sides},
                      "apply": {"model": tex(f"{name}_straight"), **rotation}})
        not_straight.append({"OR": [{s: "false"} for s in sides if s in pair]
                             + [{s: "true"} for s in sides if s not in pair]})
    parts.append({"when": {"AND": not_straight}, "apply": {"model": tex(f"{name}_joint")}})
    for side, rotation in (("north", {}), ("east", {"y": 90}), ("south", {"y": 180}), ("west", {"y": 270}),
                           ("up", {"x": 270}), ("down", {"x": 90})):
        parts.append({"when": {side: "true"}, "apply": {"model": tex(f"{name}_arm"), **rotation}})
    write(f"blockstates/{name}", {"multipart": parts})
    write(f"models/item/{name}", {"parent": tex(f"{name}_inventory")})


# --------------------------------------------------------------------------- items

def flat_items():
    for name in ("copper_wire", "resistor", "battery", "schematic_plan", "logic_plan", "invention_sheet",
                 "capacitor", "inductor", "switch", "diode", "npn", "pnp", "nmos", "pmos",
                 "laminate", "copper_clad", "etched_board", "drilled_board"):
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
    electronic_workbench()
    logic_workbench()
    test_bench()
    pcb()
    laminating_press()
    etching_station()
    cnc_drill()
    soldering_station()
    for cable, width in CABLE_WIDTHS.items():
        bus_cable(cable, width)
    flat_items()
