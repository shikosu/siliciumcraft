"""Modèles de la phase 11 (industrie, livraison 3) : inséreuse, machine à vague,
pièce mobile `inserter_head` et modèles d'items.

Usage : python3 art/make_models_phase11.py
Mêmes conventions et même bâti de ligne que make_models_phase10.py.

Repère de `inserter_head` : celui de pick_and_place_head (centrée en x = 8,
z = 8, patte arrière jusqu'à z = 10,75). Elle occupe y = 1 à 3 : posée à
y = 12,5, elle peut descendre de 1,5 px sans entrer dans le tapis (y = 12).
"""
import make_models_phase10 as line
from make_models import patch, region, solid, write
from make_models_phase10 import (CUTOUT, back_wall, base, face_plate, glass_front, glass_roof, glow,
                                 lamp_box, portals, screen, span, states, stripe, top_frame, transport)
from make_models_phase9 import signal_plate

# Ces deux tables de phase10 ne sont complétées qu'en mémoire : ses fichiers ne changent pas.
line.TEXTURES.update({k: k for k in (
    "inserter_violet", "wave_green", "inserter_relay", "inserter_iron_core", "inserter_winding",
    "inserter_tube", "inserter_screen", "inserter_screen_on", "wave_bath", "wave_bath_on",
    "wave_crest", "wave_crest_on", "wave_display", "wave_display_on")})
line.PARTS.update({"inserter": 2, "wave_solderer": 3})


# ---------------------------------------------------------------------- inséreuse

def thin_connector():
    """Connecteur de signal aminci (0,5 px) : il laisse la place à la tête."""
    return [signal_plate((3.5, 15.5, 5), (12.5, 16, 11), "up"),
            solid((7, 15.5, 3), (9, 16, 5), "black", skip=("south",)),
            solid((7, 15.5, 11), (9, 16, 13), "black", skip=("north",))]


def relay_chute(x):
    """Goulotte verticale : trois relais empilés entre deux joues d'acier."""
    result = [solid((x + dx, 2, 1.25), (x + dx + 0.25, 10, 4), "steel", skip=("south", "down", "up"))
              for dx in (0, 4.25)]
    for y in (2, 4.75, 7.5):
        result.append(solid((x + 0.25, y, 1.5), (x + 4.25, y + 2.5, 4), "inserter_relay", skip=("south",)))
    return result


def transformer_trays(x):
    """Deux plateaux, chacun portant un transformateur : tôles en E-I, bobinage au
    centre et deux cosses sur le dessus."""
    result = []
    for y in (2, 6):
        result.append(solid((x, y, 1), (x + 4.5, y + 0.5, 4), "iron", skip=("south",)))
        result.append(solid((x + 0.25, y + 0.5, 1.75), (x + 4.25, y + 3, 4), "inserter_iron_core",
                            skip=("south", "down")))
        result.append(solid((x + 1.5, y + 1, 1.25), (x + 3, y + 2.5, 1.75), "inserter_winding",
                            skip=("south",)))
        result += [solid((x + dx, y + 3, 2), (x + dx + 0.5, y + 3.5, 2.5), "brass") for dx in (1.25, 2.75)]
    return result


def tube_rack(x):
    """Un gros tube à vide debout sur son culot, devant un fond sombre."""
    result = [solid((x, 2, 3.5), (x + 4.5, 10, 4), "black", skip=("south", "down")),
              solid((x, 2, 1), (x + 4.5, 2.5, 3.5), "iron", skip=("south",)),
              solid((x + 0.5, 2.5, 1.5), (x + 4, 4, 3.25), "black", skip=("south", "down"))]
    result += [solid((x + dx, 2.5, 1.25), (x + dx + 0.25, 3, 1.5), "brass", skip=("south",))
               for dx in (1, 2.125, 3.25)]
    # Ampoule : une face découpée (dôme arrondi) devant le fond.
    result.append(face_plate("north", (x + 0.25, 4, 2), (x + 4.25, 10, 2), "inserter_tube", False))
    return result


