"""Textures des blocs de la phase 11 (industrie, livraison 3) : inséreuse et
machine à vague.

Usage : python3 art/make_block_textures_phase11.py
Les zones dessinées ici sont reprises par make_models_phase11.py.
"""
from make_block_textures_phase10 import screen
from make_block_textures_phase9 import animated
from pixelart import BLUEPRINT, BRASS, COPPER, GLASS, GLOW, PHOSPHOR, STEEL, UV, Canvas

# Étain-plomb : figé (mat, grisâtre) puis fondu (miroir).
SOLDER_COLD = ["#565b63", "#6c727b", "#828892", "#979da6"]
SOLDER_HOT = ["#66768c", "#93a3b8", "#cbd8e6", "#ffffff"]
GREEN = ["#14582c", "#1f8a42", "#35b85c"]
WAVE_FRAMES = 4


def stripes():
    """Bandeaux de façade : violet (inséreuse) et vert (machine à vague)."""
    for name, ramp in (("inserter_violet", (UV[1], UV[2], UV[3])), ("wave_green", GREEN)):
        canvas = Canvas(fill=ramp[1])
        canvas.hline(0, 0, 16, ramp[2])
        canvas.save(f"block/{name}")


def relay():
    """Relais de face (4×3 lus) : capot bleu translucide, bobine cuivre, broches."""
    canvas = Canvas(fill=BLUEPRINT[3])
    canvas.ascii(["hhhh",
                  "bccs",
                  "bCCs"], {"h": BLUEPRINT[4], "b": BLUEPRINT[3], "s": BLUEPRINT[2],
                            "c": COPPER[4], "C": COPPER[2]})
    canvas.save("block/inserter_relay")


def transformer():
    """Tôles empilées du transformateur (rayures) et son bobinage cuivre."""
    canvas = Canvas(fill=STEEL[4])
    for y in range(0, 16, 2):
        canvas.hline(0, y, 16, STEEL[6] if y == 0 else STEEL[5])
    canvas.save("block/inserter_iron_core")
    canvas = Canvas(fill=COPPER[3])
    canvas.hline(0, 0, 16, COPPER[5])
    for x in range(1, 16, 2):
        canvas.vline(x, 1, 15, COPPER[2])
    canvas.save("block/inserter_winding")


def vacuum_tube():
    """Ampoule de tube à vide (4×6 lus, découpe) : dôme, reflet, plaque et filament."""
    canvas = Canvas()
    canvas.ascii([".gg.",
                  "gwhg",
                  "waag",
                  "waag",
                  "hooh",
                  "sbbs"], {"w": GLASS[4], "h": GLASS[2], "g": GLASS[1], "a": STEEL[2], "o": GLOW[2],
                            "s": STEEL[5], "b": BRASS[3]})
    canvas.save("block/inserter_tube")


def inserter_screens():
    """Écran 7×3 : trois composants suivis de leur jauge."""
    def draw(c):
        for x, tone in ((0, 4), (3, 3), (6, 4)):
            c.px(x, 0, PHOSPHOR[tone])
        c.hline(0, 2, 4, PHOSPHOR[3])
        c.hline(4, 2, 3, PHOSPHOR[2])

    screen("inserter_screen", 7, 3, draw)


def solder_frame(shift, ramp, moving):
    """Surface de soudure : des reflets obliques qui glissent quand le bain coule."""
    canvas = Canvas(fill=ramp[1])
    for y in range(16):
        for x in range(16):
            phase = (x + 2 * y + shift * 2) % 8
            if phase == 0:
                canvas.px(x, y, ramp[3 if moving else 2])
            elif phase == 1:
                canvas.px(x, y, ramp[2])
            elif phase in (4, 5):
                canvas.px(x, y, ramp[0])
    return canvas


def crest_frame(shift):
    """Flanc de la vague : arête blanche et filets qui ruissellent."""
    canvas = Canvas(fill=SOLDER_HOT[2])
    canvas.hline(0, 0, 16, SOLDER_HOT[3])
    canvas.hline(0, 2, 16, SOLDER_HOT[0])
    for x in range(16):
        for y in range(1, 16):
            if y == 2:
                continue
            phase = (y - shift + (x // 2) * 3) % 4
            if x % 3 == 1 and phase < 2:
                canvas.px(x, y, SOLDER_HOT[1])
            elif phase == 3:
                canvas.px(x, y, SOLDER_HOT[3])
    return canvas


def solder():
    """Bain et vague : figés (mats), ou liquides et animés."""
    solder_frame(0, SOLDER_COLD, False).save("block/wave_bath")
    cold = Canvas(fill=SOLDER_COLD[2])
    cold.hline(0, 0, 16, SOLDER_COLD[3])
    for x, y in ((1, 2), (5, 1), (8, 3), (12, 2), (3, 4), (10, 5), (14, 4)):
        cold.px(x, y, SOLDER_COLD[1])
    cold.save("block/wave_crest")
    animation = {"frametime": 3}
    animated("wave_bath_on", [solder_frame(k, SOLDER_HOT, True) for k in range(WAVE_FRAMES)], animation)
    animated("wave_crest_on", [crest_frame(k) for k in range(WAVE_FRAMES)], animation)


def display():
    """Afficheur à sept segments : « 255 » (température du bain, en °C)."""
    digits = ["###.###.###",
              "..#.#...#..",
              "###.###.###",
              "#.....#...#",
              "###.###.###"]
    for suffix, tone, back in (("", "#3a1a10", "#160a08"), ("_on", GLOW[2], "#2a0d05")):
        canvas = Canvas(fill=back)
        for y, row in enumerate(digits):
            for x, char in enumerate(row):
                if char == "#":
                    canvas.px(x, y, tone)
        canvas.save(f"block/wave_display{suffix}")


def main():
    stripes()
    relay()
    transformer()
    vacuum_tube()
    inserter_screens()
    solder()
    display()


if __name__ == "__main__":
    main()
