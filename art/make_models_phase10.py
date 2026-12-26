"""Modèles de la phase 10 (industrie, livraison 2) : sérigraphe, placeuse, four à
refusion, dépaneleuse, poste de supervision, embobineuse, câble réseau, pièces
mobiles et modèles d'items.

Usage : python3 art/make_models_phase10.py
Mêmes conventions que make_models.py : pixels, façade au nord ; vu de face, les
x élevés sont à gauche.

Ligne de cartes : le panneau entre par l'est (x = 16) et sort par l'ouest (x = 0),
posé à y = 12. Chaque machine laisse libre le couloir y 12..15, z 3..13.
La case `part` = 0 est celle d'entrée ; la suivante est à l'ouest (x plus faibles).

Repères des pièces mobiles (base à y = 0, centrées sur x = 8, z = 8) :
  screen_printer_squeegee  large de 10 px en x, 1,75 px de haut ;
  pick_and_place_head      5 × 2,5 px, patte arrière jusqu'à z = 10,75 (vers le rail) ;
  depaneler_saw            disque 4 px vertical dans le plan xy, moteur derrière.
"""
import copy
import json

from common import ASSETS_DIR
from make_models import (FACING_ROTATION, GLOWING, MACHINE_TEXTURES, block_model, box, bus_cable, casing,
                         lamp_box, patch, region, solid, tex, write)
from make_models_phase5 import CUTOUT, PHASE5_MATERIALS, cylinder, plane
from make_models_phase9 import port, signal_plate, used_textures

TEXTURES = {
    **MACHINE_TEXTURES, **PHASE5_MATERIALS, "particle": "line_panel",
    **{k: k for k in ("line_panel", "line_bed", "line_glass", "net_port", "line_light", "line_light_on",
                      "printer_stencil", "solder_paste_gray", "reel_face", "reflow_liner", "reflow_liner_on",
                      "depaneler_disc", "supervision_keyboard")},
    **{f"{name}{s}": f"{name}{s}" for s in ("", "_on") for name in (
        "line_screen_printer", "line_screen_placer", "reflow_display", "supervision_curve", "supervision_bars")},
    "socket": "signal_socket", "back": "machine_back", "yellow": "optical_sensor_yellow",
    "fan": "conveyor_motor_fan", "fan_on": "conveyor_motor_fan_on", "board": "cnc_drill_board",
}
LINE_MACHINES = ("screen_printer", "pick_and_place", "reflow_oven", "depaneler")
PARTS = {"screen_printer": 1, "pick_and_place": 2, "reflow_oven": 3, "depaneler": 1}


def states(name, elements, **extra):
    block_model(name, textures=used_textures(TEXTURES, elements), elements=elements, **extra)


def glow(lit):
    return GLOWING if lit else {}


def face_plate(direction, lo, hi, texture, lit, spot=(0, 0), **extra):
    """Plan sans épaisseur (écran, vitre), émissif si `lit`."""
    return plane(direction, lo, hi, spot, f"#{texture}", **glow(lit), **extra)


def screen(x0, y0, width, height, z, name, lit):
    """Coffret noir et dalle devant lui, tournée vers le nord ; z : face du coffret."""
    return [solid((x0, y0, z), (x0 + width, y0 + height, z + 0.75), "black", skip=()),
            face_plate("north", (x0 + 0.5, y0 + 0.5, z - 0.05), (x0 + width - 0.5, y0 + height - 0.5, z - 0.05),
                       f"{name}_on" if lit else name, lit)]


def computer_socket(lo, hi, outer):
    """Prise informatique : la face `outer` porte le carré à liseré jaune."""
    result = solid(lo, hi, "black", skip=())
    result["faces"][outer] = region(outer, lo, hi, 0, 0, "#net_port",
                                    outer if outer in ("down", "east", "west") else None)
    return result


# ------------------------------------------------------------ bâti commun de ligne

