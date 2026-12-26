"""Icônes 16×16 de la phase 6 : les cinq cartes enfichables, la bande de
programme et le plan de macro.

Usage : python3 art/make_item_textures_phase6.py
"""
from make_item_textures_phase5 import icon
from pixelart import BAKELITE, BLUEPRINT, BRASS, COPPER, INK, IVORY, PHOSPHOR, RED, STEEL, UV, Canvas


def card(name, ramp, parts, legend):
    """Carte enfichable : équerre d'acier à gauche, plaque colorée, peigne doré.

    ramp : (contour, face, arête claire) ; parts : 7 lignes de 12 px (la face).
    """
    outline, face, light = ramp
    canvas = Canvas()
    # Plaque et son contour.
    canvas.rect(2, 2, 14, 10, outline)
    canvas.rect(3, 3, 12, 8, face)
    canvas.hline(3, 3, 12, light)
    assert all(len(row) == 12 for row in parts) and len(parts) == 7, name
    canvas.ascii(parts, legend, x0=3, y0=4)
    # Peigne : des dents d'or de 1 px séparées, sous un décrochement.
    canvas.rect(4, 12, 10, 3, outline)
    for x in range(4, 14, 2):
        canvas.vline(x, 12, 2, BRASS[4])
        canvas.px(x, 12, BRASS[5])
    # Équerre de fixation.
    canvas.vline(0, 1, 13, STEEL[1])
    canvas.vline(1, 1, 13, STEEL[6])
    canvas.hline(0, 0, 3, STEEL[1])
    canvas.px(1, 1, STEEL[4])
    canvas.save(f"item/{name}")


def cards():
    parts = {"k": INK, "d": STEEL[1], "s": STEEL[3], "S": STEEL[6], "o": BRASS[3], "O": BRASS[5],
             "i": IVORY[3], "w": IVORY[4], "u": UV[4], "U": UV[5], "r": RED[3], "c": COPPER[3], "C": COPPER[5],
             "b": BLUEPRINT[3], "B": BLUEPRINT[4], "g": PHOSPHOR[3], "n": BAKELITE[0]}
    # Processeur : un grand boîtier carré à capot doré.
    card("cpu_card", (PHOSPHOR[0], PHOSPHOR[2], PHOSPHOR[3]), [
        "..kkkkkkk...",
        "..kOOOOok.i.",
        "c.kOooook...",
        "..kOoOook.i.",
        "c.kOooook...",
        "..koooook.i.",
        "..kkkkkkk...",
    ], parts)
    # Mémoire vive : quatre puces noires identiques en rang.
    card("ram_card", (BLUEPRINT[0], BLUEPRINT[2], BLUEPRINT[3]), [
        "............",
        "Sk.Sk.Sk.Sk.",
        "dk.dk.dk.dk.",
        "dk.dk.dk.dk.",
        "dk.dk.dk.dk.",
        "............",
        "c.c.c.c.c.c.",
    ], parts)
    # Mémoire morte : une grande EPROM à fenêtre de quartz et son étiquette.
    card("rom_card", (BAKELITE[0], BAKELITE[3], BAKELITE[5]), [
        ".S.S.S.S....",
        "kkkkkkkkk...",
        "kddUUudddkii",
        "kddUuuddk.ww",
        "kdduuudddkii",
        "kkkkkkkkk...",
        ".S.S.S.S....",
    ], parts)
    # Entrées / sorties : connecteurs qui débordent à droite, petit circuit.
    card("io_card", (UV[0], UV[1], UV[2]), [
        "........SSSS",
        ".kkkk...SkkS",
        ".kddk...SSSS",
        ".kkkk.......",
        "........SSSS",
        ".i.i.i..SkkS",
        "........SSSS",
    ], parts)
    # Alimentation : bobine torique et deux gros condensateurs.
    card("power_card", (RED[0], RED[2], RED[3]), [
        ".CCC..SS.SS.",
        "CcccC.SsSSsS",
        "Cc.cC.ssSsss",
        "Cc.cC.bbSbbS".replace("S", "."),
        "CcccC.bB.bB.",
        ".CCC..bB.bB.",
        "............",
    ], parts)


def program_tape():
    """Rouleau de bande perforée dont le bout se déroule vers le bas à droite."""
    icon("program_tape", [
        "................",
        "....kkkkk.......",
        "..kkwwwwwkk.....",
        "..kwwiiiiiwk....",
        ".kwwikkkkiiik...",
        ".kwiikbbkiiik...",
        ".kwiikbbkiiik...",
        ".kwiikkkkiiik...",
        "..kiiiiiiiikkkk.",
        "..kkiiiiikkwwwwk",
        "....kkkkk.kwhwik",
        "...........kiiik",
        "..........kwwhwk",
        "..........kwhik.",
        "..........kiiik.",
        "..........kkkk..",
    ], {"k": IVORY[0], "w": IVORY[4], "i": IVORY[2], "h": BAKELITE[1], "b": BAKELITE[2]})


def macro_plan():
    """Même plan corné que les autres, en violet : une matrice de cellules identiques."""
    legend = {"k": UV[0], "d": UV[1], "b": UV[2], "g": UV[3], "f": UV[4], "W": IVORY[4], "w": IVORY[2]}
    icon("macro_plan", [
        "................",
        ".kkkkkkkkkkkk...",
        ".kggggggggggfk..",
        ".kgbbbbbbbbbffk.",
        ".kgWWbWWbWWbbdk.",
        ".kgWWwWWwWWbbdk.",
        ".kgbwbbwbbwbbdk.",
        ".kgWWbWWbWWbbdk.",
        ".kgWWwWWwWWbbdk.",
        ".kgbwbbwbbwbbdk.",
        ".kgWWbWWbWWbbdk.",
        ".kgWWwWWwWWbbdk.",
        ".kgbbbbbbbbbbdk.",
        ".kgbbbbbwwwwbdk.",
        ".kdddddddddddddk",
        "..kkkkkkkkkkkkk.",
    ], legend)


def main():
    cards()
    program_tape()
    macro_plan()


if __name__ == "__main__":
    main()
