"""Modèles de la phase 14 (industrie, livraison 6) : chargeur de boîtes, cellule de
photolithographie, îlot de procédés, testeur de lots, rail de plafond, station du
chariot, pièces mobiles et modèles d'items.

Usage : python3 art/make_models_phase14.py
Mêmes conventions que make_models_phase10.py : pixels, façade au nord ; vu de face,
les x élevés (la case 0) sont à gauche. Les machines sont des caissons pleins de
16 px de haut, sans couloir ni tapis.

Platine de chargement : 12×12 px centrée, dessus à y = 16, trois ergots jusqu'à 16,25.

Repères des pièces mobiles :
  hoist_vehicle   celui du bloc du rail : x 3..13, y 6..11,5, z 3..13 ;
  hoist_gripper   x 4..12, z 4..12, y 0..3 ; ses becs passent sous la collerette
                  d'une boîte quand sa base est 7,75 px au-dessus de celle de la boîte ;
  hoist_belt      sangle 1×16×1 centrée en x = 8, z = 8 ;
  wafer_pod_*     x 3..13, z 3..13, y 0..9, porte au nord.
"""
import make_models_phase10 as line
from make_models import (ALL_FACES, FACING_ROTATION, block_model, box, lamp_box, region, solid, tex, write)
from make_models_phase5 import CUTOUT, cylinder
from make_models_phase9 import port, signal_plate, used_textures
from make_models_phase10 import face_plate, glow, states, underside

# Comme en phases 11 à 13, les tables de phase10 ne sont complétées qu'en mémoire.
ACCENTS = ("sky", "amber", "violet", "emerald")
line.TEXTURES.update({k: k for k in (
    "semi_white", "semi_dark", "semi_pane", "semi_deck", "semi_probe_wafer", "semi_sling",
    "semi_rail", "semi_rail_web", "semi_rail_yellow", "semi_rail_copper",
    "semi_orange", "semi_lamp_orange", "semi_bolt", "semi_amber_on",
    "semi_light_sky_on", "semi_light_violet_on", "semi_light_emerald_on",
    "pod_side", "pod_side_empty", "pod_top", "pod_top_empty", "pod_door")})
line.TEXTURES.update({f"semi_{a}": f"semi_{a}" for a in ACCENTS})
line.TEXTURES.update({f"semi_side_{a}": f"semi_side_{a}" for a in ACCENTS})
line.TEXTURES.update({f"{name}{s}": f"{name}{s}" for s in ("", "_on") for name in (
    "semi_spin", "semi_expose", "semi_plasma", "semi_map", "semi_status")})
line.TEXTURES.update({"uv_on": "machine_uv_on", "gas_blue": "machine_blue", "silicon": "machine_silicon"})
line.PARTS.update({"pod_loader": 2, "photo_cell": 3, "process_cell": 3, "wafer_prober": 2})


def placed(lo, hi, textures, skip=()):
    """Pavé dont chaque face lit la texture « en place » : u, v = position dans le bloc,
    si bien que deux pavés voisins se raccordent. `textures` : matière, ou dictionnaire
    {direction: matière} avec la clé None pour les autres faces."""
    if isinstance(textures, str):
        textures = {None: textures}
    (x0, y0, z0), (x1, y1, z1) = lo, hi
    corner = {"up": (x0, z0), "down": (x0, 16 - z1), "north": (16 - x1, 16 - y1),
              "south": (x0, 16 - y1), "west": (z0, 16 - y1), "east": (16 - z1, 16 - y1)}
    faces = {d: region(d, lo, hi, *corner[d], f"#{textures.get(d, textures[None])}")
             for d in ALL_FACES if d not in skip}
    return box(lo, hi, faces)


def anim(name, lit):
    return f"{name}_on" if lit else name


# ---------------------------------------------------------------- caisson commun

