"""Textures 16×16 des items : fil de cuivre, résistance, pile, multimètre,
plan électronique, fiche d'invention et composants discrets.

Usage : python3 art/make_item_textures.py
"""
import math

from pixelart import BAKELITE, BLUEPRINT, BRASS, COPPER, GLOW, INK, IVORY, PHOSPHOR, RED, STEEL, Canvas


def copper_wire():
    """Bobine de fil : deux flasques en bakélite, spires de cuivre, bout libre."""
    legend = {
        "k": BAKELITE[0], "b": BAKELITE[2], "B": BAKELITE[3], "n": BAKELITE[4], "N": BAKELITE[5],
        "0": COPPER[0], "1": COPPER[1], "2": COPPER[2], "3": COPPER[3], "4": COPPER[4], "5": COPPER[5],
    }
    rows = [
        "................",
        "....kkkkkkk.....",
        "..kkNNNnnnBkk...",
        ".kNNnnkkknnBBk..",
        ".kNnnnkkknBBbk..",
        ".kkBnnnnnBBbkk..",
        "..0kkkkkkkkk0...",
        "..034554433210..",
        "..012332221100..",
        "..034554433210..",
        "..01233222110...",
        "..034554433344..",
        ".kkkkkkkkkkkk34.",
        ".kNNNnnnBBBbbk3.",
        "..kkBBBBbbbkk.23",
        "....kkkkkkk....2",
    ]
    canvas = Canvas()
    canvas.ascii(rows, legend)
    canvas.save("item/copper_wire")


# Anneaux d'une résistance 1 kΩ ±5 % (code à 4 anneaux, CEI 60062) :
# marron = 1, noir = 0, rouge = ×100, or = ±5 %  →  10 × 100 = 1000 Ω.
BAND_BROWN = ("#8a4a22", "#6b3414", "#48200a")
BAND_BLACK = ("#3a3a40", "#17171b", "#08080a")
BAND_RED = ("#f0483c", "#c81e1e", "#861014")
BAND_GOLD = ("#f2b632", "#c4830f", "#7d4d06")
RESISTOR_BODY = ("#f5e6c0", "#e0c795", "#b3905f")
RESISTOR_OUTLINE = "#5a3d20"


def resistor():
    """Résistance axiale en diagonale, anneaux perpendiculaires au corps.

    s = x − y avance le long du corps, t = x + y − 15 mesure l'écart à l'axe.
    """
    # Bornes en s (incluses) de chaque anneau, du 1er (bas gauche) au 4e (haut droit).
    bands = [(-7, -6, BAND_BROWN), (-4, -3, BAND_BLACK), (-1, 0, BAND_RED), (5, 6, BAND_GOLD)]
    canvas = Canvas()
    for y in range(16):
        for x in range(16):
            s, t = x - y, x + y - 15
            if abs(s) <= 9 and abs(t) <= 4 and abs(s) + abs(t) <= 11:
                tones, outline = RESISTOR_BODY, RESISTOR_OUTLINE
                for first, last, band in bands:
                    if first <= s <= last:
                        tones, outline = band, band[2]
                if t == 4 or s == -9:
                    canvas.px(x, y, outline)
                elif t == -4 or s == 9:
                    canvas.px(x, y, tones[2])
                else:
                    canvas.px(x, y, tones[0] if t <= -1 else tones[1] if t <= 1 else tones[2])
            elif t in (0, 1) and abs(s) > 9:
                canvas.px(x, y, STEEL[6] if t == 0 else STEEL[3])
    canvas.save("item/resistor")


def battery():
    """Pile cylindrique : borne + en laiton, haut cuivré, corps en acier sombre."""
    legend = {
        "k": INK, "a": BRASS[1], "b": BRASS[2], "c": BRASS[3], "d": BRASS[4], "e": BRASS[5],
        "0": COPPER[0], "1": COPPER[1], "2": COPPER[2], "3": COPPER[3], "4": COPPER[4], "5": COPPER[5],
        "S": STEEL[1], "s": STEEL[2], "m": STEEL[3], "l": STEEL[4], "L": STEEL[5],
        "W": IVORY[4], "w": IVORY[2],
    }
    rows = [
        "......kkkk......",
        ".....kedcbk.....",
        "...kkkcbbakkk...",
        "..k4554433322k..",
        "..k3444333221k..",
        "..k1333222110k..",
        "..k4543W32221k..",
        "..k4543W32221k..",
        "..k45WWWWW221k..",
        "..k4543W32221k..",
        "..k4543W32221k..",
        "..kdedccccbbak..",
        "..klLlmmmsssSk..",
        "..klLlmmmsssSk..",
        "..kmlmmmsssSSk..",
        "...kkkkkkkkkk...",
    ]
    canvas = Canvas()
    canvas.ascii(rows, legend)
    canvas.save("item/battery")


