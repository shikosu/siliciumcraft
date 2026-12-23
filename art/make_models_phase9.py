"""Modèles de la phase 9 (industrie) : convoyeur, aiguillage, moteur, capteur
optique, bras robotisé et ses pièces mobiles, modèles d'items.

Usage : python3 art/make_models_phase9.py
Mêmes conventions que make_models.py : pixels, façade au nord ; vu de face, les
x élevés sont à gauche. La surface de transport du convoyeur est à y = 12.

Pivots des pièces du bras (le code les tourne autour) :
  tourelle  axe vertical x = 8, z = 8 ; porte l'axe d'épaule (8, 14, 8), parallèle à X ;
  lower     épaule (8, 0, 8), coude (8, 26, 8) ;
  upper     coude (8, 0, 8), poignet (8, 26, 8) ;
  tool      poignet (8, 16, 8), la pièce tenue est juste sous y = 8.
"""
from make_models import (FACING_ROTATION, block_model, box, lamp_box, lit_block, patch, region, solid, tex, write)
from make_models_phase5 import cylinder


def used_textures(textures, elements):
    """Textures réellement citées par les éléments, plus celle des particules."""
    used = {f["texture"][1:] for e in elements for f in e["faces"].values()} | {"particle"}
    return {key: tex(value) for key, value in textures.items() if key in used}


def model(name, textures, elements, **extra):
    block_model(name, textures=used_textures(textures, elements), elements=elements, **extra)


MATERIALS = {m: f"machine_{m}" for m in (
    "steel", "iron", "black", "brass", "red", "blue", "lamp_off", "lamp_on")}


# ---------------------------------------------------------------------- convoyeur

CONVEYOR_TEXTURES = {**MATERIALS, "particle": "machine_iron", "frame": "conveyor_frame",
                     "belt": "conveyor_belt", "rollers": "conveyor_rollers"}
SIDES = ("north", "south", "east", "west")


def legs():
    """Quatre pieds fins sur patins, et deux entretoises en travers."""
    result = []
    for x in (1, 13.5):
        for z in (1, 13.5):
            result.append(solid((x, 0.5, z), (x + 1.5, 9, z + 1.5), "steel", skip=("down", "up")))
            result.append(solid((x - 0.25, 0, z - 0.25), (x + 1.75, 0.5, z + 1.75), "black", skip=()))
    for z in (1.5, 14):
        result.append(solid((2.5, 3, z), (13.5, 4, z + 0.5), "iron", skip=("east", "west")))
    return result


def chassis(x0, x1, z0, z1):
    """Caisson sous la bande (y 9 à 11) : longerons boulonnés et rouleaux aux bouts."""
    lo, hi = (x0, 9, z0), (x1, 11, z1)
    faces = {d: region(d, lo, hi, 0, 0, "#frame") for d in ("east", "west")}
    faces.update({d: region(d, lo, hi, 0, 2, "#frame") for d in ("north", "south")})
    faces["down"] = region("down", lo, hi, 0, 0, "#iron")
    return box(lo, hi, faces)


def surface(texture, edges=None):
    """Couche de roulement y 11 à 12, face du dessus exactement à 12.

    edges : matière des deux lisières d'un pixel sous les rails ; sans elle la
    texture occupe toute la largeur.
    """
    result = []
    parts = ((0, 16, texture),) if edges is None else ((0, 1, edges), (1, 15, texture), (15, 16, edges))
    for x0, x1, top in parts:
        lo, hi = (x0, 11, 0), (x1, 12, 16)
        faces = {"up": region("up", lo, hi, x0, 0, f"#{top}")}
        for d in ("north", "south"):
            faces[d] = region(d, lo, hi, 0, 0, "#black")
        if x0 == 0:
            faces["west"] = region("west", lo, hi, 0, 0, "#black")
        if x1 == 16:
            faces["east"] = region("east", lo, hi, 0, 0, "#black")
        result.append(box(lo, hi, faces))
    return result


def rail(x0):
    """Rail latéral de 1 px, de y = 12 à 13,5."""
    lo, hi = (x0, 12, 0), (x0 + 1, 13.5, 16)
    faces = {d: region(d, lo, hi, 0, 4, "#frame") for d in ("east", "west")}
    faces.update({d: region(d, lo, hi, 0, 0, "#steel") for d in ("up", "north", "south")})
    return [box(lo, hi, faces)]