def deck(hole):
    """Couvercle (y 15,5..16) ouvert en `hole` = (x0, z0, x1, z1), ou plein si None."""
    if hole is None:
        return [((0, 15.5, 1), (16, 16, 15))]
    x0, z0, x1, z1 = hole
    return [((0, 15.5, 1), (16, 16, z0)), ((0, 15.5, z1), (16, 16, 15)),
            ((0, 15.5, z0), (x0, 16, z1)), ((x1, 15.5, z0), (16, 16, z1))]


def port_plate():
    """Platine à boîte et ses trois ergots au ras."""
    result = [placed((2, 15.5, 2), (14, 16, 14), "black", skip=("up", "down"))]
    top = box((2, 15.5, 2), (14, 16, 14), {"up": region("up", (2, 15.5, 2), (14, 16, 14), 0, 0, "#semi_deck")})
    result.append(top)
    for x, z in ((3.25, 3.25), (11.25, 3.25), (7.25, 11.25)):
        result.append(solid((x, 16, z), (x + 1.5, 16.25, z + 1.5), "semi_bolt"))
    return result


def cabinet(part, count, accent, window, depth, loading=False):
    """Caisson plein : socle, carrosserie creusée en façade sur `window` = (x0, y0, x1, y1)
    jusqu'à z = 1 + depth, couvercle, liseré d'accent ; prises sur la case 0."""
    outer = ({"east"} if part == 0 else set()) | ({"west"} if part == count - 1 else set())
    inner = tuple(e for e in ("east", "west") if e not in outer)
    textures = {None: "semi_white", "east": f"semi_side_{accent}", "west": f"semi_side_{accent}"}

    def shell(lo, hi, skip=()):
        hidden = tuple(e for e in inner if (e == "west" and lo[0] == 0) or (e == "east" and hi[0] == 16))
        return placed(lo, hi, textures, skip=(*skip, *hidden))

    x0, y0, x1, y1 = window
    front = 1 + depth
    result = underside() if part == 0 else underside()[:4]
    result.append(solid((0, 1, 2), (16, 2, 15), "iron", skip=inner))
    result += [shell((0, 2, 1), (16, y0, front)), shell((0, y1, 1), (16, 15.5, front)),
               shell((0, y0, 1), (x0, y1, front), skip=("up", "down")),
               shell((x1, y0, 1), (16, y1, front), skip=("up", "down")),
               shell((0, 2, front), (16, 15.5, 15))]
    hole = (2, 2, 14, 14) if loading else (3.5, 5, 12.5, 11) if part == 0 else None
    result += [shell(lo, hi, skip=("down",)) for lo, hi in deck(hole)]
    if loading:
        result += port_plate()
    elif part == 0:
        result.append(signal_plate((3.5, 15, 5), (12.5, 16, 11), "up"))
    # Liseré d'accent en façade, continu d'une case à l'autre.
    result.append(solid((0, 14, 0.75), (16, 14.75, 1), f"semi_{accent}", skip=("south", *inner)))
    if part == 0:
        # Même coffret de prise que les machines de ligne.
        for lo, hi, v in (((3, 6, 14), (13, 14, 16), 2), ((3, 2, 14), (13, 6, 16), 10)):
            element = port(lo, hi, v)
            del element["faces"]["north"]
            result.append(element)
    return result


def niche_back(window, depth, material="semi_dark", lit=False):
    """Fond de la niche, un quart de pixel devant la carrosserie."""
    x0, y0, x1, y1 = window
    z = 1 + depth
    return placed((x0, y0, z - 0.25), (x1, y1, z), material,
                  skip=("south", "east", "west", "up", "down")) | (glow(lit))


def glazing(window):
    """Vitre et son cadre noir."""
    x0, y0, x1, y1 = window
    pane = placed((x0, y0, 1.1), (x1, y1, 1.1), "semi_pane", skip=("south", "east", "west", "up", "down"))
    result = [pane]
    for x in (x0 - 0.5, x1):
        result.append(solid((x, y0, 0.75), (x + 0.5, y1, 1), "black", skip=("south", "up", "down")))
    for y in (y0 - 0.5, y1):
        result.append(solid((x0 - 0.5, y, 0.75), (x1 + 0.5, y + 0.5, 1), "black", skip=("south",)))
    return result