def underside():
    """Quatre patins et la prise informatique, visible par en dessous."""
    result = [solid((x, 0, z), (x + 2, 1, z + 2), "black", skip=("up",)) for x in (0.5, 13.5) for z in (1.5, 12.5)]
    result.append(computer_socket((6, 0, 6), (10, 1, 10), "down"))
    return result


def base(boxes=(((0, 1, 1), (16, 11, 15)),)):
    """Meuble bas (tôle claire) et la prise réseau électrique du dos."""
    result = underside()
    for lo, hi in boxes:
        result.append(patch(lo, hi, "#line_panel"))
    # Même coffret de prise que conveyor_motor ; sa face nord est cachée dans le meuble.
    for lo, hi, v in (((3, 6, 14), (13, 14, 16), 2), ((3, 2, 14), (13, 6, 16), 10)):
        element = port(lo, hi, v)
        del element["faces"]["north"]
        result.append(element)
    return result


def transport():
    """Courroies à y = 12 et les deux guides d'acier au bord du couloir."""
    lo, hi = (0, 11, 3), (16, 12, 13)
    bed = box(lo, hi, {"up": region("up", lo, hi, 0, 0, "#line_bed"),
                       "east": region("east", lo, hi, 0, 0, "#black"),
                       "west": region("west", lo, hi, 0, 0, "#black")})
    result = [bed]
    for z in (2, 13):
        result.append(solid((0, 11, z), (16, 13, z + 1), "steel"))
    return result


def top_connector():
    """Le connecteur de signal de conveyor_motor, porté par deux barrettes."""
    return [signal_plate((3.5, 15, 5), (12.5, 16, 11), "up"),
            solid((7, 15, 3), (9, 15.5, 5), "black", skip=("south",)),
            solid((7, 15, 11), (9, 15.5, 13), "black", skip=("north",))]


def span(ends):
    """Étendue en x laissée libre par les montants des bouts."""
    return (1 if "west" in ends else 0), (15 if "east" in ends else 16)


def portals(ends, lintel="line_panel"):
    """Montants et linteau des ouvertures (z 3..13, y 12..15) aux bouts de la machine."""
    result = []
    for end in ends:
        x = 15 if end == "east" else 0
        for z0, z1 in ((1, 2), (14, 15)):
            if z0 == 1:
                result.append(solid((x, 12, 1), (x + 1, 15, 2), "iron", skip=("up", "down")))
            result.append(solid((x, 13, 2 if z0 == 1 else 13), (x + 1, 15, 3 if z0 == 1 else 14), "iron",
                                skip=("up", "down")))
        result.append(solid((x, 15, 3), (x + 1, 16, 13), lintel, skip=()))
    return result


def top_frame(z0=1, z1=15, material="line_panel"):
    """Deux longerons hauts, au-dessus des façades."""
    return [solid((0, 15, z), (16, 16, z + 2), material, skip=()) for z in (z0, z1 - 2)]


def glass_front(ends):
    x0, x1 = span(ends)
    lo, hi = (x0, 12, 1.5), (x1, 15, 1.5)
    return [face_plate(d, lo, hi, "line_glass", False) for d in ("north", "south")]


def glass_roof(ends, z0=3, z1=13):
    x0, x1 = span(ends)
    lo, hi = (x0, 15.75, z0), (x1, 15.75, z1)
    return [face_plate(d, lo, hi, "line_glass", False) for d in ("up", "down")]


def back_wall(ends, top=15):
    """Fond plein du capot ; au-dessus de y = 14 il passe devant le coffret de prise."""
    return [solid((0, 11, 14), (16, top, 15), "line_panel", skip=("down",))]


def stripe(material, ends, y=9.5):
    """Liseré de couleur en façade, qui continue d'une case à l'autre."""
    skip = [e for e in ("east", "west") if e not in ends]
    return [solid((0, y, 0.75), (16, y + 1, 1), material, skip=("south", *skip))]