def conveyor():
    parts = {
        "conveyor_frame": legs() + [chassis(0, 16, 0, 16)],
        "conveyor_rail_left": rail(0),
        "conveyor_rail_right": rail(15),
        "conveyor_belt": surface("belt", "iron"),
        "conveyor_belt_running": surface("belt", "iron"),
        "conveyor_table": surface("rollers"),
    }
    for name, elements in parts.items():
        textures = dict(CONVEYOR_TEXTURES)
        if name == "conveyor_belt_running":
            textures["belt"] = "conveyor_belt_running"
        model(name, textures, elements)
    model("conveyor_inventory", CONVEYOR_TEXTURES,
          [e for n in ("conveyor_frame", "conveyor_rail_left", "conveyor_rail_right", "conveyor_belt")
           for e in parts[n]])

    multipart = []
    for facing, angle in FACING_ROTATION.items():
        def add(name, **when):
            multipart.append({"when": {"facing": facing, **when},
                              "apply": {"model": tex(name), **({"y": angle} if angle else {})}})

        add("conveyor_frame")
        add("conveyor_rail_left", left="false")
        add("conveyor_rail_right", right="false")
        add("conveyor_belt", left="false", right="false", running="false")
        add("conveyor_belt_running", left="false", right="false", running="true")
        multipart.append({"when": {"AND": [{"facing": facing}, {"OR": [{"left": "true"}, {"right": "true"}]}]},
                          "apply": {"model": tex("conveyor_table"), **({"y": angle} if angle else {})}})
    write("blockstates/conveyor", {"multipart": multipart})
    write("models/item/conveyor", {"parent": tex("conveyor_inventory")})


# ---------------------------------------------------------------------- aiguillage

def signal_plate(lo, hi, outer):
    """Plaque noire à huit broches ; `outer` : face qui porte les broches."""
    result = solid(lo, hi, "black", skip=())
    result["faces"][outer] = region(outer, lo, hi, 0, 0, "#socket")
    return result


def conveyor_sorter():
    # Châssis rentré d'un demi-pixel : les porte-étiquettes passent devant.
    elements = legs() + [chassis(0.5, 15.5, 0.5, 15.5)] + surface("top")
    # Porte-étiquettes 4×4 (y 7 à 11) des sorties nord, est et ouest.
    for lo, hi, outer in (((6, 7, 0), (10, 11, 0.5), "north"), ((15.5, 7, 6), (16, 11, 10), "east"),
                          ((0, 7, 6), (0.5, 11, 10), "west")):
        plate = solid(lo, hi, "iron", skip=("up",))
        plate["faces"][outer] = region(outer, lo, hi, 0, 0, "#plate")
        elements.append(plate)
    # Connecteur de signal : fût jusqu'au bas du bloc, où arrive le câble.
    elements.append(solid((6, 1, 6), (10, 9, 10), "black", skip=("up", "down")))
    elements.append(signal_plate((3.5, 0, 5), (12.5, 1, 11), "down"))
    model("conveyor_sorter", {**CONVEYOR_TEXTURES, "top": "conveyor_sorter_top",
                              "plate": "conveyor_filter_plate", "socket": "signal_socket"}, elements)
    write("blockstates/conveyor_sorter", {"variants": {
        f"facing={facing},running={running}":
            {"model": tex("conveyor_sorter"), **({"y": angle} if angle else {})}
        for facing, angle in FACING_ROTATION.items() for running in ("false", "true")}})
    write("models/item/conveyor_sorter", {"parent": tex("conveyor_sorter")})


# -------------------------------------------------------------------------- moteur

def port(lo, hi, v):
    """Morceau du coffret de prise, dos lu dans la texture commune des machines."""
    faces = {d: region(d, lo, hi, 0, 0, "#iron") for d in ("north", "east", "west", "up", "down")}
    faces["south"] = region("south", lo, hi, 3, v, "#back", "south")
    return box(lo, hi, faces)


