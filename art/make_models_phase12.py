"""Modèles de la phase 12 (industrie, livraison 4) : ligne de gravure, perceuse
multibroche, pièce mobile `spindle_drill_gantry` et modèles d'items.

Usage : python3 art/make_models_phase12.py
Mêmes conventions et même bâti de ligne que make_models_phase10.py.

Repère de `spindle_drill_gantry` : celui de inserter_head (centré en x = 8,
z = 8, base à y = 0). Le code le translate en x de −20 à +4 px, le pose à
y = 12,5 px (descente de 1 px) et le décale en z de −1,5 à +1,5 px. D'où ses
cotes : x 5..11, y 0,5..2,9, z 6,25..9 ; seule la languette file vers l'arrière
(z ≤ 12,25) entre les deux barres du rail.
"""
import make_models_phase10 as line
from make_models import lamp_box, solid
from make_models_phase10 import (CUTOUT, back_wall, base, controls, face_plate, glass_front, glass_roof, glow,
                                 portals, screen, span, states, stripe, top_frame, transport)
from make_models_phase9 import signal_plate
from make_models_phase11 import thin_connector

# Comme en phase 11, les tables de phase10 ne sont complétées qu'en mémoire.
line.TEXTURES.update({k: k for k in (
    "etch_pvc", "etch_teal", "etch_inner", "etch_bath", "etch_bath_on", "etch_rinse", "etch_rinse_on",
    "etch_spray_on", "etch_water_on", "etch_uv", "etch_uv_on", "etch_warning",
    "drill_granite", "drill_orange", "drill_hose", "drill_screen", "drill_screen_on", "drill_magazine")})
line.PARTS.update({"etching_line": 3, "spindle_drill": 2})


def retexture(elements, material):
    """Remplace la tôle claire du bâti commun par une autre matière."""
    for element in elements:
        for face in element["faces"].values():
            if face["texture"] == "#line_panel":
                face["texture"] = f"#{material}"
    return elements


def both_sides(lo, hi, texture, lit):
    return [face_plate(d, lo, hi, texture, lit) for d in ("north", "south")]


# -------------------------------------------------------------- ligne de gravure

def porthole(x0, x1, liquid, lit):
    """Hublot de cuve : le liquide, puis une bride aux coins rabattus (y 2,5..9,5)."""
    result = [face_plate("north", (x0, 3, 0.95), (x1, 9, 0.95), f"{liquid}_on" if lit else liquid, lit)]
    for y in (2.5, 9):
        result.append(solid((x0 - 0.5, y, 0.5), (x1 + 0.5, y + 0.5, 1), "etch_teal", skip=("south",)))
    for x in (x0 - 0.5, x1):
        result.append(solid((x, 3, 0.5), (x + 0.5, 9, 1), "etch_teal", skip=("south", "up", "down")))
    for x in (x0, x1 - 1):
        for y in (3, 8):
            result.append(solid((x, y, 0.55), (x + 1, y + 1, 1), "etch_teal", skip=("south",)))
    return result


def spray_bars(x0, x1, spray, lit):
    """Deux rampes de buses sous le couvercle, au-dessus du couloir (y ≥ 15)."""
    result = []
    for z in (5, 10):
        result.append(solid((x0, 15.25, z), (x1, 15.65, z + 0.75), "black", skip=()))
        for x in range(int(x0) + 1, int(x1) - 1, 4):
            result.append(solid((x, 15, z + 0.125), (x + 0.75, 15.25, z + 0.625), "brass", skip=("up",)))
        if lit:
            result += both_sides((x0, 12, z + 0.375), (x1, 15, z + 0.375), spray, True)
    return result