def controls(lit, x=10):
    """Voyant vert, bouton rouge et bouton noir en façade."""
    return [lamp_box((x, 3, 0.5), (x + 2, 5, 1), lit, skip=("south",)),
            solid((x + 2.5, 3.25, 0.5), (x + 4, 4.75, 1), "red", skip=("south",)),
            solid((x + 2.5, 6, 0.75), (x + 4, 7.5, 1), "black", skip=("south",))]


def vents(x0, x1):
    return [solid((x0, y, 0.75), (x1, y + 0.75, 1), "black", skip=("south",)) for y in (3, 4.75, 6.5)]


# -------------------------------------------------------------------- sérigraphe

def screen_printer(lit, part=0):
    ends = ("east", "west")
    # Niche à droite vue de face : le pot de pâte y est posé.
    result = base((((8, 1, 1), (16, 11, 15)), ((0, 1, 4), (8, 11, 15)), ((0, 1, 1), (8, 3, 4)),
                   ((0, 9, 1), (8, 11, 4)), ((0, 3, 1), (1, 9, 4))))
    result += stripe("blue", ends) + transport() + portals(ends) + top_frame()
    result += glass_front(ends) + glass_roof(ends) + back_wall(ends) + top_connector()
    # Pot de pâte à braser : corps gris, étiquette verte, couvercle.
    result += cylinder("y", 4, 2, 3, 4, 4, "solder_paste_gray", skip=("down",))
    result += cylinder("y", 4, 2, 4, 6, 4, "lamp_off", skip=("down", "up"))
    result += cylinder("y", 4, 2, 6, 6.75, 4, "solder_paste_gray", skip=("down",))
    result += cylinder("y", 4, 2, 6.75, 7.5, 4, "black")
    # Petit écran de commande, voyant et boutons à gauche vue de face.
    result += screen(8.5, 3.5, 7, 5.5, 0.25, "line_screen_printer", lit)
    result += [lamp_box((12.5, 1.5, 0.5), (14.5, 3, 1), lit, skip=("south",)),
               solid((9.5, 1.75, 0.5), (11, 2.75, 1), "red", skip=("south",))]
    # Cadre de pochoir à plat au-dessus du couloir, posé sur les guides.
    for z in (2, 13):
        result.append(solid((1.5, 13, z), (14.5, 13.75, z + 1), "white", skip=()))
    for x in (1.5, 13.5):
        result.append(solid((x, 13, 3), (x + 1, 13.75, 13), "white", skip=("north", "south")))
    lo, hi = (2.5, 13.25, 3), (13.5, 13.25, 13)
    result += [face_plate(d, lo, hi, "printer_stencil", False) for d in ("up", "down")]
    return result


def squeegee():
    """Racle : boudin de pâte, lame d'acier et porte-racle."""
    return [solid((3.25, 0, 7), (12.75, 0.75, 7.75), "solder_paste_gray", skip=()),
            solid((3, 0, 7.75), (13, 1, 8.25), "steel", skip=()),
            solid((3, 1, 7.5), (13, 1.75, 9), "black", skip=()),
            solid((6.5, 1.25, 7.25), (9.5, 1.5, 7.5), "brass", skip=("south",))]


# ----------------------------------------------------------------------- placeuse