def conveyor_motor():
    def elements(lit):
        # Semelle, berceaux et coffret de prise arrière (x 3..13, y 2..14).
        result = [solid((1, 0, 1), (15, 2, 13), "iron", skip=(), cull=("down",))]
        result.append(solid((5, 2, 9), (11, 4, 12), "black", skip=("down", "up")))
        result.append(port((3, 6, 13), (13, 14, 16), 2))
        result.append(port((3, 2, 13), (13, 6, 16), 10))
        # Réducteur carré à l'avant, couvercle boulonné.
        result.append(solid((3, 2, 2), (13, 13, 8), "iron"))
        result.append(solid((4, 4, 1.5), (12, 12, 2), "steel", skip=("south",)))
        # Moteur à ailettes derrière le réducteur.
        result += cylinder("z", 8, 8, 8, 13, 8, "blue", skip=("north", "south"))
        for z in (8.75, 10.25, 11.75):
            # Ailette octogonale en trois bandes, sans plan commun avec le corps.
            for x0, x1, y0, y1 in ((5.5, 10.5, 3.25, 4.5), (3.5, 12.5, 4.5, 11.5), (5.5, 10.5, 11.5, 12.75)):
                result.append(solid((x0, y0, z), (x1, y1, z + 0.5), "blue", skip=()))
        # Arbre et pignon à huit dents, au ras de la face avant (y 6 à 10).
        result.append(solid((7.25, 7.25, 0.75), (8.75, 8.75, 1.5), "steel", skip=("north", "south")))
        result += cylinder("z", 8, 8, 0, 0.75, 4, "brass")
        for x, y, w, h in ((7.5, 10, 1, 0.5), (7.5, 5.5, 1, 0.5), (5.5, 7.5, 0.5, 1), (10, 7.5, 0.5, 1)):
            result.append(solid((x, y, 0), (x + w, y + h, 0.75), "brass", skip=()))
        # Ventilateurs sur les deux flancs du réducteur.
        for x0, outer, inner in ((2.5, "west", "east"), (13, "east", "west")):
            lo, hi = (x0, 5, 2), (x0 + 0.5, 11, 8)
            fan = solid(lo, hi, "black", skip=(inner,))
            fan["faces"][outer] = region(outer, lo, hi, 0, 0, "#fan")
            result.append(fan)
        # Voyant sur le couvercle et sur le dessus du réducteur.
        result.append(lamp_box((9.5, 10, 1), (11.5, 11.5, 1.5), lit, skip=("south",)))
        result.append(lamp_box((10, 13, 3), (12, 13.5, 5), lit, skip=("down",)))
        # Connecteur de signal au sommet, au centre du bloc.
        result.append(solid((6, 12, 6), (10, 15, 10), "black", skip=("down", "up")))
        result.append(signal_plate((3.5, 15, 5), (12.5, 16, 11), "up"))
        return result

    lit_block("conveyor_motor", lambda lit: {
        **MATERIALS, "particle": "machine_iron", "back": "machine_back", "socket": "signal_socket",
        "fan": "conveyor_motor_fan_on" if lit else "conveyor_motor_fan"}, elements)


# ------------------------------------------------------------------- capteur optique

def optical_sensor():
    def elements(lit):
        # Embase et pied.
        result = [solid((4.5, 0, 6), (11.5, 1.5, 13), "iron", skip=(), cull=("down",)),
                  solid((7, 1.5, 9), (9, 11, 11), "steel", skip=("down", "up")),
                  solid((6.5, 5, 8.5), (9.5, 6.5, 11.5), "black", skip=())]
        # Tête : boîtier jaune ceinturé de noir, face avant noire.
        result.append(solid((5, 11, 4.5), (11, 16 - 0.5, 8), "yellow", skip=()))
        result.append(solid((4.75, 10.75, 8), (11.25, 15.75, 9.5), "black", skip=()))
        result.append(solid((5, 11, 9.5), (11, 15.5, 12), "yellow", skip=("north",)))
        result.append(solid((5.5, 11.5, 4), (10.5, 15.5 - 0.25, 4.5), "black", skip=("south",)))
        # Lentille rouge (y 13 à 15) dans son canon.
        for lo, hi in (((6.5, 12.5, 3), (9.5, 13, 4)), ((6.5, 15, 3), (9.5, 15.5, 4)),
                       ((6.5, 13, 3), (7, 15, 4)), ((9, 13, 3), (9.5, 15, 4))):
            result.append(solid(lo, hi, "steel", skip=("south",)))
        glow = {"shade": False, "neoforge_data": {"block_light": 13, "sky_light": 13}} if lit else {}
        result.append(solid((7, 13, 3.5), (9, 15, 4), "lens", skip=("south", "up", "down", "east", "west"), **glow))
        # Voyant sur le dessus de la tête et presse-étoupe à l'arrière.
        result.append(lamp_box((7, 15.5, 5.5), (9, 16, 7), lit, skip=("down",)))
        result.append(solid((7, 12, 12), (9, 14, 13), "black", skip=("north",)))
        return result

    lit_block("optical_sensor", lambda lit: {
        **MATERIALS, "particle": "optical_sensor_yellow", "yellow": "optical_sensor_yellow",
        "lens": "optical_sensor_lens_on" if lit else "optical_sensor_lens"}, elements)