def light_bar(window, texture, lit):
    """Rampe au plafond de la niche, animée en marche."""
    x0, _, x1, y1 = window
    return lamp_box((x0, y1 - 0.5, 1.5), (x1, y1, 2.5), lit, texture, "steel", skip=("up", "south"))


def lamps(x, lit, y=2.5):
    """Voyant vert et arrêt, sous la vitre."""
    return [lamp_box((x, y, 0.5), (x + 1.5, y + 1, 1), lit, skip=("south",)),
            solid((x - 2.25, y, 0.5), (x - 0.75, y + 1, 1), "red", skip=("south",))]


def vents(x0, x1):
    return [solid((x0, y, 0.75), (x1, y + 0.4, 1), "iron", skip=("south",)) for y in (2.25, 2.9)]


def plate(lo, hi, texture, lit, angle=0, origin=None):
    """Plan horizontal lu depuis le coin de la texture, éventuellement basculé vers l'avant."""
    extra = {"rotation": {"origin": list(origin), "axis": "x", "angle": angle}} if angle else {}
    return face_plate("up", lo, hi, anim(texture, lit) if lit is not None else texture, bool(lit), **extra)


# --------------------------------------------------------------- chargeur de boîtes

def pod_loader(lit, part):
    window = (2, 4.5, 14, 13) if part == 0 else (2, 6, 14, 13)
    depth = 7 if part == 0 else 1
    result = cabinet(part, 2, "sky", window, depth, loading=part == 1)
    result += [niche_back(window, depth)] + glazing(window)
    result.append(light_bar(window, "semi_light_sky_on", lit))
    if part == 0:
        # Pile de tranches sur son porte-tranches (à gauche vue de face).
        result.append(solid((7.25, 4.5, 1.75), (13.25, 5, 7.5), "iron"))
        for k in range(5):
            result += cylinder("y", 10.25, 4.5, 5.5 + 1.25 * k, 6 + 1.25 * k, 6, "silicon")
        for x in (7, 13):
            result.append(solid((x, 5, 4.25), (x + 0.5, 12, 4.75), "steel", skip=("down",)))
        # Petit bras : colonne, bras et fourche portant une tranche ; il monte en marche.
        y = 9 if lit else 7
        result.append(solid((2.75, 4.5, 5), (4.25, y, 6.5), "iron", skip=("down",)))
        result.append(solid((2.5, y, 4.75), (4.5, y + 1, 6.75), "semi_sky"))
        result.append(solid((4.5, y + 0.25, 5.25), (6.25, y + 0.75, 6.25), "steel", skip=("west",)))
        result.append(solid((6.25, y + 0.25, 3), (6.75, y + 0.75, 6.25), "steel", skip=()))
        result.append(solid((3.25, y + 1, 5.5), (3.75, y + 1.75, 6), "brass"))
        result += vents(8, 13) + lamps(4.5, lit)
    else:
        # Porte de chargement : montant central, poignée ; écran et voyants dessous.
        result.append(solid((7.75, 6, 0.9), (8.25, 13, 1.75), "steel", skip=("south", "up", "down")))
        for x in (6.75, 8.75):
            result.append(solid((x, 7.5, 0.6), (x + 0.5, 11.5, 1.1), "steel", skip=("south",)))
        result.append(solid((3, 11, 1.5), (13, 11.5, 1.75), "semi_sky", skip=("south",)))
        result.append(solid((8.5, 2.25, 0.6), (13.5, 5.25, 1), "black", skip=("south",)))
        result.append(face_plate("north", (9, 2.5, 0.55), (13, 4.5, 0.55), anim("semi_status", lit), lit))
        result += lamps(4.5, lit, 3)
    return result


# ------------------------------------------------------- cellule de photolithographie