def pick_and_place(lit, part):
    end = "east" if part == 0 else "west"
    ends = (end,)
    x0, x1 = span(ends)
    cheek = (15, 16) if end == "east" else (0, 1)
    # Façade creusée : la baie des chargeurs court sur les deux cases.
    result = base((((0, 1, 4), (16, 11, 15)), ((0, 1, 1), (16, 2, 4)), ((0, 10, 1), (16, 11, 4)),
                   ((cheek[0], 2, 1), (cheek[1], 10, 4))))
    result += stripe("blue", ends, 10) + transport() + portals(ends) + top_frame()
    result += glass_front(ends) + glass_roof(ends) + back_wall(ends)
    if part == 0:
        result += top_connector()
    # Deux bobines par case : noyau de ruban, flasque découpée, moyeu.
    for x in (4.25 if part else 4, 11.75 if part == 0 else 12):
        result += cylinder("z", x, 6, 1.75, 4, 6, "black", skip=("south",))
        result.append(face_plate("north", (x - 4, 2, 1.25), (x + 4, 10, 1.25), "reel_face", False))
        result.append(solid((x - 0.75, 5.25, 0.75), (x + 0.75, 6.75, 1.25), "brass", skip=("south",)))
    # Ergots des chargeurs, au-dessus de chaque bobine.
    for x in (3, 11):
        result.append(solid((x, 10.25, 0.5), (x + 2, 10.75, 0.75), "brass", skip=("south",)))
    # Rail du portique, à z fixe, et ses supports aux bouts.
    result.append(solid((x0, 14, 11), (x1, 15, 12.5), "steel", skip=()))
    result.append(solid((x0, 14.5, 10.75), (x1, 14.75, 11), "brass", skip=("south",)))
    bx = 14 if end == "east" else 1
    result.append(solid((bx, 14, 12.5), (bx + 1, 15, 14), "iron", skip=("north", "south")))
    # Rampe d'éclairage au fond du capot.
    lo, hi = (x0, 13.25, 13.75), (x1, 13.75, 14)
    result.append(lamp_box(lo, hi, lit, "line_light_on", "line_light", skip=("south",)))
    if part:
        # Écran de supervision de la machine, sur la case de sortie.
        result += screen(3, 11, 10, 5, 0.25, "line_screen_placer", lit)
        result.append(lamp_box((13.5, 11.5, 0.75), (15, 13, 1.5), lit, skip=("south",)))
    return result


def placer_head():
    """Trois buses, corps sombre à bande bleue, patte vers le rail arrière."""
    result = []
    for x in (6, 7.625, 9.25):
        result.append(solid((x, 0, 7.5), (x + 0.75, 0.25, 8.25), "black", skip=()))
        result.append(solid((x + 0.125, 0.25, 7.625), (x + 0.625, 0.75, 8.125), "steel", skip=("down", "up")))
    result += [solid((5.5, 0.75, 6), (10.5, 2.25, 10), "black", skip=()),
               solid((5.75, 1.25, 5.75), (10.25, 1.75, 6), "blue", skip=("south",)),
               solid((6.5, 2.25, 7), (9.5, 2.5, 9.5), "brass", skip=("down",)),
               solid((7, 1.5, 10), (9, 2.25, 10.75), "iron", skip=("north",))]
    return result


# ------------------------------------------------------------------ four refusion