# ------------------------------------------------------------------- bras robotisé

ROBOT_TEXTURES = {**MATERIALS, "particle": "robot_orange", "orange": "robot_orange", "joint": "robot_joint",
                  "back": "machine_back", "socket": "signal_socket"}


def arm_base(lit):
    result = [solid((1, 0, 1), (15, 6, 15), "iron", skip=(), cull=("down",))]
    # Bandeau orange, boulons aux quatre coins et colonne ronde.
    result.append(solid((0.75, 4, 0.75), (15.25, 5, 1), "orange", skip=("south",)))
    for x in (2, 12.5):
        for z in (2, 12.5):
            result.append(solid((x, 6, z), (x + 1.5, 6.75, z + 1.5), "steel"))
    result += cylinder("y", 8, 8, 6, 8, 10, "black", skip=("down", "up"))
    result += cylinder("y", 8, 8, 8, 9, 10, "steel")
    # Voyant et plaque en façade.
    result.append(lamp_box((11, 1.5, 0.5), (13, 3.5, 1), lit, skip=("south",)))
    result.append(solid((3, 1.5, 0.75), (8, 3, 1), "black", skip=("south",)))
    # Prise d'énergie à l'arrière, centrée sur (8, 8).
    result.append(port((3, 6, 14), (13, 12, 16), 4))
    result.append(port((3, 4, 15), (13, 6, 16), 10))
    # Connecteurs de signal est et ouest, sur leur console.
    for x0, outer, stem in ((0, "west", (1, 3)), (15, "east", (13, 15))):
        result.append(signal_plate((x0, 5, 3.5), (x0 + 1, 11, 12.5), outer))
        result.append(solid((stem[0], 6, 6), (stem[1], 8.5, 10), "black", skip=("down",)))
    return result


def disc(y, z, x0, x1, diameter):
    """Disque d'articulation autour d'un axe parallèle à X, flasques boulonnées."""
    result = cylinder("x", y, z, x0, x1, diameter, "orange", skip=("east", "west"))
    # Les bouts : une seule matière « flasque » sur les tranches du cylindre.
    for element in cylinder("x", y, z, x0, x1, diameter, "joint"):
        for side in ("east", "west"):
            element["faces"][side]["uv"] = _flange_uv(element, side, y, z)
            next(e for e in result if e["from"] == element["from"])["faces"][side] = element["faces"][side]
    return result


def _flange_uv(element, side, y, z):
    """Zone 6×6 de la flasque lue en proportion du disque, quel que soit son diamètre."""
    lo, hi = element["from"], element["to"]
    radius = 3
    u = sorted(min(6, max(0, radius + (c - z))) for c in (lo[2], hi[2]))
    v = sorted(min(6, max(0, radius - (c - y))) for c in (lo[1], hi[1]))
    return [u[0], v[0], u[1], v[1]]


def turret():
    result = cylinder("y", 8, 8, 9, 11, 10, "orange")
    for x0, x1 in ((3.5, 5.5), (10.5, 12.5)):
        result.append(solid((x0, 11, 5), (x1, 15.5, 11), "orange", skip=("down",)))
        result.append(solid((x0, 15.5, 6), (x1, 16.5, 10), "orange", skip=("down",)))
    for x0, hidden in ((3, "east"), (12.5, "west")):
        result.append(solid((x0, 12.5, 6.5), (x0 + 0.5, 15.5, 9.5), "steel", skip=(hidden,)))
    # Moteur d'épaule à l'arrière de la fourche.
    result.append(solid((5.5, 11, 10), (10.5, 12.5, 11.5), "black", skip=("down",)))
    return result


def tall(lo, hi, material, skip=()):
    """Pavé de plus de 16 px de haut, coupé en deux tronçons pour rester dans la texture."""
    middle = (lo[1] + hi[1]) / 2
    return [solid(lo, (hi[0], middle, hi[2]), material, skip=(*skip, "up")),
            solid((lo[0], middle, lo[2]), hi, material, skip=(*skip, "down"))]


def lower_arm():
    result = disc(0, 8, 5.75, 10.25, 6)
    result += disc(26, 8, 5.75, 10.25, 6)
    result += tall((6.25, 2.5, 6), (9.75, 23.5, 10), "orange", skip=("down", "up"))
    # Gaine de câbles au dos et cartouche noire.
    result += tall((7, 4, 10), (9, 22, 10.75), "black", skip=("north",))
    result.append(solid((7, 9, 5.75), (9, 17, 6), "steel", skip=("south",)))
    return result


