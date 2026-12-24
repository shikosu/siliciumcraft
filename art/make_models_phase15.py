"""Modèles du rack de synthé et du haut-parleur.

Usage : python3 art/make_models_phase15.py
Mêmes conventions que make_models.py : façade au nord ; vu de face, les x élevés sont à gauche.
Les 8 emplacements suivent block/RackGeometry : de 1 à 15 en partant de la gauche, de 2 à 14 en hauteur.
"""
from make_models import FACING_ROTATION, MOD, block_model, box, region, tex, write

SIDES = ("north", "south", "east", "west", "up", "down")
# Profondeur des emplacements, en saillie sur le fond ; demi-joint entre deux voisins.
DEPTH, GAP = 0.5, 0.125
SLOT_WIDTH, SLOT_HEIGHT = 3.5, 6


def faces(lo, hi, texture, names, u=0, v=0):
    return {d: region(d, lo, hi, u, v, texture) for d in names}


def slots():
    for row in range(2):
        for column in range(4):
            left = 1 + column * SLOT_WIDTH
            top = 14 - row * SLOT_HEIGHT
            lo = (16 - left - SLOT_WIDTH + GAP, top - SLOT_HEIGHT + GAP, 0)
            hi = (16 - left - GAP, top - GAP, DEPTH)
            yield box(lo, hi, faces(lo, hi, "#slot", ("north", "east", "west", "up", "down")))


def rack(name, lamp):
    lo, hi = (0, 0, DEPTH), (16, 16, 16)
    body = {d: region(d, lo, hi, 0, 0, texture, d) for d, texture in
            (("south", "#back"), ("east", "#side"), ("west", "#side"), ("up", "#top"), ("down", "#top"))}
    body["north"] = region("north", lo, hi, 0, 0, "#frame")
    elements = [box(lo, hi, body)]
    # Le cadre autour des emplacements : deux montants, deux traverses.
    for lo, hi in (((15, 2, 0), (16, 14, DEPTH)), ((0, 2, 0), (1, 14, DEPTH)),
                   ((0, 14, 0), (16, 16, DEPTH)), ((0, 0, DEPTH / 2), (16, 2, DEPTH))):
        outer = faces(lo, hi, "#side", SIDES[2:])
        outer["north"] = region("north", lo, hi, 16 - hi[0], 16 - hi[1], "#frame")
        elements.append(box(lo, hi, outer))
    elements.extend(slots())
    # Voyant sur la traverse du bas, à droite vu de face : il joue.
    lamp_lo, lamp_hi = (1.5, 0.5, 0), (2.5, 1.5, DEPTH / 2)
    elements.append(box(lamp_lo, lamp_hi, faces(lamp_lo, lamp_hi, "#lamp",
                                                ("north", "east", "west", "up", "down"))))
    block_model(name, textures={
        "particle": tex("machine_side"), "frame": tex("audio_rack_frame"), "slot": tex("audio_rack_slot"),
        "side": tex("machine_side"), "top": tex("machine_top"), "back": tex("machine_back"), "lamp": tex(lamp)},
        elements=elements)


def speaker():
    lo, hi = (0, 0, 0), (16, 16, 16)
    cube = {d: region(d, lo, hi, 0, 0, "#front" if d == "north" else "#side", d) for d in SIDES}
    block_model("audio_speaker", textures={
        "particle": tex("audio_speaker_side"), "front": tex("audio_speaker_front"),
        "side": tex("audio_speaker_side")}, elements=[box(lo, hi, cube)])


def rotated(model, turn):
    return {"model": tex(model), "y": turn} if turn else {"model": tex(model)}


def main():
    rack("audio_rack", "machine_lamp_off")
    rack("audio_rack_lit", "machine_lamp_on")
    speaker()
    write("blockstates/audio_rack", {"variants": {
        f"facing={facing},lit={str(lit).lower()}": rotated("audio_rack_lit" if lit else "audio_rack", turn)
        for facing, turn in FACING_ROTATION.items() for lit in (False, True)}})
    write("blockstates/audio_speaker", {"variants": {
        f"facing={facing}": rotated("audio_speaker", turn) for facing, turn in FACING_ROTATION.items()}})
    for name in ("audio_rack", "audio_speaker"):
        write(f"models/item/{name}", {"parent": f"{MOD}:block/{name}"})


if __name__ == "__main__":
    main()