def reflow_oven(lit, part):
    ends = ("east",) if part == 0 else ("west",) if part == 2 else ()
    liner = "reflow_liner_on" if lit else "reflow_liner"
    result = base() + stripe("red", ends) + transport()
    # Fond du tunnel : paroi extérieure claire, doublage chauffant, chanfrein.
    result.append(solid((0, 11, 14), (16, 14.25, 15), "line_panel", skip=("down",)))
    result.append(solid((0, 13, 13), (16, 15, 14), liner, skip=(), **glow(lit)))
    result.append(solid((0, 14.25, 14), (16, 15, 14.5), "line_panel", skip=("down", "north")))
    if part == 1:
        # Hublot long : allège, deux piles, linteau, cadre chromé et vitre.
        result.append(solid((0, 11, 1), (16, 12, 2), "line_panel", skip=("down",)))
        for x in (0, 15):
            result.append(solid((x, 12, 1), (x + 1, 14.5, 2), "line_panel", skip=("down", "up")))
        result.append(solid((0, 14.5, 1), (16, 15, 3), "line_panel", skip=()))
        for y in (11.75, 14.5):
            result.append(solid((0.75, y, 0.75), (15.25, y + 0.25, 1), "steel", skip=("south",)))
        for x in (0.75, 15):
            result.append(solid((x, 12, 0.75), (x + 0.25, 14.5, 1), "steel", skip=("south", "up", "down")))
        lo, hi = (1, 12, 1.25), (15, 14.5, 1.25)
        result += [face_plate(d, lo, hi, "line_glass", False) for d in ("north", "south")]
    else:
        result.append(solid((0, 11, 1), (16, 14, 2), "line_panel", skip=("down",)))
        result.append(solid((0, 13, 2), (16, 15, 3), liner, skip=(), **glow(lit)))
        result.append(solid((0, 14, 1.5), (16, 15, 2), "line_panel", skip=("down", "south")))
    # Toit à pans ; sur la case d'entrée, il laisse la place du connecteur.
    if part == 0:
        for lo, hi in (((0, 15, 2), (3.5, 15.5, 14)), ((12.5, 15, 2), (16, 15.5, 14)),
                       ((3.5, 15, 2), (12.5, 15.5, 5)), ((3.5, 15, 11), (12.5, 15.5, 14))):
            result.append(solid(lo, hi, "white", skip=()))
        result.append(signal_plate((3.5, 15, 5), (12.5, 16, 11), "up"))
        # Deux cheminées d'extraction, de part et d'autre du connecteur.
        for x in (0.5, 13):
            result.append(solid((x, 15.5, 5.5), (x + 2.5, 15.75, 10.5), "iron", skip=("down",)))
            result.append(solid((x + 0.5, 15.75, 6), (x + 2, 16, 10), "black", skip=("down",)))
    else:
        result.append(solid((0, 15, 2), (16, 15.5, 14), "white", skip=()))
        fan = "fan_on" if lit else "fan"
        if part == 2:
            for x in (1.5, 8.5):
                lo, hi = (x, 15.5, 5), (x + 6, 16, 11)
                element = solid(lo, hi, "black", skip=("down",))
                element["faces"]["up"] = region("up", lo, hi, 0, 0, f"#{fan}")
                result.append(element)
        else:
            for x in range(3, 13, 3):
                result.append(solid((x, 15.5, 4), (x + 1, 15.75, 12), "iron", skip=("down",)))
    # Sous le guide arrière, le fond du tunnel reste lisible à travers le hublot.
    lo, hi = (0, 12, 12.95), (16, 13, 12.95)
    result.append(face_plate("north", lo, hi, liner, lit))
    # Aux bouts : le rideau de l'ouverture, orangé en chauffe.
    for end in ends:
        x = 15.5 if end == "east" else 0
        result.append(lamp_box((x, 14.25, 3), (x + 0.5, 15, 13), lit, "reflow_liner_on", "black",
                               skip=("north", "south")))
    # Façade basse : ouïes sur les cases 0 et 1, commandes et température sur la case 2.
    if part == 2:
        result.append(solid((1.5, 2.5, 0.25), (13.5, 8.5, 1), "black", skip=()))
        display = "reflow_display_on" if lit else "reflow_display"
        result.append(face_plate("north", (2, 3, 0.2), (13, 8, 0.2), display, lit))
        result += [lamp_box((14, 6, 0.5), (15.5, 7.5, 1), lit, skip=("south",)),
                   solid((14, 3.5, 0.5), (15.5, 5, 1), "red", skip=("south",))]
    else:
        result += vents(3, 13)
    return result


# -------------------------------------------------------------------- dépaneleuse

