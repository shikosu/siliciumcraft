"""Textures des blocs de la phase 12 (industrie, livraison 4) : ligne de gravure
et perceuse multibroche.

Usage : python3 art/make_block_textures_phase12.py
Les zones dessinées ici sont reprises par make_models_phase12.py.
"""
from make_block_textures_phase10 import screen
from make_block_textures_phase9 import animated
from pixelart import BRASS, PHOSPHOR, STEEL, UV, Canvas

# PVC des cuves, presque blanc : nettement plus clair que la tôle des autres machines.
PVC = ["#8f979c", "#b9c1c5", "#dde3e4", "#f3f7f6"]
TEAL = ["#08666c", "#0d9aa0", "#19c6c6", "#8cf0ea"]
# Chlorure de cuivre (vert-bleu) et eau de rinçage.
ETCHANT = ["#07453f", "#0c7565", "#17a98a", "#8df0c4"]
WATER = ["#3f7fae", "#63a9d6", "#9fd8f2", "#f0fcff"]
ORANGE = ["#8a3500", "#c65208", "#f5781a", "#ffb469"]
# Granit noir du socle de perçage.
GRANITE = ["#1b1d21", "#2c2f35", "#3b3f46", "#6f757e"]
FRAMES = 4


def flat(name, ramp):
    """Bandeau : d'un pixel de haut, il ne montre que la première ligne."""
    canvas = Canvas(fill=ramp[1])
    canvas.hline(0, 0, 16, ramp[2])
    canvas.save(f"block/{name}")


def pvc():
    """PVC soudé : arête haute claire et cordon de soudure, sans couture verticale."""
    canvas = Canvas(fill=PVC[2])
    canvas.hline(0, 0, 16, PVC[3])
    canvas.hline(0, 8, 16, PVC[1])
    canvas.save("block/etch_pvc")


def inner():
    """Intérieur sombre des cuves, derrière les rideaux de gouttes."""
    canvas = Canvas(fill="#23363a")
    for x in range(1, 16, 4):
        canvas.vline(x, 0, 16, "#2f474c")
    canvas.save("block/etch_inner")


def bath_frame(shift, ramp, moving):
    """Hublot (10×6 lus, au plus) : deux rangées d'air, la surface, puis le liquide."""
    canvas = Canvas(fill=ramp[1])
    canvas.rect(0, 0, 16, 2, "#1c2b30")
    canvas.hline(0, 2, 16, ramp[3])
    canvas.hline(0, 5, 16, ramp[0])
    if moving:
        for x in range(16):
            if (x + shift) % 4 == 0:
                canvas.px(x, 2, ramp[2])
        for x in (1, 4, 7, 9):                     # gouttes qui tombent des buses
            canvas.px(x, (shift + x) % FRAMES // 2, ramp[3])
        for x, start in ((2, 0), (6, 2), (8, 1)):  # bulles qui remontent
            canvas.px(x, 5 - (start + shift) % 3, ramp[2])
    else:
        canvas.px(1, 3, ramp[2])
        canvas.px(2, 3, ramp[2])
    return canvas


def spray_frame(shift, tone, light):
    """Gouttes en chute (16×3 lus, découpe)."""
    canvas = Canvas()
    for x in range(0, 16, 2):
        phase = (shift + (x // 2) * 3) % FRAMES
        for y in range(phase % 2 + (phase // 2), 16, 3):
            canvas.px(x + phase % 2, y, light if (x + y) % 3 == 0 else tone)
    return canvas


def liquids():
    animation = {"frametime": 2}
    for name, ramp in (("etch_bath", ETCHANT), ("etch_rinse", WATER)):
        bath_frame(0, ramp, False).save(f"block/{name}")
        animated(f"{name}_on", [bath_frame(k, ramp, True) for k in range(FRAMES)], animation)
    animated("etch_spray_on", [spray_frame(k, ETCHANT[2], ETCHANT[3]) for k in range(FRAMES)], animation)
    animated("etch_water_on", [spray_frame(k, WATER[2], WATER[3]) for k in range(FRAMES)], animation)


def uv_slit():
    """Fente d'insolation : tube éteint, puis violet vif."""
    canvas = Canvas(fill=UV[0])
    canvas.hline(0, 0, 16, UV[1])
    canvas.save("block/etch_uv")
    canvas = Canvas(fill=UV[3])
    canvas.hline(0, 0, 16, UV[4])
    for x in range(2, 16, 4):
        canvas.px(x, 0, UV[5])
    canvas.save("block/etch_uv_on")


def warning():
    """Pictogramme « rayonnement UV » 4×4 : triangle noir sur fond jaune."""
    canvas = Canvas(fill="#f2c318")
    canvas.ascii(["....",
                  ".kk.",
                  "kkkk",
                  "...."], {"k": "#17181c"})
    canvas.save("block/etch_warning")


def granite():
    canvas = Canvas(fill=GRANITE[2])
    for y in range(16):
        for x in range(16):
            noise = (x * 7 + y * 13 + x * y * 3) % 17
            if noise in (0, 1):
                canvas.px(x, y, GRANITE[1])
            elif noise == 5:
                canvas.px(x, y, GRANITE[3])
            elif noise == 9:
                canvas.px(x, y, GRANITE[0])
    canvas.hline(0, 0, 16, GRANITE[3])
    canvas.save("block/drill_granite")


def hose():
    """Flexible d'aspiration annelé (gris, anneaux d'un pixel)."""
    canvas = Canvas(fill=STEEL[4])
    for y in range(0, 16, 2):
        canvas.hline(0, y, 16, STEEL[6])
        canvas.hline(0, y + 1, 16, STEEL[3])
    canvas.save("block/drill_hose")


def drill_screen():
    """Écran 6×4 : plan de perçage (les trous) et avancement."""
    def draw(c):
        for x, y in ((0, 0), (2, 0), (5, 0), (1, 1), (4, 1), (0, 2), (3, 2), (5, 2)):
            c.px(x, y, PHOSPHOR[4])
        c.hline(0, 3, 4, PHOSPHOR[3])
        c.hline(4, 3, 2, PHOSPHOR[2])

    screen("drill_screen", 6, 4, draw)


def magazine_back():
    """Fond du magasin : mousse noire et repères dorés sous chaque logement."""
    canvas = Canvas(fill="#101115")
    for x in range(1, 16, 2):
        canvas.px(x, 2, BRASS[2])
    canvas.save("block/drill_magazine")


def main():
    pvc()
    flat("etch_teal", TEAL)
    flat("drill_orange", ORANGE)
    inner()
    liquids()
    uv_slit()
    warning()
    granite()
    hose()
    drill_screen()
    magazine_back()


if __name__ == "__main__":
    main()