def photo_cell(lit, part):
    window = (1.5, 4, 14.5, 13)
    depth = 7
    result = cabinet(part, 3, "amber", window, depth, loading=part > 0)
    result.append(niche_back(window, depth, "semi_amber_on" if lit else "semi_dark", lit))
    result += glazing(window)
    result.append(light_bar(window, "semi_amber_on", lit))
    if part == 0:
        # Passeur de tranches : rail, chariot, bras et tranche ; flacons de résine.
        result.append(solid((2, 4, 3), (10, 4.75, 5), "iron"))
        result.append(solid((5, 4.75, 2.75), (8, 7, 5.25), "black", skip=("down",)))
        result.append(solid((6, 7, 3.5), (7, 9, 4.5), "steel", skip=("down",)))
        result.append(solid((3.5, 9, 3.25), (8, 9.75, 4.75), "semi_amber", skip=()))
        result += cylinder("y", 3.5, 4, 9.75, 10.1, 4, "silicon")
        result += cylinder("y", 12, 4.5, 4, 8, 4, "semi_orange", skip=("down",))
        result += cylinder("y", 12, 4.5, 8, 9, 4, "black")
        result += vents(3, 13)
    elif part == 1:
        # Tournette : cuve, axe, plateau basculé vers la vitre, buse de résine.
        result += cylinder("y", 8, 5, 4, 5, 10, "steel")
        result += cylinder("y", 8, 5, 5, 6, 4, "iron", skip=("down",))
        result.append(plate((4, 7.5, 0.75), (12, 7.5, 8.75), "semi_spin", lit, -45, (8, 7.5, 4.75)))
        result.append(solid((12.5, 4, 5.5), (13.5, 12, 6.5), "iron", skip=("down",)))
        result.append(solid((8.5, 11, 5.5), (12.5, 11.75, 6.5), "steel", skip=("east",)))
        result.append(solid((7.5, 10.5, 5.25), (8.5, 12, 6.75), "black", skip=()))
        result.append(solid((7.75, 10, 5.75), (8.25, 10.5, 6.25), "brass", skip=("up",)))
        result += vents(3, 13)
    else:
        # Colonne optique au-dessus de la table porte-tranche.
        result += cylinder("y", 8, 4.5, 10, 12.5, 6, "black", skip=())
        result += cylinder("y", 8, 4.5, 9.25, 10, 6, "semi_amber", skip=("up",))
        result += cylinder("y", 8, 4.5, 8.25, 9.25, 4, "steel", skip=("up",))
        result.append(solid((7, 12.5, 4), (9, 13, 8), "iron", skip=("up",)))
        result.append(solid((3.5, 4, 2), (12.5, 5, 7.75), "iron"))
        result.append(plate((4, 5.75, 0.75), (12, 5.75, 8.75), "semi_expose", lit, -22.5, (8, 5.75, 4.75)))
        if lit:
            result.append(solid((7.6, 6, 4.35), (8.4, 8.25, 4.65), "uv_on", skip=("up", "down"), **glow(True)))
        result += lamps(5, lit)
    return result


# ------------------------------------------------------------------ îlot de procédés

def porthole(lit):
    """Bride octogonale en inox autour d'un hublot rond, sur le panneau sombre (z = 2)."""
    result = [face_plate("north", (4, 4.5, 1.6), (12, 12.5, 1.6), anim("semi_plasma", lit), lit)]
    for lo, hi in (((6, 12, 0.5), (10, 13, 2)), ((6, 4, 0.5), (10, 5, 2)),
                   ((3.5, 6.5, 0.5), (4.5, 10.5, 2)), ((11.5, 6.5, 0.5), (12.5, 10.5, 2))):
        result.append(solid(lo, hi, "steel", skip=("south",)))
    for x in (4, 10):
        for y in (10.5, 5):
            # Les pans coupés : deux marches de l'octogone.
            result.append(solid((x, y, 0.75), (x + 2, y + 1.5, 2), "steel", skip=("south",)))
    for x, y in ((7.6, 12.25), (7.6, 4.25), (3.6, 8.1), (11.6, 8.1)):
        result.append(solid((x, y, 0.25), (x + 0.8, y + 0.8, 0.5), "semi_bolt", skip=("south",)))
    return result