def depaneler(lit, part=0):
    ends = ("east", "west")
    # Bac à chutes en façade, ouvert sur le devant.
    result = base((((0, 1, 5), (16, 11, 15)), ((0, 1, 1), (3, 11, 5)), ((13, 1, 1), (16, 11, 5)),
                   ((3, 8, 1), (13, 11, 5)), ((3, 1, 1), (13, 2, 5))))
    result += stripe("yellow", ends) + transport() + portals(ends) + back_wall(ends) + top_connector()
    result.append(solid((3, 2, 1), (13, 5, 1.75), "iron", skip=("down",)))
    result.append(solid((6, 3.5, 0.75), (10, 4.25, 1), "black", skip=("south",)))
    for lo, hi in (((4, 2, 2), (7, 3, 4.5)), ((8, 2, 2.5), (11.5, 2.75, 5)), ((5.5, 3, 2.75), (9, 3.5, 4.25)),
                   ((10.5, 2.75, 2), (12.5, 4, 3.5))):
        element = patch(lo, hi, "#board", skip=("down",))
        result.append(element)
    # Capot partiel : lèvre basse devant, verrière sur la moitié arrière.
    result.append(solid((1, 12, 1), (15, 12.75, 2), "yellow", skip=("down",)))
    result += [solid((0, 15, 13), (16, 16, 15), "line_panel", skip=()),
               solid((1, 15, 7), (3.5, 15.5, 8), "iron", skip=()),
               solid((12.5, 15, 7), (15, 15.5, 8), "iron", skip=())]
    for x in (1, 12.5):
        lo, hi = (x, 15.25, 8), (x + 2.5, 15.25, 13)
        result += [face_plate(d, lo, hi, "line_glass", False) for d in ("up", "down")]
    result += [lamp_box((13.5, 6, 0.5), (15, 8, 1), lit, skip=("south",)),
               solid((13.5, 3, 0.5), (15, 4.5, 1), "red", skip=("south",)),
               solid((1, 6, 0.5), (2.5, 7.5, 1), "black", skip=("south",))]
    return result


def saw():
    """Broche : disque vertical dans le plan xy, moyeu, carter et moteur derrière."""
    lo, hi = (6, 0, 7.875), (10, 4, 7.875)
    result = [face_plate("north", lo, hi, "depaneler_disc", False),
              face_plate("south", (6, 0, 8.125), (10, 4, 8.125), "depaneler_disc", False),
              solid((7.5, 1.5, 7.375), (8.5, 2.5, 7.875), "brass", skip=("south",)),
              solid((7.5, 1.5, 8.125), (8.5, 2.5, 9), "steel", skip=("north", "south")),
              solid((6.5, 1, 9), (9.5, 3.5, 11.5), "black", skip=()),
              solid((7, 3.5, 9.5), (9, 3.75, 11), "red", skip=("down",))]
    return result


# --------------------------------------------------------------- supervision

def supervision(lit):
    result = underside()[:4]
    result.append(computer_socket((6, 0, 6), (10, 1, 10), "down"))
    result.append(patch((1, 1, 3), (15, 8, 14), "#line_panel"))
    result += [computer_socket((0, 6, 6), (1, 10, 10), "west"), computer_socket((15, 6, 6), (16, 10, 10), "east")]
    # Même hauteur et même aspect de prise que les machines, au ras du dos.
    for lo, hi, v in (((3, 6, 14), (13, 14, 16), 2), ((3, 2, 14), (13, 6, 16), 10)):
        element = port(lo, hi, v)
        if hi[1] <= 8:
            del element["faces"]["north"]
        result.append(element)
    result += [solid((3, 2.5, 2.75), (13, 3.25, 3), "black", skip=("south",)),
               solid((3, 4.25, 2.75), (13, 5, 3), "black", skip=("south",)),
               lamp_box((2, 6, 2.5), (3.5, 7.25, 3), lit, skip=("south",))]
    # Plan de travail incliné : le bord avant est plus bas.
    tilt = {"rotation": {"origin": [8, 8.5, 8], "axis": "x", "angle": -22.5}}
    result.append(solid((1.25, 8, 1), (14.75, 9, 8.5), "iron", skip=(), **tilt))
    keys = solid((5.5, 9, 2.25), (13.5, 9.5, 6.25), "black", skip=("down",), **tilt)
    keys["faces"]["up"] = region("up", (5.5, 9, 2.25), (13.5, 9.5, 6.25), 0, 0, "#supervision_keyboard")
    result.append(keys)
    # Arrêt d'urgence : collerette jaune et champignon rouge, à droite vu de face.
    result += [solid((1.5, 9, 2.5), (4.75, 9.5, 6), "yellow", skip=("down",), **tilt),
               solid((2.25, 9.5, 3.5), (3.75, 10, 5), "black", skip=("down", "up"), **tilt),
               solid((1.75, 10, 3), (4.25, 11, 5.5), "red", skip=(), **tilt)]
    # Support et deux écrans côte à côte, basculés vers l'arrière.
    result.append(solid((5, 8, 9.5), (11, 9.75, 11), "iron", skip=("down",)))
    lean = {"rotation": {"origin": [8, 9.5, 9.75], "axis": "x", "angle": 22.5}}
    for x, name in ((8.25, "supervision_curve"), (0.25, "supervision_bars")):
        result.append(solid((x, 9.5, 9), (x + 7.5, 15.5, 10.5), "black", skip=(), **lean))
        result.append(face_plate("north", (x + 0.25, 10, 8.95), (x + 7.25, 15, 8.95),
                                 f"{name}_on" if lit else name, lit, **lean))
    return result


