"""Icônes 16×16 de la phase 10 : panneaux de cartes à chaque étape, pochoir, pâte
à braser, bobines et puce QFP.

Usage : python3 art/make_item_textures_phase10.py
"""
from make_block_textures_phase10 import PASTE
from make_block_textures_phase5 import WHITE, disc
from make_item_textures_phase5 import icon
from pixelart import BAKELITE, BRASS, COPPER, INK, IVORY, PHOSPHOR, STEEL, Canvas

# (tranche, face, arête claire, contour) des trois supports successifs.
EPOXY = ("#8f8a5c", "#cfd0a2", "#eef0c8", "#4a4730")
CLAD = ("#8f8a5c", COPPER[3], COPPER[5], COPPER[0])
MASKED = ("#8f8a5c", PHOSPHOR[2], "#2a8a52", PHOSPHOR[0])

# Coins (x, y) des quatre cartes d'un panneau ; chacune fait 6×5.
CARDS = ((1, 2), (9, 2), (1, 8), (9, 8))

# Motif d'une carte : t = piste, p = plage (paire), trous aux quatre coins.
LAYOUT = ["......",
          ".pptp.",
          "...t..",
          ".ptpp.",
          "......"]
# Composants posés : K = circuit noir, b = passif beige.
PARTS = ["......",
         ".KK.b.",
         ".KK...",
         ".b.bb.",
         "......"]


def panel(name, ramp, traces=False, holes=False, paste=False, parts=False, solder=False):
    """Plaque de grand format vue de dessus, refendue en 2×2 cartes."""
    edge, face, light, outline = ramp
    canvas = Canvas()
    canvas.rect(0, 1, 16, 14, outline)
    canvas.rect(1, 2, 14, 11, face)
    canvas.rect(1, 13, 14, 1, edge)
    for x, y in ((0, 1), (15, 1), (0, 14), (15, 14)):
        canvas.px(x, y, outline, 0)
    # Lignes de découpe : une rainure sombre et sa lèvre éclairée.
    canvas.vline(7, 2, 11, outline)
    canvas.vline(8, 2, 11, light)
    canvas.hline(1, 7, 14, outline)
    canvas.px(8, 7, outline)
    for cx, cy in CARDS:
        canvas.hline(cx, cy, 6 if cx + 6 <= 15 else 5, light)
        if not (traces or paste or parts):
            canvas.px(cx + 1, cy + 2, light)
            canvas.px(cx + 4, cy + 3, light)
        for j, row in enumerate(LAYOUT):
            for i, char in enumerate(row):
                if traces and char in "tp":
                    canvas.px(cx + i, cy + j, COPPER[4] if char == "p" else COPPER[2])
                if paste and char == "p":
                    canvas.px(cx + i, cy + j, PASTE[3] if i % 2 else PASTE[2])
        if holes:
            for dx, dy in ((0, 1), (5, 1), (0, 4), (5, 4)):
                canvas.px(cx + dx, cy + dy, INK)
        if parts:
            for j, row in enumerate(PARTS):
                for i, char in enumerate(row):
                    if char == "K":
                        canvas.px(cx + i, cy + j, "#15161a")
                    elif char == "b":
                        canvas.px(cx + i, cy + j, IVORY[2])
            canvas.px(cx + 1, cy + 1, STEEL[4])
            if solder:
                # Soudures brillantes au pied des composants.
                for dx, dy in ((0, 1), (3, 1), (0, 2), (3, 2), (5, 1), (2, 3), (5, 3)):
                    canvas.px(cx + dx, cy + dy, "#ffffff" if (dx + dy) % 2 else STEEL[6])
    canvas.save(f"item/{name}")


def panels():
    panel("laminate_panel", EPOXY)
    panel("copper_clad_panel", CLAD)
    panel("etched_panel", MASKED, traces=True)
    panel("drilled_panel", MASKED, traces=True, holes=True)
    panel("pasted_panel", MASKED, traces=True, holes=True, paste=True)
    panel("populated_panel", MASKED, traces=True, holes=True, paste=True, parts=True)
    panel("assembled_panel", MASKED, traces=True, holes=True, parts=True, solder=True)