def process_cell(lit, part):
    if part == 0:
        window, depth = (2, 4, 14, 13), 5
        result = cabinet(part, 3, "violet", window, depth)
        result += [niche_back(window, depth, "line_panel")] + glazing(window)
        # Deux bouteilles de gaz, détendeurs et tuyaux inox.
        for x, material in ((11.25, "gas_blue"), (6.75, "semi_violet")):
            result += cylinder("y", x, 3.5, 4, 9, 4, material, skip=("down",))
            result += cylinder("y", x, 3.5, 9, 9.75, 4, "steel", skip=("down",))
            result.append(solid((x - 0.5, 9.75, 3), (x + 0.5, 10.75, 4), "brass"))
            result.append(solid((x - 0.25, 10.75, 3.25), (x + 0.25, 11.5, 3.75), "steel"))
        result.append(solid((2, 11.5, 3), (11.75, 12.25, 3.75), "steel", skip=()))
        result.append(solid((3, 4, 3), (3.75, 11.5, 3.75), "steel", skip=("down", "up")))
        result.append(solid((2.5, 7, 2.5), (4.25, 8.25, 4.25), "red", skip=()))
        result.append(light_bar(window, "semi_light_violet_on", lit))
        result += vents(3, 13)
        return result
    window, depth = (1.5, 3.5, 14.5, 13.5), 1
    result = cabinet(part, 3, "violet", window, depth, loading=True)
    result.append(niche_back(window, depth))
    x0, y0, x1, y1 = window
    for x in (x0 - 0.5, x1):
        result.append(solid((x, y0, 0.75), (x + 0.5, y1, 1), "black", skip=("south", "up", "down")))
    for y in (y0 - 0.5, y1):
        result.append(solid((x0 - 0.5, y, 0.75), (x1 + 0.5, y + 0.5, 1), "black", skip=("south",)))
    result += porthole(lit)
    result += [lamp_box((12.75, 4.25, 1.25), (14, 5.25, 2), lit, "semi_light_violet_on", "iron", skip=("south",)),
               solid((2, 4.25, 1.25), (3.25, 5.25, 2), "brass", skip=("south",))]
    return result


# ------------------------------------------------------------------- testeur de lots

def wafer_prober(lit, part):
    if part == 0:
        window, depth = (1.5, 3.5, 14.5, 13.5), 1
        result = cabinet(part, 2, "emerald", window, depth)
        result.append(niche_back(window, depth))
        x0, y0, x1, y1 = window
        for x in (x0 - 0.5, x1):
            result.append(solid((x, y0, 0.75), (x + 0.5, y1, 1), "black", skip=("south", "up", "down")))
        for y in (y0 - 0.5, y1):
            result.append(solid((x0 - 0.5, y, 0.75), (x1 + 0.5, y + 0.5, 1), "black", skip=("south",)))
        result.append(face_plate("north", (4, 3.5, 1.7), (14, 13.5, 1.7), anim("semi_map", lit), lit))
        result.append(face_plate("north", (2, 10, 1.7), (3.5, 12, 1.7), anim("semi_status", lit), lit))
        result += [lamp_box((2, 7.5, 1.25), (3.5, 8.75, 1.75), lit, skip=("south",)),
                   solid((2, 5, 1.25), (3.5, 6.25, 1.75), "red", skip=("south",))]
        return result
    window, depth = (2, 4, 14, 13), 7
    result = cabinet(part, 2, "emerald", window, depth, loading=True)
    result += [niche_back(window, depth)] + glazing(window)
    result.append(light_bar(window, "semi_light_emerald_on", lit))
    # Table, mandrin, tranche basculée vers la vitre.
    result.append(solid((3, 4, 1.75), (13, 5, 8), "iron"))
    result += cylinder("y", 8, 5, 5, 6, 8, "steel", skip=("down",))
    result.append(plate((4, 6.75, 1), (12, 6.75, 9), "semi_probe_wafer", None, -22.5, (8, 6.75, 5)))
    # Carte à pointes : couronne et deux aiguilles obliques qui descendent en marche.
    drop = 0.75 if lit else 0
    for lo, hi in (((4, 10.5, 2), (12, 11.25, 3)), ((4, 10.5, 7), (12, 11.25, 8)),
                   ((4, 10.5, 3), (5, 11.25, 7)), ((11, 10.5, 3), (12, 11.25, 7))):
        lo, hi = (lo[0], lo[1] - drop, lo[2]), (hi[0], hi[1] - drop, hi[2])
        result.append(solid(lo, hi, "semi_emerald", skip=()))
    for x, angle in ((5.75, 22.5), (10, -22.5)):
        needle = solid((x, 8 - drop, 4.25), (x + 0.25, 10.75 - drop, 4.5), "brass", skip=("up",))
        needle["rotation"] = {"origin": [x + 0.125, 10.75 - drop, 4.375], "axis": "z", "angle": angle}
        result.append(needle)
    result.append(solid((7.5, 11.25 - drop, 7), (8.5, 13, 8), "iron", skip=("up", "down")))
    result += vents(9, 13) + lamps(5.5, lit)
    return result


