"""Icônes des capteurs (photorésistance, thermistance) et leurs modèles.

Usage : python3 art/make_item_textures_sensors.py
"""
from make_item_textures_phase5 import icon
from make_item_textures_phase7 import LEGEND
from make_models import MOD, write


def ldr():
    """Pastille claire sous verre, piste orange en serpentin, deux pattes."""
    icon("ldr", [
        "................",
        ".....kkkkkk.....",
        "....kWWWWWWk....",
        "...kW4444444k...",
        "..kWWWWWWWW4Wk..",
        "..kW44444444Wk..",
        "..kW4WWWWWWWWk..",
        "..kW44444444Wk..",
        "...kWWWWWWW4k...",
        "....kI4444Ik....",
        ".....kkkkkk.....",
        "......a..a......",
        "......s..s......",
        "......s..s......",
        "......t..t......",
        "................",
    ], LEGEND)


def thermistor():
    """Perle de céramique noire enrobée, repère rouge, pattes écartées."""
    icon("thermistor", [
        "................",
        "................",
        "......kkkk......",
        ".....kBnnBk.....",
        "....kBnNnBBk....",
        "....kBnnBBbk....",
        "....kBRRRRbk....",
        ".....kBBBbk.....",
        "......kbbk......",
        ".....a....a.....",
        ".....s....s.....",
        "....s......s....",
        "....s......s....",
        "....t......t....",
        "................",
        "................",
    ], LEGEND)


def main():
    for draw in (ldr, thermistor):
        draw()
        write(f"models/item/{draw.__name__}", {"parent": "minecraft:item/generated",
                                              "textures": {"layer0": f"{MOD}:item/{draw.__name__}"}})


if __name__ == "__main__":
    main()
