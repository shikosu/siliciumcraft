"""Textures des blocs de la phase 7 : bobineuse, pompe à vide et contacteur.

Usage : python3 art/make_block_textures_phase7.py
Les zones dessinées ici sont reprises par make_models_phase7.py.
"""
from pixelart import BRASS, COPPER, INK, IVORY, RED, Canvas


def turns(name, horizontal):
    """Spires de fil émaillé : une spire tous les 2 px (claire puis sombre).

    horizontal : bobine à axe vertical (spires vues comme des lignes) ; sinon
    bobine sur une broche horizontale (spires en colonnes).
    """
    canvas = Canvas(fill=COPPER[3])
    for k in range(16):
        color = COPPER[4] if k % 2 == 0 else COPPER[1]
        if horizontal:
            canvas.hline(0, k, 16, color)
        else:
            canvas.vline(k, 0, 16, color)
    canvas.save(f"block/{name}")


def gauge():
    """Cadran rond 5×5 (découpe) : lunette en laiton et aiguille.

    Au repos l'aiguille pointe à droite (pression atmosphérique) ; en marche
    elle est passée à gauche (vide).
    """
    for name, tip in (("vacuum_pump_gauge", (3, 1)), ("vacuum_pump_gauge_on", (1, 1))):
        canvas = Canvas()
        canvas.ascii([".aaa.",
                      "aWWWc",
                      "aWWWc",
                      "arWWc",
                      ".ccc."],
                     {"a": BRASS[5], "c": BRASS[2], "W": IVORY[4], "r": RED[3]})
        for x, y in ((2, 2), tip):
            canvas.px(x, y, INK)
        canvas.save(f"block/{name}")


def main():
    turns("coil_winder_turns", horizontal=False)
    turns("coil_winder_spool", horizontal=True)
    gauge()


if __name__ == "__main__":
    main()