# ------------------------------------------------------------------- rail de plafond

def rail_run(z0, z1, skip=(), conductor=True):
    """Profil en I le long de z : deux semelles, âme, conducteurs de cuivre."""
    flange = {None: "semi_rail", "east": "semi_rail_yellow", "west": "semi_rail_yellow"}
    result = [placed((4, 15, z0), (12, 16, z1), "semi_rail", skip=skip),
              placed((4, 11, z0), (12, 12, z1), flange, skip=skip),
              placed((6.5, 12, z0), (9.5, 15, z1), "semi_rail_web", skip=(*skip, "up", "down"))]
    if conductor:
        for x in (6.25, 9.5):
            result.append(placed((x, 13, z0), (x + 0.25, 13.75, z1), "semi_rail_copper", skip=skip))
    return result


def rail_core():
    flange = {None: "semi_rail", "east": "semi_rail_yellow", "west": "semi_rail_yellow",
              "north": "semi_rail_yellow", "south": "semi_rail_yellow"}
    return [placed((4, 15, 4), (12, 16, 12), "semi_rail"),
            placed((4, 11, 4), (12, 12, 12), flange),
            placed((6.5, 12, 6.5), (9.5, 15, 9.5), "semi_rail_web", skip=("up", "down")),
            placed((6.25, 13, 6.25), (9.75, 13.75, 9.75), "semi_rail_copper")]


def rail_cap():
    """Butée d'un côté non raccordé : une plaque et son boulon au fond du profil."""
    return [solid((5, 12, 4), (11, 15, 4.75), "iron", skip=("up", "down")),
            solid((7.25, 12.75, 3.75), (8.75, 14.25, 4), "semi_bolt", skip=("south",))]


def display(gui, lift, ground=0.35, hand=0.45):
    return {"gui": {"rotation": [30, 225, 0], "translation": [0, lift, 0], "scale": [gui] * 3},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [ground] * 3},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, lift, 0], "scale": [gui * 0.8] * 3},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [hand] * 3},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [hand] * 3},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [hand] * 3}}


def ceiling_rail():
    parts = {"core": rail_core(), "arm": rail_run(0, 4) + rail_arm_tail(), "cap": rail_cap()}
    for name, elements in parts.items():
        states(f"ceiling_rail_{name}", elements)
    states("ceiling_rail_inventory", rail_run(0, 16), display=display(0.85, -4, hand=0.45))
    multipart = [{"apply": {"model": tex("ceiling_rail_core")}}]
    sides = tuple(FACING_ROTATION)
    for i, (side, angle) in enumerate(FACING_ROTATION.items()):
        rotation = {"y": angle} if angle else {}
        multipart.append({"when": {side: "true"}, "apply": {"model": tex("ceiling_rail_arm"), **rotation}})
        # Butée : seulement au bout d'une ligne (relié par l'opposé seul) ou sur un rail isolé ;
        # posée sur les flancs d'une ligne droite, elle ferait un défaut à chaque bloc.
        opposite = sides[(i + 2) % 4]
        dead_end = {s: "true" if s == opposite else "false" for s in sides}
        alone = {s: "false" for s in sides}
        multipart.append({"when": {"OR": [dead_end, alone]},
                          "apply": {"model": tex("ceiling_rail_cap"), **rotation}})
    write("blockstates/ceiling_rail", {"multipart": multipart})
    write("models/item/ceiling_rail", {"parent": tex("ceiling_rail_inventory")})


