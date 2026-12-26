"""Textures du banc de défis : le tableau d'affichage et le plan posé sur le pupitre.

Usage : python3 art/make_block_textures_challenges.py
Les zones dessinées ici sont reprises par make_models_challenges.py.
"""
from pixelart import BLUEPRINT, BRASS, COPPER, INK, PHOSPHOR, STEEL, Canvas

# Hauteur des barres de l'histogramme, en texels ; la dorée est celle du joueur.
BARS = (2, 5, 8, 6, 3, 1)
OWN_BAR = 1


def board():
    """Tableau en 32×32 (28×16 texels) : l'histogramme à gauche, le podium à droite."""
    canvas = Canvas(32, 32, fill=INK)
    canvas.bevel(0, 0, 28, 16, STEEL, base=3)
    canvas.rect(1, 1, 26, 14, PHOSPHOR[0])
    canvas.hline(3, 12, 13, PHOSPHOR[2])
    for k, height in enumerate(BARS):
        x = 3 + 2 * k
        canvas.vline(x, 12 - height, height, BRASS[4] if k == OWN_BAR else PHOSPHOR[3])
    # La référence : un trait bleu qui traverse l'histogramme.
    for y in range(3, 12, 2):
        canvas.px(14, y, BLUEPRINT[4])
    # Trois lignes de classement : or, argent, bronze.
    for row, color in enumerate((BRASS[4], STEEL[6], COPPER[3])):
        y = 3 + 4 * row
        canvas.rect(18, y, 2, 2, color)
        canvas.hline(21, y, 5 - row, PHOSPHOR[4])
        canvas.hline(21, y + 1, 5 - row, PHOSPHOR[2])
    canvas.save("block/challenge_bench_board")


def plan():
    """Plan bleu 8×5 : un cadre et un symbole d'amplificateur."""
    canvas = Canvas(fill=BLUEPRINT[2])
    canvas.rect(0, 0, 8, 5, BLUEPRINT[2])
    canvas.hline(0, 0, 8, BLUEPRINT[4])
    canvas.hline(0, 4, 8, BLUEPRINT[1])
    canvas.ascii(["..W...",
                  "WWWWWW",
                  "..W..."], {"W": BLUEPRINT[4]}, x0=1, y0=1)
    canvas.save("block/challenge_bench_plan")


def main():
    board()
    plan()


if __name__ == "__main__":
    main()