def stencil():
    """Feuille d'acier tendue dans un cadre d'aluminium."""
    canvas = Canvas()
    canvas.rect(0, 0, 16, 16, INK)
    canvas.rect(1, 1, 14, 14, STEEL[5])
    canvas.hline(1, 1, 14, "#ffffff")
    canvas.vline(1, 1, 14, "#ffffff")
    canvas.hline(2, 14, 13, STEEL[4])
    canvas.vline(14, 2, 13, STEEL[4])
    canvas.rect(3, 3, 10, 10, STEEL[3])
    canvas.rect(4, 4, 8, 8, STEEL[4])
    canvas.hline(4, 4, 8, STEEL[5])
    for x, y, w, h in ((5, 5, 2, 1), (8, 5, 1, 1), (10, 5, 1, 2), (5, 7, 1, 2), (7, 7, 2, 2),
                       (10, 8, 1, 1), (5, 10, 1, 1), (7, 10, 1, 1), (9, 10, 2, 1)):
        canvas.rect(x, y, w, h, INK)
    for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):
        canvas.px(x, y, INK, 0)
    canvas.save("item/stencil")


def solder_paste():
    """Pot ouvert de pâte grise, à étiquette verte."""
    icon("solder_paste", [
        "................",
        "................",
        "....kkkkkkkk....",
        "..kkcbbbbbbbkk..",
        ".kccbbaabbbbbbk.",
        ".kaaaaaaaaaaaak.",
        ".kkWWWWWWWWWWkk.",
        ".kWwwwwwwwwwwsk.",
        ".kGGGGGGGGGGggk.",
        ".kGHHHHHHHGGggk.",
        ".kGGGGGGGGGGggk.",
        ".kGHHHHGGGGGggk.",
        ".kWwwwwwwwwwwsk.",
        ".kkwwwwwwwwsskk.",
        "...kkkkkkkkkk...",
        "................",
    ], {"k": INK, "a": PASTE[0], "b": PASTE[2], "c": PASTE[3], "W": WHITE[4], "w": WHITE[2], "s": WHITE[1],
        "G": PHOSPHOR[2], "g": PHOSPHOR[1], "H": PHOSPHOR[4]})


def reel(canvas, x0, y0, size, loaded):
    """Bobine vue de face : flasque claire à fenêtres ; `loaded` : ruban noir enroulé."""
    def color(i, j, d):
        dx, dy = i + 0.5 - size / 2, j + 0.5 - size / 2
        if d > 0.93:
            return WHITE[0]
        if d > 0.74:
            return WHITE[4] if dx + dy < 0 else WHITE[2]
        if d < 0.14:
            return INK
        if d < 0.34:
            return WHITE[3] if dx + dy < 0 else WHITE[1]
        if abs(dx) < 1 or abs(dy) < 1:
            return WHITE[3]
        if loaded:
            return BAKELITE[2] if 0.55 < d < 0.64 else "#17181c"
        return None                                             # fenêtre vide

    disc(canvas, x0, y0, size, color)


def reels():
    canvas = Canvas()
    reel(canvas, 1, 1, 14, False)
    canvas.save("item/empty_reel")

    # La bobine chargée se tient en haut à gauche : le code dessine le composant en bas à droite.
    canvas = Canvas()
    reel(canvas, 0, 0, 13, True)
    canvas.hline(6, 12, 4, INK)                                # amorce du ruban
    canvas.hline(6, 13, 3, "#17181c")
    canvas.px(7, 13, BRASS[4])
    canvas.save("item/component_reel")


def chip_qfp():
    """Boîtier carré noir à broches sur les quatre côtés."""
    canvas = Canvas()
    for k in (4, 6, 8, 10):
        for x, y, dx, dy in ((k, 1, 0, 1), (k, 13, 0, 1), (1, k, 1, 0), (13, k, 1, 0)):
            canvas.px(x, y, STEEL[6])
            canvas.px(x + dx, y + dy, STEEL[4])
            canvas.px(x + (1 - dx), y + (1 - dy), STEEL[3])
    canvas.rect(3, 3, 10, 10, INK)
    canvas.rect(3, 3, 9, 9, "#22252b")
    canvas.hline(3, 3, 9, STEEL[3])
    canvas.vline(3, 3, 9, STEEL[3])
    canvas.px(4, 4, "#ffffff")                                  # repère de la broche 1
    canvas.hline(6, 6, 4, IVORY[2])
    canvas.hline(6, 8, 3, IVORY[1])
    canvas.save("item/chip_qfp")


def main():
    panels()
    stencil()
    solder_paste()
    reels()
    chip_qfp()


if __name__ == "__main__":
    main()
