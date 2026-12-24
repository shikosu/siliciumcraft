"""Icônes du module de rack et du câble audio (16×16 et modèles).

Usage : python3 art/make_item_textures_phase16.py
"""
from make_item_textures_phase5 import icon
from make_item_textures_phase7 import LEGEND
from make_models import MOD, write


def rack_module():
    """Façade en aluminium : deux vis, un bouton et deux jacks, la carte derrière."""
    icon("rack_module", [
        "................",
        "....kkkkkkk.....",
        "....kaaaaasgg...",
        "....kaksssagg...",
        "....kassssagg...",
        "....ksxxxsagg...",
        "....kxWvvxsgg...",
        "....kxvvvxsgg...",
        "....ksxxxssgg...",
        "....ksssssagg...",
        "....ksGsGsagg...",
        "....ksxsxssgg...",
        "....ksssssagg...",
        "....ksksssagg...",
        "....kkkkkkk.....",
        "................",
    ], LEGEND)


def audio_cable():
    """Cordon lové et ses deux fiches en laiton."""
    icon("audio_cable", [
        "................",
        ".....kkkkkk.....",
        "...kkRRRRRRkk...",
        "..kRRkkkkkkRRk..",
        "..kRk......kRk..",
        "..kRk......kRk..",
        "..kRk......kRk..",
        "..kRRk....kRRk..",
        "...kRRkkkkRRk...",
        "...kkkkkkkkkk...",
        "..kvvk....kvvk..",
        "..kvvk....kvvk..",
        "..kYGk....kYGk..",
        "...kGk....kGk...",
        "...kYk....kYk...",
        "....k......k....",
    ], LEGEND)


def main():
    for draw in (rack_module, audio_cable):
        draw()
        write(f"models/item/{draw.__name__}", {"parent": "minecraft:item/generated",
                                              "textures": {"layer0": f"{MOD}:item/{draw.__name__}"}})


if __name__ == "__main__":
    main()
