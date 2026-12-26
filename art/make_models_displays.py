"""Modèles des afficheurs : un cube, façade au nord.

Usage : python3 art/make_models_displays.py
"""
from make_models import FACING_ROTATION, MOD, block_model, box, region, tex, write

SIDES = ("north", "south", "east", "west", "up", "down")


def display(name):
    lo, hi = (0, 0, 0), (16, 16, 16)
    textures = {"north": "#front", "south": "#back", "up": "#top", "down": "#top"}
    cube = {d: region(d, lo, hi, 0, 0, textures.get(d, "#side"), d) for d in SIDES}
    block_model(name, textures={
        "particle": tex("machine_side"), "front": tex(f"{name}_front"), "side": tex("machine_side"),
        "top": tex("machine_top"), "back": tex("machine_back")}, elements=[box(lo, hi, cube)])
    write(f"blockstates/{name}", {"variants": {
        f"facing={facing}": {"model": tex(name), "y": turn} if turn else {"model": tex(name)}
        for facing, turn in FACING_ROTATION.items()}})
    write(f"models/item/{name}", {"parent": f"{MOD}:block/{name}"})


def main():
    for name in ("seven_segment", "led_matrix"):
        display(name)


if __name__ == "__main__":
    main()