def rail_arm_tail():
    """Âme et conducteurs du bras, prolongés jusqu'au nœud central."""
    result = [placed((6.5, 12, 4), (9.5, 15, 6.5), "semi_rail_web", skip=("up", "down", "north", "south"))]
    for x in (6.25, 9.5):
        result.append(placed((x, 13, 4), (x + 0.25, 13.75, 6.25), "semi_rail_copper", skip=("north", "south")))
    return result


# ---------------------------------------------------------------- station du chariot

def hoist_dock(lit):
    """Rail qui sort vers l'avant, joues latérales et coffret au fond : la place du chariot
    (x 3..13, y 0..11, z 0..13) reste libre."""
    result = rail_run(0, 13, skip=("south",))
    for x0, x1, outer in ((0, 3, "west"), (13, 16, "east")):
        textures = {None: "semi_white", outer: "semi_side_amber"}
        result.append(placed((x0, 4, 2), (x1, 16, 13), textures, skip=("south",)))
        result.append(solid((x0 + 0.5, 3, 3), (x1 - 0.5, 4, 13), "iron", skip=("up", "south")))
        result.append(solid((x0, 9.5, 1.75), (x1, 10.5, 2), "semi_rail_yellow", skip=("south",)))
        # Voyant : vert en marche, rouge sinon.
        result.append(lamp_box((x0 + 0.75, 12, 1.5), (x1 - 0.75, 14, 2), lit, "lamp_on", "red", skip=("south",)))
        result.append(solid((x0 + 0.5, 5.5, 1.75), (x1 - 0.5, 8, 2), "black", skip=("south",)))
    # Couvre-joints entre les joues et le rail, au-dessus du chariot.
    for x in (3, 12):
        result.append(placed((x, 15, 2), (x + 1, 16, 13), "semi_white", skip=("south",)))
    result.append(placed((0, 1.5, 13), (16, 16, 15), {None: "semi_white", "east": "semi_side_amber",
                                                    "west": "semi_side_amber", "north": "semi_dark"}))
    for lo, hi, v in (((3, 6, 14), (13, 14, 16), 2), ((3, 2, 14), (13, 6, 16), 10)):
        element = port(lo, hi, v)
        del element["faces"]["north"]
        result.append(element)
    return result


def dock_blocks():
    for lit in (False, True):
        states("hoist_dock" + ("_lit" if lit else ""), hoist_dock(lit), render_type=CUTOUT,
               display=display(0.6, -2))
    write("blockstates/hoist_dock", {"variants": {
        f"facing={facing},lit={'true' if lit else 'false'}":
            {"model": tex("hoist_dock" + ("_lit" if lit else "")), **({"y": angle} if angle else {})}
        for facing, angle in FACING_ROTATION.items() for lit in (False, True)}})
    write("models/item/hoist_dock", {"parent": tex("hoist_dock")})


# ------------------------------------------------------------------- pièces mobiles