def multimeter():
    """Multimètre à aiguille : boîtier en bakélite, cadran ivoire, commutateur."""
    legend = {
        "k": BAKELITE[0], "b": BAKELITE[2], "B": BAKELITE[3], "n": BAKELITE[4], "N": BAKELITE[5],
        "g": BRASS[1], "G": BRASS[3], "Y": BRASS[5],
        "i": IVORY[1], "I": IVORY[3], "W": IVORY[4], "x": INK,
        "r": RED[2], "R": RED[3], "s": STEEL[1], "S": STEEL[4],
    }
    rows = [
        "..kkkkkkkkkkkk..",
        ".kNNNNNNNNNNnBk.",
        ".kNggggggggggBk.",
        ".kNgWWxWWxWIgBk.",
        ".kNgxWWWWRWxgBk.",
        ".kNgWWWWRWWIgBk.",
        ".kNgIIIRIIIigBk.",
        ".kNggggggggggBk.",
        ".knBBBkkkkBBbbk.",
        ".knBBkYGGgkBbbk.",
        ".knBBkGxGgkBbbk.",
        ".knBBkGGxgkBbbk.",
        ".knRRBkkkkBSSbk.",
        ".knRrBBBBbbSsbk.",
        ".kBbbbbbbbbbbbk.",
        "..kkkkkkkkkkkk..",
    ]
    canvas = Canvas()
    canvas.ascii(rows, legend)
    canvas.save("item/multimeter")


def schematic_plan():
    """Bleu d'architecte au coin corné, avec le symbole d'une diode."""
    legend = {
        "k": BLUEPRINT[0], "d": BLUEPRINT[1], "b": BLUEPRINT[2], "g": BLUEPRINT[3], "f": BLUEPRINT[4],
        "W": IVORY[4], "w": IVORY[2],
    }
    rows = [
        "................",
        ".kkkkkkkkkkkk...",
        ".kggggggggggfk..",
        ".kgbbbbbbbbbffk.",
        ".kgbbbbbbbbbbdk.",
        ".kgbbWbbbbWbbdk.",
        ".kgbbWWbbbWbbdk.",
        ".kgbbWWWbbWbbdk.",
        ".kgWWWWWWWWWWdk.",
        ".kgbbWWWbbWbbdk.",
        ".kgbbWWbbbWbbdk.",
        ".kgbbWbbbbWbbdk.",
        ".kgbbbbbbbbbbdk.",
        ".kgbbbbbwwwwbdk.",
        ".kdddddddddddddk",
        "..kkkkkkkkkkkkk.",
    ]
    canvas = Canvas()
    canvas.ascii(rows, legend)
    canvas.save("item/schematic_plan")


def logic_plan():
    """Même plan corné que schematic_plan, en vert, avec une porte ET."""
    legend = {
        "k": PHOSPHOR[0], "d": PHOSPHOR[1], "b": PHOSPHOR[2], "g": PHOSPHOR[3], "f": PHOSPHOR[4],
        "W": IVORY[4], "w": IVORY[2],
    }
    rows = [
        "................",
        ".kkkkkkkkkkkk...",
        ".kggggggggggfk..",
        ".kgbbbbbbbbbffk.",
        ".kgbbWWWWbbbbdk.",
        ".kgWWWbbbWbbbdk.",
        ".kgbbWbbbbWbbdk.",
        ".kgbbWbbbbWWWdk.",
        ".kgbbWbbbbWbbdk.",
        ".kgWWWbbbWbbbdk.",
        ".kgbbWWWWbbbbdk.",
        ".kgbbbbbbbbbbdk.",
        ".kgbbbbbbbbbbdk.",
        ".kgbbbbbwwwwbdk.",
        ".kdddddddddddddk",
        "..kkkkkkkkkkkkk.",
    ]
    canvas = Canvas()
    canvas.ascii(rows, legend)
    canvas.save("item/logic_plan")


