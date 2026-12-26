"""Icône 16×16 du boîtier d'apprentissage du bras robotisé.

Usage : python3 art/make_item_textures_phase9.py
"""
from make_block_textures_phase9 import YELLOW
from make_item_textures_phase5 import icon
from make_item_textures_phase7 import LEGEND
from pixelart import PHOSPHOR


def teach_pendant():
    """Boîtier jaune et noir : écran, arrêt d'urgence rouge, touches et câble spiralé."""
    icon("teach_pendant", [
        "......kkkkkkkkk.",
        ".....kMMMMMMMMmk",
        ".....kMkkkkkkkmk",
        ".....kMkqQqqqkmk",
        ".....kMkqqqQqkmk",
        ".....kMkqQQqqkmk",
        ".....kMkkkkkkkmk",
        ".....kMxxxxxxxmk",
        ".....kMxaxaxrPmk",
        ".....kMxxxxxRrmk",
        ".....kMxaxaxxxmk",
        ".....kMxxxxxxxmk",
        ".....kmmmmmmmmzk",
        "..vv..kkkkkkkkk.",
        ".v..v.v.........",
        "v....vv.........",
    ], {**LEGEND, "M": YELLOW[3], "m": YELLOW[2], "z": YELLOW[1], "q": PHOSPHOR[1], "Q": PHOSPHOR[3]})


def main():
    teach_pendant()


if __name__ == "__main__":
    main()