def upper_arm():
    # Moyeux plus larges que ceux des voisins : aucun flanc confondu en tournant.
    result = disc(0, 8, 5.25, 10.75, 4)
    result.append(solid((6.5, 1.5, 6.5), (9.5, 9, 9.5), "orange", skip=("down",)))
    result.append(solid((6.75, 9, 6.75), (9.25, 24.5, 9.25), "orange", skip=("down", "up")))
    result.append(solid((6.25, 6, 9.5), (9.75, 9, 10.75), "black", skip=("north",)))
    result.append(solid((7.5, 9, 9.25), (8.5, 23, 9.75), "black", skip=("north", "down")))
    result += disc(26, 8, 6, 10, 4)
    return result


def arm_tool():
    """Poignet en chape, bride, soufflet et ventouse : le dessous de la ventouse est à y = 8."""
    result = []
    for x0 in (5.5, 9.75):
        result.append(solid((x0, 13, 6.5), (x0 + 0.75, 17, 9.5), "orange", skip=()))
    result.append(solid((5.5, 11.5, 6), (10.5, 13, 10), "orange", skip=()))
    result += cylinder("y", 8, 8, 10.75, 11.5, 6, "steel", skip=("up",))
    result += cylinder("y", 8, 8, 9.75, 10.75, 4, "black", skip=("down", "up"))
    result += cylinder("y", 8, 8, 9, 9.75, 6, "steel")
    result += cylinder("y", 8, 8, 8, 9, 8, "black")
    return result


def inventory_arm():
    """Bras complet plié pour l'inventaire : bras incliné, avant-bras à l'horizontale."""
    lean = {"rotation": {"origin": [8, 14, 8], "axis": "x", "angle": 22.5}}
    result = arm_base(False) + turret()
    # Bras : de l'épaule (8, 14, 8), 14 px, penché vers l'arrière.
    lower = disc(14, 8, 5.75, 10.25, 6) + disc(28, 8, 5.75, 10.25, 6)
    lower.append(solid((6.25, 16.5, 6), (9.75, 25.5, 10), "orange", skip=("down", "up")))
    lower.append(solid((7, 17, 10), (9, 25, 10.75), "black", skip=("north",)))
    for element in lower:
        element.update(lean)
    result += lower
    # Coude : (8, 14 + 14·cos 22,5°, 8 + 14·sin 22,5°) ≈ (8, 26.93, 13.36).
    y, z = 26.93, 13.36
    result += [solid((5.25, y - 2, z - 2), (10.75, y + 2, z + 2), "joint", skip=())]
    result.append(solid((6.75, y - 1.25, 1.5), (9.25, y + 1.25, z - 2), "orange", skip=("north", "south")))
    result.append(solid((5.75, y - 1.75, 0), (10.25, y + 1.75, 3.5), "joint", skip=()))
    # Poignet, bride et ventouse à la verticale.
    result.append(solid((6.5, y - 4, 0.25), (9.5, y - 1.75, 3.25), "orange", skip=("up",)))
    result.append(solid((7, y - 5.5, 0.75), (9, y - 4, 2.75), "black", skip=("up", "down")))
    result.append(solid((5.5, y - 6.5, -0.75), (10.5, y - 5.5, 4.25), "black", skip=()))
    return result


def robotic_arm():
    lit_block("robotic_arm", lambda lit: ROBOT_TEXTURES, arm_base)
    for name, elements in (("turret", turret()), ("lower", lower_arm()), ("upper", upper_arm()),
                           ("tool", arm_tool())):
        model(f"robotic_arm_{name}", ROBOT_TEXTURES, elements)
    elements = inventory_arm()
    write("models/item/robotic_arm", {
        "parent": "minecraft:block/block",
        "textures": used_textures(ROBOT_TEXTURES, elements),
        "elements": elements,
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, -2.5, 0], "scale": [0.38] * 3},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.2] * 3},
            "fixed": {"rotation": [0, 90, 0], "translation": [0, -3, 0], "scale": [0.42] * 3},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1.5, 0], "scale": [0.28] * 3},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, -1, 0], "scale": [0.28] * 3},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, -1, 0], "scale": [0.28] * 3},
        }})


def main():
    for build in (conveyor, conveyor_sorter, conveyor_motor, optical_sensor, robotic_arm):
        build()
    write("models/item/teach_pendant", {"parent": "minecraft:item/handheld",
                                        "textures": {"layer0": "siliciumcraft:item/teach_pendant"}})


if __name__ == "__main__":
    main()