def hoist_vehicle():
    """Chariot pendu sous le rail : caisse, quatre galets sur les chants de la semelle."""
    result = [placed((4, 6.5, 3.25), (12, 10.75, 12.75), "semi_white"),
              solid((4.5, 6, 3.75), (11.5, 6.5, 12.25), "iron", skip=("up",)),
              solid((5.5, 10.75, 6), (10.5, 11, 10), "black", skip=("down",))]
    for z0, z1 in ((3, 3.25), (12.75, 13)):
        result.append(solid((4.5, 7, z0), (11.5, 8.25, z1), "black", skip=("south" if z0 == 3 else "north",)))
        lamp = solid((6.5, 9, z0), (9.5, 10.25, z1), "semi_lamp_orange",
                     skip=("south" if z0 == 3 else "north",), **glow(True))
        result.append(lamp)
    for x0, outer in ((3, "west"), (12, "east")):
        inner = "east" if outer == "west" else "west"
        # Bande orange et voyant de flanc.
        result.append(solid((x0 + (0.75 if x0 == 3 else 0), 6.75, 6.5), (x0 + (1 if x0 == 3 else 0.25), 8, 9.5),
                            "semi_lamp_orange", skip=(inner,), **glow(True)))
        for z in (5, 11):
            x = x0 + 0.25 if x0 == 3 else x0
            result += cylinder("x", 9.5, z, x, x + 0.75, 4, "black", skip=(inner,))
            hub = x0 if x0 == 3 else x0 + 0.75
            result.append(solid((hub, 8.75, z - 0.75), (hub + 0.25, 10.25, z + 0.75), "semi_bolt", skip=(inner,)))
    return result


def hoist_gripper():
    result = [solid((4, 1.75, 4), (12, 2.5, 12), "iron", skip=()),
              solid((5.5, 2.5, 5.5), (10.5, 3, 10.5), "semi_orange", skip=("down",))]
    for x in (4.25, 10.75):
        for z in (4.25, 10.75):
            result.append(solid((x, 2.5, z), (x + 1, 3, z + 1), "semi_bolt"))
    for x0, lip in ((4, 5), (11, 10)):
        result.append(solid((x0, 0, 5), (x0 + 1, 1.75, 11), "steel", skip=("up",)))
        result.append(solid((lip, 0, 6), (lip + 1, 0.5, 10), "steel", skip=("east" if lip == 10 else "west",)))
    return result


def hoist_belt():
    return [solid((7.5, 0, 7.5), (8.5, 16, 8.5), "semi_sling", skip=())]


def wafer_pod(loaded):
    side = "pod_side" if loaded else "pod_side_empty"
    top = "pod_top" if loaded else "pod_top_empty"
    result = [solid((3.5, 0, 3.75), (12.5, 0.75, 12.75), "black", skip=()),
              placed((3, 0.75, 3.5), (13, 7.5, 13), {None: side, "up": top}),
              placed((4, 1.25, 3), (12, 7, 3.5), {None: "pod_door"}, skip=("south",)),
              solid((7, 7.5, 7), (9, 8.25, 9), "steel", skip=("down", "up")),
              solid((5.5, 8.25, 5.5), (10.5, 9, 10.5), "iron", skip=())]
    # Poignées de flanc.
    for x in (3, 12.5):
        result.append(solid((x, 7.5, 6), (x + 0.5, 8, 10.5), "iron"))
    return result


def moving_parts():
    for name, elements in (("hoist_vehicle", hoist_vehicle()), ("hoist_gripper", hoist_gripper()),
                           ("hoist_belt", hoist_belt())):
        states(name, elements, render_type=CUTOUT)
    for name, loaded in (("wafer_pod_closed", True), ("wafer_pod_empty", False)):
        states(name, wafer_pod(loaded), render_type=CUTOUT)
    view = display(1.0, 3, ground=0.5, hand=0.55)
    write("models/item/wafer_pod", {
        "parent": tex("wafer_pod_empty"), "display": view,
        "overrides": [{"predicate": {"siliciumcraft:loaded": 1},
                       "model": "siliciumcraft:item/wafer_pod_closed"}]})
    write("models/item/wafer_pod_closed", {"parent": tex("wafer_pod_closed"), "display": view})


# ------------------------------------------------------------------- écriture

MACHINES = {"pod_loader": pod_loader, "photo_cell": photo_cell, "process_cell": process_cell,
            "wafer_prober": wafer_prober}


def main():
    line.line_blocks(MACHINES)
    ceiling_rail()
    dock_blocks()
    moving_parts()


if __name__ == "__main__":
    main()
