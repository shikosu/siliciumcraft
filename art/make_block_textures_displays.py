"""Façades éteintes des afficheurs (16×16 ; 32×32 pour la matrice) : les LED allumées sont dessinées par le jeu.

Usage : python3 art/make_block_textures_displays.py
"""
from pixelart import INK, RED, STEEL, Canvas

# Rectangles (u0, v0, u1, v1) des segments a à g et du point, v vers le haut : ceux de DisplayRenderer.java.
SEGMENTS = ((5, 12, 10, 14), (10, 9, 12, 12), (10, 4, 12, 7), (5, 2, 10, 4),
            (3, 4, 5, 7), (3, 9, 5, 12), (5, 7, 10, 9), (13, 2, 15, 4))


def seven_segment():
    """Verre fumé, segments éteints à peine visibles."""
    canvas = Canvas(fill=INK)
    for u0, v0, u1, v1 in SEGMENTS:
        canvas.rect(u0, 16 - v1, u1 - u0, v1 - v0, RED[0])
    return canvas


def matrix():
    """64 points éteints sur 32×32, sans cadre : deux blocs voisins se raccordent. Chaque point occupe les 3 premiers
    pixels de sa case de 4, comme la LED allumée dessinée par le jeu."""
    canvas = Canvas(32, 32, fill=INK)
    for y in range(0, 32, 4):
        for x in range(0, 32, 4):
            canvas.rect(x, y, 3, 3, RED[0])
    return canvas


def main():
    seven_segment().save("block/seven_segment_front")
    matrix().save("block/led_matrix_front")


if __name__ == "__main__":
    main()