def exposure(lit):
    """Case 0 : capot opaque d'insolation, fente UV en façade, connecteur dessus."""
    ends = ("east",)
    result = [solid((0, 11, 1), (15, 15, 2), "etch_pvc", skip=("down",))]
    uv = "etch_uv_on" if lit else "etch_uv"
    result.append(face_plate("north", (2, 12.75, 0.9), (14, 14, 0.9), uv, lit))
    for y in (12.25, 14):
        result.append(solid((1.5, y, 0.5), (14.5, y + 0.5, 1), "black", skip=("south",)))
    for x in (1.5, 14):
        result.append(solid((x, 12.75, 0.5), (x + 0.5, 14, 1), "black", skip=("south", "up", "down")))
    # Fond violet vu par l'ouverture d'entrée.
    result.append(face_plate("north", (0, 13, 13.95), (16, 15, 13.95), uv, lit))
    result.append(lamp_box((15.5, 14.25, 3), (16, 15, 13), lit, "etch_uv_on", "black", skip=("north", "south")))
    for lo, hi in (((0, 15, 2), (3.5, 15.5, 14)), ((12.5, 15, 2), (15, 15.5, 14)),
                   ((3.5, 15, 2), (12.5, 15.5, 5)), ((3.5, 15, 11), (12.5, 15.5, 14))):
        result.append(solid(lo, hi, "etch_pvc", skip=()))
    result.append(signal_plate((3.5, 15, 5), (12.5, 16, 11), "up"))
    for z in (2, 13):                                      # coins au-dessus des montants d'entrée
        result.append(solid((15, 15, z), (16, 15.5, z + 1), "etch_pvc", skip=("down",)))
    # Façade basse : tiroir à films avec sa poignée, pictogramme UV et commandes.
    result.append(solid((2, 6.5, 0.75), (14, 9, 1), "steel", skip=("south",)))
    result.append(solid((5, 7.5, 0.25), (11, 8.25, 0.75), "black", skip=("south",)))
    warn = solid((2.5, 2.5, 0.75), (6.5, 5.5, 1), "etch_warning", skip=("south",))
    result.append(warn)
    result += controls(lit, 9)[:2]
    return result + portals(ends, "etch_pvc") + transport()


def etching_tank(lit):
    """Case 1 : grand hublot sur le bain, couvercle transparent et rampes."""
    result = porthole(3, 13, "etch_bath", lit)
    result += spray_bars(0, 16, "etch_spray_on", lit)
    result += glass_front(()) + glass_roof(()) + top_frame(material="etch_pvc") + transport()
    result.append(face_plate("north", (0, 13, 13.95), (16, 15, 13.95), "etch_inner", False))
    result.append(solid((7.25, 2.25, 0.5), (8.75, 2.5, 1), "black", skip=("south",)))
    return result


def rinse(lit):
    """Case 2 : hublot d'eau claire, rampes de rinçage, puis soufflerie de séchage."""
    ends = ("west",)
    result = porthole(9, 14, "etch_rinse", lit)
    result += spray_bars(8, 16, "etch_water_on", lit)
    result += glass_front(ends) + top_frame(material="etch_pvc") + transport() + portals(ends, "etch_pvc")
    for d in ("up", "down"):
        result.append(face_plate(d, (8, 15.75, 3), (16, 15.75, 13), "line_glass", False))
    result.append(face_plate("north", (1, 13, 13.95), (16, 15, 13.95), "etch_inner", False))
    # Soufflerie : caisson, turbine sur le dessus et lame d'air vers le bas.
    result.append(solid((1, 15, 3), (8, 15.5, 13), "steel", skip=()))
    lo, hi = (1.5, 15.5, 5), (7.5, 16, 11)
    fan = solid(lo, hi, "black", skip=("down",))
    fan["faces"]["up"] = line.region("up", lo, hi, 0, 0, f"#{'fan_on' if lit else 'fan'}")
    result.append(fan)
    result.append(solid((3, 14.25, 3), (6, 15, 13), "iron", skip=("up",)))
    # Ouïes d'aspiration et commandes en façade.
    for y in (6, 7.5, 9):
        result.append(solid((1.5, y - 0.25, 0.75), (7.5, y + 0.5, 1), "black", skip=("south",)))
    result += [lamp_box((2, 3, 0.5), (4, 5, 1), lit, skip=("south",)),
               solid((5, 3.25, 0.5), (6.5, 4.75, 1), "red", skip=("south",))]
    return result


def etching_line(lit, part):
    ends = ("east",) if part == 0 else ("west",) if part == 2 else ()
    result = base() + stripe("etch_teal", ends, 10)
    result += back_wall(ends)
    result += (exposure, etching_tank, rinse)[part](lit)
    # Nervures de renfort des cuves et collecteur en pied, d'une case à l'autre.
    for x in (0, 15.25):
        result.append(solid((x, 2.25, 0.75), (x + 0.75, 10, 1), "etch_pvc", skip=("south",)))
    skip = [e for e in ("east", "west") if e not in ends]
    result.append(solid((0, 1.25, 0.5), (16, 2.25, 1), "iron",
                        skip=("south", *[e for e in ("east", "west") if e not in skip])))
    return retexture(result, "etch_pvc")


# --------------------------------------------------------- perceuse multibroche

