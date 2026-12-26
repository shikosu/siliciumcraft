"""Fond de l'onglet des progrès, 16×16, répété à l'infini : un circuit imprimé sombre.

Usage : python3 art/make_advancement_background.py
"""
from pixelart import PHOSPHOR, Canvas


def circuit():
    """Les pistes sortent par un bord et rentrent par le bord opposé, à la même hauteur."""
    canvas = Canvas(fill="#0a2418")
    track, via = PHOSPHOR[1], "#1a4a34"
    canvas.hline(0, 3, 6, track)
    canvas.hline(11, 3, 5, track)
    canvas.vline(5, 3, 6, track)
    canvas.vline(11, 0, 4, track)
    canvas.vline(11, 12, 4, track)
    canvas.hline(5, 8, 5, track)
    canvas.hline(0, 12, 3, track)
    canvas.hline(8, 12, 8, track)
    for x, y in ((9, 8), (2, 12), (8, 12), (14, 7), (2, 7)):
        canvas.px(x, y, via)
    canvas.save("gui/advancements/circuit")


if __name__ == "__main__":
    circuit()