def invention_sheet():
    """Fiche technique ivoire : porte ET, lignes de texte et cachet rouge."""
    legend = {
        "k": IVORY[0], "i": IVORY[2], "I": IVORY[3], "W": IVORY[4], "t": IVORY[1],
        "x": INK, "r": RED[2], "R": RED[3], "o": RED[4],
    }
    rows = [
        "..kkkkkkkkkkk...",
        "..kWWWWWWWWWIk..",
        "..kWxxxxxxWWIik.",
        "..kWWWWWWWWWWIk.",
        "..kWWxxxxWWWWIk.",
        "..kxxxWWWxWWWIk.",
        "..kWWxWWWWxWWIk.",
        "..kWWxWWWWxxxIk.",
        "..kWWxWWWWxWWIk.",
        "..kxxxWWWxWWWIk.",
        "..kWWxxxxWWWWIk.",
        "..kWWWWWWWrrrIk.",
        "..kWtttttrRRWrk.",
        "..kWWWWWWrWRWrk.",
        "..kWttttIrRWRrk.",
        "..kkkkkkkkrrrk..",
    ]
    canvas = Canvas()
    canvas.ascii(rows, legend)
    canvas.save("item/invention_sheet")


# ----------------------------------------------------------- composants discrets

def capacitor():
    """Électrolytique radial : gaine bleue, bande claire « − » à droite, patte + longue."""
    legend = {
        "k": INK, "d": BLUEPRINT[0], "1": BLUEPRINT[1], "2": BLUEPRINT[2], "3": BLUEPRINT[3], "4": BLUEPRINT[4],
        "a": STEEL[6], "s": STEEL[5], "t": STEEL[3], "I": IVORY[3], "i": IVORY[2],
    }
    rows = [
        "....kkkkkkkk....",
        "...kaaataaaak...",
        "...kattttttsk...",
        "...kssstsssk k..",
        "...k4332IIIik...",
        "...k4322IIIik...",
        "...k4322kkkik...",
        "...k4322IIIik...",
        "...k4322IIIik...",
        "...k3221kkkik...",
        "...k2211IIIik...",
        "....kkkkkkkk....",
        ".....at..at.....",
        ".....at..at.....",
        ".....at.........",
        ".....at.........",
    ]
    rows[3] = "...kssstssssk..."
    canvas = Canvas()
    canvas.ascii(rows, legend)
    canvas.save("item/capacitor")


def inductor():
    """Tore de ferrite bobiné : spires de cuivre autour d'un anneau, deux sorties."""
    canvas = Canvas()
    for y in range(14):
        for x in range(16):
            dx, dy = x - 7.5, y - 6.5
            r = math.hypot(dx, dy)
            if not 2.0 <= r <= 7.0:
                continue
            turn = math.atan2(dy, dx) / (2 * math.pi) * 10 % 1
            light = dx + dy < 0
            if r > 6.2 or r < 2.8:
                color = COPPER[0] if turn < 0.6 else INK
            elif turn < 0.6:
                color = COPPER[5 if light and turn < 0.3 else 4 if light else 3 if turn < 0.3 else 2]
            else:
                color = STEEL[2 if light else 1]
            canvas.px(x, y, color)
    for x in (5, 9):
        canvas.vline(x, 13, 3, COPPER[4])
        canvas.vline(x + 1, 13, 3, COPPER[1])
    canvas.save("item/inductor")


def switch():
    """Interrupteur à levier : levier chromé incliné, canon fileté, boîtier rouge, cosses."""
    legend = {
        "k": INK, "a": STEEL[6], "s": STEEL[5], "t": STEEL[3], "u": STEEL[2],
        "r": RED[1], "R": RED[2], "o": RED[3], "O": RED[4], "g": BRASS[3], "G": BRASS[1],
    }
    rows = [
        "..........kkkk..",
        ".........kaaatk.",
        ".........kasttk.",
        "........kastkk..",
        ".......kastk....",
        "......kastk.....",
        "....kkkastkkk...",
        "....kaaaaaatk...",
        "....ksstsstuk...",
        "..kkkkkkkkkkkk..",
        "..kOOOOOOOOork..",
        "..koRRRRRRRRrk..",
        "..koRRRRRRRRrk..",
        "..kkkkkkkkkkkk..",
        "...gG..gG..gG...",
        "...gG..gG..gG...",
    ]
    canvas = Canvas()
    canvas.ascii(rows, legend)
    canvas.save("item/switch")


def diode():
    """DO-35 couché : verre orangé, large anneau noir côté cathode (à droite)."""
    legend = {
        "k": RED[0], "r": RED[2], "o": GLOW[1], "O": GLOW[2], "y": GLOW[3], "W": GLOW[5],
        "x": INK, "X": STEEL[3], "a": STEEL[6], "t": STEEL[3],
    }
    rows = [
        "....kkkkkxxk....",
        "...kyyyyyXXyk...",
        "...kyWWWyXXyk...",
        "aaakOOOOOxxOkaaa",
        "tttkOrrOOxxOkttt",
        "...korroOxxok...",
        "...kooooOxxok...",
        "....kkkkkxxk....",
    ]
    canvas = Canvas()
    canvas.ascii(rows, legend, y0=4)
    canvas.save("item/diode")


