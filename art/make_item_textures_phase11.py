"""Icônes 16×16 de la phase 11 : panneau à composants traversants (inséré puis
passé à la vague) et barre de soudure.

Usage : python3 art/make_item_textures_phase11.py
"""
from PIL import Image

from common import TEXTURES_DIR
from make_item_textures_phase10 import CARDS, MASKED, panel
from make_item_textures_phase5 import icon
from pixelart import BAKELITE, BLUEPRINT, COPPER, GLASS, GLOW, INK, STEEL, Canvas


def relay(canvas, x, y):
    """Relais 4×3 : capot bleu à reflet, bobine visible."""
    canvas.ascii(["hhhb",
                  "bcCb",
                  "kkkk"], {"h": BLUEPRINT[4], "b": BLUEPRINT[3], "c": COPPER[4], "C": COPPER[3], "k": INK}, x, y)


def tube(canvas, x, y):
    """Tube à vide debout 4×3 : ampoule arrondie, filament, culot de bakélite."""
    canvas.ascii([".gg.",
                  "wogg",
                  "kkkk"], {"w": GLASS[4], "g": GLASS[2], "o": GLOW[2], "k": BAKELITE[1]}, x, y)


def through_hole_panel(name, soldered):
    """Le panneau soudé en surface, plus un gros composant par carte."""
    panel(name, MASKED, traces=True, holes=True, parts=True, solder=True)
    canvas = Canvas()
    canvas.img = Image.open(TEXTURES_DIR / "item" / f"{name}.png").convert("RGBA")
    # Deux relais et deux tubes en diagonale, à cheval sur le haut de chaque carte.
    for index, (cx, cy) in enumerate(CARDS):
        if index in (0, 3):
            relay(canvas, cx + 1, cy)
            feet, row = (cx + 1, cx + 4), cy + 3
        else:
            tube(canvas, cx + 1, cy)
            feet, row = (cx + 1, cx + 5), cy + 3
        for x in feet:
            if soldered:
                # Cône de soudure : éclat blanc et pied argenté.
                canvas.px(x, row, "#ffffff")
                canvas.px(x, row + 1, STEEL[6])
            else:
                canvas.px(x, row, COPPER[1])                   # patte nue
    if soldered:
        # Liseré étamé sur les bords : le panneau se reconnaît même en petit.
        canvas.hline(1, 2, 6, STEEL[6])
        canvas.hline(9, 2, 6, STEEL[6])
        for x in range(2, 15, 3):
            canvas.px(x, 13, "#ffffff")
    canvas.save(f"item/{name}")


def solder_bar():
    """Lingot long et fin, couché en diagonale."""
    icon("solder_bar", [
        "................",
        "................",
        "............kk..",
        "..........kkaak.",
        ".........kaaabk.",
        "........kaaabck.",
        ".......kaaabcck.",
        "......kaaabcck..",
        ".....kaaabcck...",
        "....kaaabcck....",
        "...kaaabcck.....",
        "..kaaabcck......",
        ".kddabcck.......",
        ".kddddck........",
        "..kkkkk.........",
        "................",
    ], {"k": INK, "a": "#eef3f8", "b": "#b9c2cd", "c": "#828c99", "d": "#a0aab6"})


def main():
    through_hole_panel("inserted_panel", False)
    through_hole_panel("wave_soldered_panel", True)
    solder_bar()


if __name__ == "__main__":
    main()