# --------------------------------------------------------------- embobineuse

def reel_winder(lit):
    result = casing(lit)
    # Bobine de ruban : noyau enroulé entre deux flasques ajourées, moyeu et mât.
    result += cylinder("z", 10.5, 11, 5.25, 6.75, 6, "black", skip=("north", "south"))
    for direction, z in (("north", 5), ("south", 7)):
        result.append(face_plate(direction, (6.5, 7, z), (14.5, 15, z), "reel_face", False))
    result += [solid((10, 10.5, 4.5), (11, 11.5, 5.25), "brass", skip=("south",)),
               solid((10, 10.5, 6.75), (11, 11.5, 9), "steel", skip=("north", "south")),
               solid((9.5, 6, 9), (11.5, 12, 10.5), "iron", skip=("down",))]
    # Petite trémie à droite vue de face, avec ses composants.
    result += [solid((2.5, 6, 6), (4, 9, 7.5), "iron", skip=("down", "up")),
               solid((2, 9, 5), (4.5, 11, 8.5), "steel", skip=()),
               solid((1, 11, 4), (5.5, 13, 9.5), "white", skip=()),
               solid((1.75, 13, 5), (2.75, 13.5, 6), "black", skip=("down",)),
               solid((3.5, 13, 7), (4.5, 13.75, 8), "black", skip=("down",)),
               solid((3, 13, 4.75), (4, 13.25, 5.5), "brass", skip=("down",))]
    # Guide à galets et ruban tendu de la trémie à la bobine.
    result += [solid((5.25, 6, 3), (6.25, 7.5, 4), "iron", skip=("down", "up")),
               solid((5, 7.5, 3), (6.5, 9, 6.5), "brass", skip=()),
               solid((6.5, 8.25, 5.5), (10.5, 8.5, 6.5), "black", skip=()),
               solid((3, 8.25, 4), (5, 8.5, 5), "black", skip=("east",))]
    return result


# ------------------------------------------------------------------- écriture

def line_blocks(builders=None):
    """Machines de ligne ; `builders` permet aux phases suivantes d'ajouter les leurs."""
    builders = builders or {"screen_printer": screen_printer, "pick_and_place": pick_and_place,
                            "reflow_oven": reflow_oven, "depaneler": depaneler}
    for name, build in builders.items():
        count = PARTS[name]
        for part in range(count):
            for lit in (False, True):
                states(model_name(name, part, lit), build(lit, part), render_type=CUTOUT)
        variants = {}
        for facing, angle in FACING_ROTATION.items():
            for lit in (False, True):
                for part in range(3 if count > 1 else 1):
                    key = f"facing={facing},lit={'true' if lit else 'false'}"
                    if count > 1:
                        key += f",part={part}"
                    variants[key] = {"model": tex(model_name(name, min(part, count - 1), lit)),
                                     **({"y": angle} if angle else {})}
        write(f"blockstates/{name}", {"variants": variants})
        if count == 1:
            write(f"models/item/{name}", {"parent": tex(name)})
        else:
            whole_item(name, build, count)