def drill_magazine():
    """Deux râteliers de forets à collerette de couleur, dans la niche de façade."""
    result = [face_plate("north", (2, 3, 3.95), (14, 9, 3.95), "drill_magazine", False)]
    collars = ("red", "drill_orange", "etch_teal", "lamp_on", "brass")
    for row, y in enumerate((3, 6)):
        result.append(solid((2, y, 1), (14, y + 0.5, 4), "steel", skip=("south", "east", "west")))
        for i in range(5):
            x = 2.75 + 2.25 * i
            result.append(solid((x, y + 0.5, 1.5), (x + 1.25, y + 1.25, 2.75), collars[(i + 2 * row) % 5]))
            result.append(solid((x + 0.375, y + 1.25, 1.875), (x + 0.875, y + 2.5, 2.375), "steel"))
    return result


def suction_hose():
    """Gros flexible annelé : collecteur en pied, montée en façade, coude dans le capot."""
    result = [solid((10.5, 1, 0), (15, 3, 1), "black", skip=())]
    y = 3
    while y < 13:
        result.append(solid((11.25, y, 0), (14.25, y + 0.75, 1), "drill_hose", skip=()))
        result.append(solid((11.5, y + 0.75, 0.25), (14, y + 1, 1), "black", skip=("down", "up", "south")))
        y += 1
    result.append(solid((11, 13, 0), (14.5, 14.75, 1.35), "drill_hose", skip=()))
    result.append(solid((11.5, 13.25, 1.35), (14, 14.5, 3), "black", skip=("north",)))
    return result


def spindle_drill(lit, part):
    end = "east" if part == 0 else "west"
    ends = (end,)
    x0, x1 = span(ends)
    if part == 0:
        result = base((((0, 1, 4), (16, 11, 15)), ((0, 1, 1), (16, 3, 4)), ((0, 9, 1), (16, 11, 4)),
                       ((0, 3, 1), (2, 9, 4)), ((14, 3, 1), (16, 9, 4))))
        result += drill_magazine() + thin_connector()
    else:
        result = base() + suction_hose()
        result += screen(2, 3.5, 7, 5, 0.25, "drill_screen", lit)
        result += [lamp_box((6.5, 1.5, 0.5), (8.5, 3, 1), lit, skip=("south",)),
                   solid((3, 1.75, 0.5), (4.5, 2.75, 1), "red", skip=("south",))]
    result += stripe("drill_orange", ends, 9.5) + transport() + portals(ends, "drill_granite")
    result += top_frame(material="drill_orange") + glass_front(ends) + glass_roof(ends) + back_wall(ends)
    # Rail du portique : deux barres qui encadrent la languette, et leur support au bout.
    for y in (12.75, 14.75):
        result.append(solid((x0, y, 10.5), (x1, y + 0.5, 11.5), "steel", skip=()))
    bx = 14 if end == "east" else 1
    result.append(solid((bx, 12.75, 11.5), (bx + 1, 15.25, 14), "iron", skip=("south",)))
    # Rampe d'éclairage au fond du capot.
    result.append(lamp_box((x0, 13.25, 13.75), (x1, 13.75, 14), lit, "line_light_on", "line_light",
                           skip=("south",)))
    return retexture(result, "drill_granite")


def spindle_drill_gantry():
    """Quatre broches alignées en travers, traverse, chariot et languette arrière."""
    result = []
    for x in (5, 6.625, 8.375, 10):
        result += [
            solid((x + 0.375, 0.5, 7.875), (x + 0.625, 0.9, 8.125), "steel", skip=("up",)),     # foret
            solid((x + 0.25, 0.9, 7.75), (x + 0.75, 1.25, 8.25), "brass", skip=("up",)),        # pince
            solid((x, 1.25, 7.25), (x + 1, 2.25, 8.75), "steel", skip=()),                      # moteur
            solid((x, 2.25, 7.25), (x + 1, 2.5, 8.75), "drill_orange", skip=("down", "up"))]
    result += [solid((5, 2.5, 6.25), (11, 2.9, 9), "black", skip=()),                           # traverse
               solid((5, 2.5, 6), (11, 2.9, 6.25), "drill_orange", skip=("south",)),
               solid((6, 1.5, 8.75), (10, 2.5, 9), "iron", skip=("up",)),                       # chariot
               solid((7, 1.75, 9), (9, 2.25, 12.25), "iron", skip=("north",))]                  # languette
    return result


# ------------------------------------------------------------------- écriture

def main():
    line.line_blocks({"etching_line": etching_line, "spindle_drill": spindle_drill})
    states("spindle_drill_gantry", spindle_drill_gantry(), render_type=CUTOUT)


if __name__ == "__main__":
    main()