def inserter(lit, part):
    end = "east" if part == 0 else "west"
    ends = (end,)
    x0, x1 = span(ends)
    cheek = (15, 16) if end == "east" else (0, 1)
    # Façade creusée comme celle de la placeuse ; les magasins remplacent les bobines.
    result = base((((0, 1, 4), (16, 11, 15)), ((0, 1, 1), (16, 2, 4)), ((0, 10, 1), (16, 11, 4)),
                   ((cheek[0], 2, 1), (cheek[1], 10, 4))))
    result += stripe("inserter_violet", ends, 10) + transport() + portals(ends) + top_frame()
    result += glass_front(ends) + glass_roof(ends) + back_wall(ends)
    if part == 0:
        result += thin_connector()
        magazines = ((10.25, relay_chute), (5.25, transformer_trays), (0.25, tube_rack))
    else:
        magazines = ((11.25, tube_rack), (6.25, relay_chute), (1.25, transformer_trays))
    for x, build in magazines:
        result += build(x)
    # Rail du portique, ses supports et la rampe d'éclairage : mêmes cotes que la placeuse.
    result.append(solid((x0, 14, 11), (x1, 15, 12.5), "steel", skip=()))
    result.append(solid((x0, 14.5, 10.75), (x1, 14.75, 11), "brass", skip=("south",)))
    bx = 14 if end == "east" else 1
    result.append(solid((bx, 14, 12.5), (bx + 1, 15, 14), "iron", skip=("north", "south")))
    result.append(lamp_box((x0, 13.25, 13.75), (x1, 13.75, 14), lit, "line_light_on", "line_light",
                           skip=("south",)))
    if part:
        result += screen(3, 11.5, 8, 4, 0.25, "inserter_screen", lit)
        result.append(lamp_box((12, 11.5, 0.75), (13.5, 13, 1.5), lit, skip=("south",)))
    return result


def inserter_head():
    """Pince à deux doigts tenant un relais, vérin pneumatique en travers, patte arrière."""
    result = []
    for x, inner in ((6.25, 6.75), (9.25, 9)):
        result.append(solid((x, 1, 7.25), (x + 0.5, 2, 8.75), "steel", skip=("up",)))
        result.append(solid((inner, 1, 7.5), (inner + 0.25, 1.25, 8.5), "brass", skip=()))
    result += [
        solid((7, 1.25, 7.375), (9, 2, 8.625), "inserter_relay", skip=("up",)),       # composant tenu
        solid((5.75, 2, 7), (10.25, 2.5, 9), "black", skip=()),                        # coulisseau
        solid((5.25, 2, 7.5), (5.75, 2.5, 8.5), "brass", skip=("east",)),              # raccords d'air
        solid((10.25, 2, 7.5), (10.75, 2.5, 8.5), "brass", skip=("west",)),
        solid((6.5, 2.5, 7.25), (9.5, 3, 8.75), "steel", skip=("down",)),              # corps du vérin
        solid((7, 2.5, 7), (7.5, 3, 7.25), "inserter_violet", skip=("south",)),
        solid((8.5, 2.5, 7), (9, 3, 7.25), "inserter_violet", skip=("south",)),
        solid((7, 2, 9), (9, 2.75, 10.75), "iron", skip=("north",))]
    return result


# ------------------------------------------------------------------ machine à vague

def low_tunnel(lit, part):
    """Cases 0 et 2 : capot bas (y = 13,75), ouvert aux deux bouts."""
    end = "east" if part == 0 else "west"
    liner = "reflow_liner_on" if lit and part == 0 else "reflow_liner"
    result = base() + transport()
    result.append(solid((0, 11, 1), (16, 13, 2), "line_panel", skip=("down", "up")))
    result.append(solid((0, 11, 14), (16, 13, 15), "line_panel", skip=("down", "up")))
    # Doublage du fond : chauffant sur la case de préchauffage.
    result.append(face_plate("north", (0, 12, 13.95), (16, 13, 13.95), liner, lit and part == 0))
    result.append(solid((0, 13, 1), (16, 13.75, 15), "steel", skip=()))
    # Bavette sombre à l'ouverture extérieure.
    x = 15.5 if end == "east" else 0
    result.append(solid((x, 12.5, 3), (x + 0.5, 13, 13), "black", skip=("up", "north", "south")))
    return result


def chimney():
    """Hotte à deux étages sur l'arrière du bain, puis conduit carré ouvert."""
    result = [solid((0.5, 14, 8.5), (15.5, 14.5, 15), "steel", skip=()),
              solid((2.5, 14.5, 9), (13.5, 15, 15), "iron", skip=("down",))]
    for lo, hi in (((3.5, 15, 9.5), (12.5, 16, 10.5)), ((3.5, 15, 14), (12.5, 16, 15)),
                   ((3.5, 15, 10.5), (4.5, 16, 14)), ((11.5, 15, 10.5), (12.5, 16, 14))):
        result.append(solid(lo, hi, "steel", skip=("down",)))
    result.append(patch((4.5, 15, 10.5), (11.5, 15.25, 14), "#black",
                        skip=("down", "north", "south", "east", "west")))
    for x in (0.5, 14.5):                                       # potences de la hotte
        result.append(solid((x, 11, 14), (x + 1, 14, 15), "iron", skip=("down", "up")))
    return result