def model_name(name, part, lit):
    return name + (f"_{part}" if PARTS.get(name, 1) > 1 else "") + ("_lit" if lit else "")


def whole_item(name, build, count):
    """Item montrant la machine entière : les cases bout à bout, centrées en x = 8."""
    elements = []
    for part in range(count):
        shift = (count - 1) * 8 - 16 * part
        for element in copy.deepcopy(build(False, part)):
            element["from"][0] += shift
            element["to"][0] += shift
            if "rotation" in element:
                element["rotation"]["origin"][0] += shift
            for face in element["faces"].values():
                face.pop("cullface", None)
            elements.append(element)
    gui = {2: 0.42, 3: 0.3}[count]
    write(f"models/item/{name}", {
        "parent": "minecraft:block/block", "render_type": CUTOUT,
        "textures": used_textures(TEXTURES, elements), "elements": elements,
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [gui] * 3},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [gui * 0.4] * 3},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [gui * 0.8] * 3},
            "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [gui * 0.55] * 3},
            "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [gui * 0.6] * 3},
            "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [gui * 0.6] * 3},
        }})


def single_blocks():
    for name, build in (("supervision_station", supervision), ("reel_winder", reel_winder)):
        for lit in (False, True):
            states(name + ("_lit" if lit else ""), build(lit), render_type=CUTOUT)
        write(f"blockstates/{name}", {"variants": {
            f"facing={facing},lit={'true' if lit else 'false'}":
                {"model": tex(name + ("_lit" if lit else "")), **({"y": angle} if angle else {})}
            for facing, angle in FACING_ROTATION.items() for lit in (False, True)}})
        write(f"models/item/{name}", {"parent": tex(name)})


def network_cable():
    """Structure de signal_cable, plus une fiche transparente au bout de chaque bras."""
    bus_cable("network_cable", 4)

    def plug(z0, z1, outer, cull):
        lo, hi = (5.75, 5.75, z0), (10.25, 10.25, z1)
        faces = {d: region(d, lo, hi, 0, 0, "#plug") for d in ("up", "down", "east", "west")}
        faces[outer] = region(outer, lo, hi, 0, 0, "#end", outer if cull else None)
        return box(lo, hi, faces)

    for model, ends in (("network_cable_arm", (("north", 0),)),
                        ("network_cable_inventory", (("north", 0), ("south", 14.5)))):
        path = ASSETS_DIR / "models/block" / f"{model}.json"
        data = json.loads(path.read_text(encoding="utf-8"))
        data["render_type"] = CUTOUT
        data["textures"]["plug"] = tex("network_cable_plug")
        for outer, z0 in ends:
            del data["elements"][0]["faces"][outer]        # la fiche porte le bout
            data["elements"].append(plug(z0, z0 + 1.5, outer, model.endswith("arm")))
        write(f"models/block/{model}", {k: v for k, v in data.items() if k != "parent"} | {"parent": data["parent"]})


def main():
    line_blocks()
    single_blocks()
    network_cable()
    for name, elements in (("screen_printer_squeegee", squeegee()), ("pick_and_place_head", placer_head()),
                           ("depaneler_saw", saw())):
        states(name, elements, render_type=CUTOUT)
    for name in ITEMS:
        write(f"models/item/{name}", {"parent": "minecraft:item/generated",
                                      "textures": {"layer0": f"siliciumcraft:item/{name}"}})
    # Une puce en boîtier QFP a sa propre icône : la propriété est fournie par le client.
    write("models/item/chip", {"parent": "minecraft:item/generated",
                               "textures": {"layer0": "siliciumcraft:item/chip"},
                               "overrides": [{"predicate": {"siliciumcraft:qfp": 1},
                                              "model": "siliciumcraft:item/chip_qfp"}]})


ITEMS = ("laminate_panel", "copper_clad_panel", "etched_panel", "drilled_panel", "pasted_panel",
         "populated_panel", "assembled_panel", "stencil", "solder_paste", "empty_reel", "component_reel", "chip_qfp")


if __name__ == "__main__":
    main()