def to92(name, symbol):
    """Boîtier TO-92 vu côté face plate, trois pattes ; le symbole occupe la face (10×7)."""
    canvas = Canvas()
    canvas.rect(2, 1, 12, 11, INK)
    for x, y in ((2, 1), (3, 1), (2, 2), (12, 1), (13, 1), (13, 2)):
        canvas.px(x, y, INK, 0)
    for x, y in ((3, 2), (12, 2)):
        canvas.px(x, y, INK)
    canvas.rect(3, 3, 10, 8, STEEL[1])
    canvas.rect(4, 2, 8, 1, STEEL[3])
    canvas.hline(3, 11, 10, INK)
    for x in (3, 7, 11):
        canvas.vline(x, 12, 4, STEEL[6])
        canvas.vline(x + 1, 12, 4, STEEL[3])
    rows, legend = symbol
    canvas.ascii(rows, legend, x0=3, y0=3)
    canvas.save(f"item/{name}")


def bipolar_transistors():
    """Barre de base à gauche et grosse flèche : sortante (NPN) ou entrante (PNP)."""
    legend = {"W": IVORY[4]}
    to92("npn", (["W.........",
                  "W....W....",
                  "W....WW...",
                  "WWWWWWWWW.",
                  "W....WW...",
                  "W....W....",
                  "W........."], legend))
    to92("pnp", (["W.........",
                  "W..W......",
                  "W.WW......",
                  "WWWWWWWWW.",
                  "W.WW......",
                  "W..W......",
                  "W........."], legend))


def mos_transistors():
    """Grille séparée du canal par un vide, puis pastille marquée N ou P."""
    for name, ramp, letter in (
            ("nmos", BLUEPRINT, ["W..W", "WW.W", "W.WW", "W..W", "W..W"]),
            ("pmos", RED, ["WWW.", "W..W", "WWW.", "W...", "W..."])):
        tone = ramp[2]
        rows = ["..W.bbbbbb"]
        rows += [f"W.W.b{line.replace('.', 'b')}b" for line in letter]
        rows += ["..W.bbbbbb"]
        to92(name, (rows, {"W": IVORY[4], "b": tone}))


def board(name, ramp, traces=None, holes=False):
    """Plaque 14×13 vue de dessus avec son épaisseur ; les étapes d'une même carte.

    ramp : (tranche, face, arête claire, contour). traces : couleur du cuivre.
    """
    edge, face, light, outline = ramp
    canvas = Canvas()
    canvas.rect(1, 1, 14, 14, outline)
    canvas.rect(2, 2, 12, 10, face)
    canvas.hline(2, 2, 12, light)
    canvas.vline(2, 2, 10, light)
    canvas.rect(2, 12, 12, 2, edge)
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        canvas.px(x, y, outline, 0)
    if traces:
        canvas.ascii([
            "oo....oooo..",
            "oo....o..o..",
            ".o....o..oo.",
            ".ooooooo....",
            "....o.......",
            "....o..ooooo",
            "oooooo.o....",
            "o......o..oo",
            "o..ooooo..oo",
        ], {"o": traces}, x0=2, y0=3)
    else:
        for x, y in ((5, 5), (6, 4), (10, 9), (11, 8), (4, 9)):     # reflets / fibres
            canvas.px(x, y, light)
    if holes:
        # Pastilles percées : un trou sombre cerclé de laiton aux extrémités des pistes.
        for x, y in ((2, 3), (12, 3), (12, 5), (2, 11), (12, 10), (6, 7)):
            canvas.px(x, y, INK)
            for dx, dy in ((1, 0), (0, 1)):
                if 2 <= x + dx <= 13 and 3 <= y + dy <= 11:
                    canvas.px(x + dx, y + dy, BRASS[5])
    canvas.save(f"item/{name}")


def circuit_boards():
    """Stratifié nu, cuivré, gravé puis percé (chaîne de fabrication du PCB)."""
    bare = ("#8f8a5c", "#cfd0a2", "#eef0c8", "#4a4730")
    board("laminate", bare)
    board("copper_clad", (bare[0], COPPER[3], COPPER[5], COPPER[0]))
    board("etched_board", bare, traces=COPPER[2])
    board("drilled_board", bare, traces=COPPER[2], holes=True)


if __name__ == "__main__":
    copper_wire()
    resistor()
    battery()
    multimeter()
    schematic_plan()
    logic_plan()
    invention_sheet()
    capacitor()
    inductor()
    switch()
    diode()
    bipolar_transistors()
    mos_transistors()
    circuit_boards()