def bath(lit):
    """Case 1 : meuble ouvert, bac, bain, crête de la vague et chaînes à griffes."""
    result = base((((0, 1, 1), (16, 4, 12)), ((0, 1, 12), (16, 11, 15)),
                   ((0, 4, 1), (1, 11, 12)), ((15, 4, 1), (16, 11, 12))))
    surface, crest = ("wave_bath_on", "wave_crest_on") if lit else ("wave_bath", "wave_crest")
    result.append(solid((1, 4, 1.25), (15, 6, 2.5), "iron", skip=("down", "east", "west")))
    result.append(solid((1, 4, 2.5), (15, 7.5, 12), surface, skip=("down", "east", "west", "south"), **glow(lit)))
    # Buse d'où jaillit la vague, puis la lame de soudure qui lèche le dessous du panneau (y = 12).
    result.append(solid((3, 7.5, 3.25), (13, 8.5, 12), "iron", skip=("down",)))
    for x0, x1, y0, y1, z0, z1 in ((4, 12, 8.5, 9.75, 3.5, 12), (5, 11, 9.75, 11, 4, 12),
                                   (6, 10, 11, 11.75, 4.25, 11.75)):
        result.append(solid((x0, y0, z0), (x1, y1, z1), crest, skip=("down",), **glow(lit)))
    # Encadrement chromé de la fenêtre.
    result.append(solid((0.5, 3.75, 0.75), (15.5, 4.25, 1), "steel", skip=("south",)))
    for x in (0.5, 15):
        result.append(solid((x, 4.25, 0.75), (x + 0.5, 11, 1), "steel", skip=("south", "down")))
    # Convoyeur à griffes : deux chaînes seulement, le bain reste visible entre elles.
    for z in (3, 12):
        result.append(solid((0, 11, z), (16, 12, z + 1), "iron", skip=()))
        inner = z + 1 if z == 3 else z - 0.25
        for x in range(1, 16, 3):
            result.append(solid((x, 11.5, inner), (x + 1, 11.9, inner + 0.25), "brass",
                                skip=("south",) if z == 12 else ("north",)))
    for z in (2, 13):
        result.append(solid((0, 11, z), (16, 13, z + 1), "steel"))
    return result


def wave_solderer(lit, part):
    # Bandeau vert bas : il passe sous la fenêtre du bain.
    ends = ("east",) if part == 0 else ("west",) if part == 2 else ()
    if part == 1:
        return bath(lit) + stripe("wave_green", ends, 2.5) + chimney()
    result = low_tunnel(lit, part) + stripe("wave_green", ends, 2.5)
    if part == 0:
        # Le connecteur garde sa place (y 15 à 16), perché sur un socle.
        result.append(solid((5, 13.75, 6), (11, 15, 10), "iron", skip=("down", "up")))
        result.append(signal_plate((3.5, 15, 5), (12.5, 16, 11), "up"))
        result += [solid((x, y, 0.75), (x + 10, y + 0.75, 1), "black", skip=("south",))
                   for x in (3,) for y in (5, 6.75, 8.5)]
    else:
        fan = "fan_on" if lit else "fan"
        for x in (1.5, 8.5):
            lo, hi = (x, 13.75, 5), (x + 6, 14.25, 11)
            element = solid(lo, hi, "black", skip=("down",))
            element["faces"]["up"] = region("up", lo, hi, 0, 0, f"#{fan}")
            result.append(element)
        result.append(solid((1.5, 4.5, 0.25), (13.5, 10.5, 1), "black", skip=()))
        result.append(face_plate("north", (2, 5, 0.2), (13, 10, 0.2),
                                 "wave_display_on" if lit else "wave_display", lit))
        result += [lamp_box((14, 8, 0.5), (15.5, 9.5, 1), lit, skip=("south",)),
                   solid((14, 5.5, 0.5), (15.5, 7, 1), "red", skip=("south",))]
    return result


# ------------------------------------------------------------------- écriture

ITEMS = ("inserted_panel", "wave_soldered_panel", "solder_bar")


def main():
    line.line_blocks({"inserter": inserter, "wave_solderer": wave_solderer})
    states("inserter_head", inserter_head(), render_type=CUTOUT)
    for name in ITEMS:
        write(f"models/item/{name}", {"parent": "minecraft:item/generated",
                                      "textures": {"layer0": f"siliciumcraft:item/{name}"}})


if __name__ == "__main__":
    main()
