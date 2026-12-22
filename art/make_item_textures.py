"""Textures 16×16 des items : fil de cuivre, résistance, pile, multimètre,
plan électronique, fiche d'invention.

Usage : python3 art/make_item_textures.py
"""
from pixelart import PHOSPHOR, BAKELITE, BLUEPRINT, BRASS, COPPER, INK, IVORY, RED, STEEL, Canvas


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


if __name__ == "__main__":
    copper_wire()
    resistor()
    battery()
    multimeter()
    schematic_plan()
    logic_plan()
    invention_sheet()
