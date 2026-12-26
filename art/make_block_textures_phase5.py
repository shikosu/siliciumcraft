"""Textures des blocs de la phase 5 : machines de la chaîne silicium, caisson de
filtration, groupe électrogène et calques d'armure de la combinaison.

Usage : python3 art/make_block_textures_phase5.py
Les zones des atlas sont reprises par make_models_phase5.py.
"""
from make_block_textures import material
from pixelart import BLUEPRINT, BRASS, COPPER, GLASS, GLOW, INK, IVORY, PHOSPHOR, RED, STEEL, UV, Canvas

# Matériaux propres à la phase 5 : blanc des capots, silicium, bleu des bouteilles.
WHITE = ["#5f6672", "#8d95a1", "#bcc3cc", "#dde2e8", "#f4f7fa"]
SILICON = ["#1c2230", "#333d52", "#51607a", "#7c8ca6", "#b4c2d6", "#e6eef8"]


def materials():
    grain = ((3, 2), (9, 3), (5, 6), (12, 8), (2, 10), (8, 12), (4, 14))
    material("machine_white", WHITE, 3, ((2, 7), (9, 12)))
    material("machine_blue", BLUEPRINT, 2, grain)
    material("machine_ivory", IVORY, 2, grain)

    # Silicium monocristallin : stries de croissance horizontales, reflet vertical.
    canvas = Canvas(fill=SILICON[2])
    for y in range(1, 16, 2):
        canvas.hline(0, y, 16, SILICON[3])
    for x in (2, 9):
        canvas.vline(x, 0, 16, SILICON[4])
    canvas.hline(0, 0, 16, SILICON[4])
    canvas.save("block/machine_silicon")

    # Spire chauffante au rouge et bain de silicium en fusion.
    # Pas d'arête claire : les spires font moins d'un pixel et ne liraient qu'elle.
    canvas = Canvas(fill=RED[3])
    for x in range(2, 16, 3):
        canvas.px(x, 2, RED[4])
        canvas.px(x + 1, 5, GLOW[2])
    canvas.save("block/machine_red_hot")

    canvas = Canvas(fill=GLOW[2])
    canvas.rect(1, 1, 4, 4, GLOW[3])
    canvas.rect(2, 2, 2, 2, GLOW[5])
    for x, y in ((0, 0), (5, 1), (1, 5), (5, 5), (8, 3), (3, 9)):
        canvas.px(x, y, GLOW[1])
    canvas.save("block/machine_melt")


def disc(canvas, x0, y0, size, color_of):
    """Disque inscrit dans un carré de `size` px ; color_of(dx, dy, r) → couleur ou None."""
    r = size / 2
    for j in range(size):
        for i in range(size):
            dx, dy = i + 0.5 - r, j + 0.5 - r
            d = (dx * dx + dy * dy) ** 0.5
            if d <= r + 0.1:
                color = color_of(i, j, d / r)
                if color:
                    canvas.px(x0 + i, y0 + j, color)


def wafer_colors(size):
    """Wafer poli : bord clair et bandes irisées en diagonale."""
    bands = (SILICON[3], SILICON[4], "#8fd8c8", SILICON[4], "#b79ae8", SILICON[3], "#e8cf8a", SILICON[3])

    def color(i, j, d):
        if d > 0.78:
            return SILICON[5] if i + j < size else SILICON[2]
        return bands[(i + j) * 8 // (2 * size - 1)]
    return color


def discs():
    """Atlas découpé (cutout) : (0,0) wafer 10 px ; (10,0) wafer 6 px ;
    (0,10) hublot éteint 6 px ; (6,10) hublot à plasma 6 px."""
    canvas = Canvas()
    disc(canvas, 0, 0, 10, wafer_colors(10))
    canvas.hline(3, 9, 4, INK, 0)                 # méplat d'orientation
    disc(canvas, 10, 0, 6, wafer_colors(6))

    def porthole(lit):
        def color(i, j, d):
            if d > 0.66:
                return BRASS[5] if i + j < 5 else BRASS[2]
            if lit:
                return UV[5] if (i, j) in ((2, 2), (3, 3)) else UV[4] if d < 0.45 else UV[3]
            return GLASS[2] if (i, j) == (2, 2) else INK
        return color

    disc(canvas, 0, 10, 6, porthole(False))
    disc(canvas, 6, 10, 6, porthole(True))
    canvas.save("block/machine_discs")


def quartz_and_mask():
    """Tube de quartz (surtout vide : on voit à travers) et masque chromé."""
    canvas = Canvas()
    canvas.hline(0, 0, 16, GLASS[4])              # génératrice haute, reflet
    canvas.hline(0, 6, 16, GLASS[1])              # génératrice basse
    canvas.vline(0, 0, 7, GLASS[3])               # lèvre de l'ouverture
    canvas.save("block/machine_quartz")

    # Lame de scie 10×10 : acier clair, jante crantée, flasque et axe.
    canvas = Canvas()

    def blade(i, j, d):
        if d > 0.8:                               # dents
            return "#ffffff" if (i + j) % 2 else STEEL[4]
        if d < 0.2:
            return INK
        if d < 0.45:
            return BRASS[4]
        return STEEL[6]

    disc(canvas, 0, 0, 10, blade)
    canvas.save("block/machine_blade")

    # Masque 10×10 : cadre en laiton, motif de chrome, le reste est transparent.
    canvas = Canvas()
    for k in range(10):
        for x, y in ((k, 0), (k, 9), (0, k), (9, k)):
            canvas.px(x, y, BRASS[4] if x == 0 or y == 0 else BRASS[2])
    for x, y, w, h in ((2, 2, 3, 1), (2, 2, 1, 3), (6, 2, 2, 2), (4, 5, 4, 1), (2, 6, 2, 2), (6, 6, 1, 2)):
        canvas.rect(x, y, w, h, STEEL[5])
    canvas.save("block/machine_mask")


def tester_screen():
    """Écran 8×6 du testeur : éteint, puis cartographie de puces bonnes et mauvaises."""
    for name, lit in (("chip_tester_screen", False), ("chip_tester_screen_on", True)):
        canvas = Canvas(fill=PHOSPHOR[0])
        canvas.rect(0, 0, 8, 6, PHOSPHOR[1] if lit else PHOSPHOR[0])
        if lit:
            for y, row in enumerate(("..gggg..", ".ggrggg.", ".gggggg.", ".gggrgg.", "..gggg..")):
                canvas.ascii([row], {"g": PHOSPHOR[3], "r": RED[3]}, y0=y)
            canvas.hline(1, 5, 4, PHOSPHOR[4])
        else:
            canvas.px(1, 1, GLASS[1])
            canvas.px(2, 1, GLASS[0])
            canvas.px(1, 2, GLASS[0])
        canvas.save(f"block/{name}")


# ------------------------------------------------------- caisson de filtration

def clean_room_filter():
    # Flanc : tôle blanche, joint de panneau, cadre bas sombre et vis.
    canvas = Canvas(fill=WHITE[2])
    canvas.bevel(0, 0, 16, 16, WHITE, base=2, up=2, down=1)
    canvas.hline(1, 5, 14, WHITE[1])
    canvas.hline(1, 6, 14, WHITE[4])
    canvas.bevel(0, 12, 16, 4, STEEL, base=4, up=2, down=2)
    for x in (2, 12):
        canvas.rivet(x, 2, STEEL, base=4)
        canvas.rivet(x, 13, STEEL, base=3)
    canvas.save("block/clean_room_filter_side")
    # Façade : la même tôle avec son voyant, éteint ou allumé.
    for name, lamp, shine in (("clean_room_filter_front", PHOSPHOR[1], PHOSPHOR[2]),
                              ("clean_room_filter_front_on", PHOSPHOR[3], PHOSPHOR[4])):
        front = Canvas()
        front.img.paste(canvas.img)
        front.rect(5, 8, 6, 3, STEEL[1])
        front.rect(6, 8, 4, 2, lamp)
        front.px(6, 8, shine)
        front.px(7, 8, shine)
        front.save(f"block/{name}")

    # Dessus : reprise d'air ronde (pales du ventilateur sous une grille en croix).
    canvas = Canvas(fill=WHITE[2])
    canvas.bevel(0, 0, 16, 16, WHITE, base=2, up=2, down=1)

    def fan(i, j, d):
        if d > 0.84:
            return STEEL[5]
        if i in (5, 6) or j in (5, 6):
            return STEEL[4]
        return INK if (i < 6) != (j < 6) else STEEL[2]

    disc(canvas, 2, 2, 12, fan)
    canvas.rect(7, 7, 2, 2, BRASS[4])
    canvas.save("block/clean_room_filter_top")

    # Média filtrant 14×14 vu de dessous : lamelles ; en marche, air éclairé.
    for name, tones in (("clean_room_filter_grille", (STEEL[2], STEEL[4], STEEL[6])),
                        ("clean_room_filter_grille_on", (BLUEPRINT[3], GLASS[3], GLASS[4]))):
        canvas = Canvas(fill=tones[1])
        for y in range(16):
            canvas.hline(0, y, 16, tones[(2, 1, 0)[y % 3]])
        for x in (4, 9):
            canvas.vline(x, 0, 16, STEEL[3])
        canvas.save(f"block/{name}")


# ------------------------------------------------------------ groupe électrogène

def combustion_generator():
    """Porte du foyer 8×7 : éteinte (cendres), allumée (flammes derrière la grille)."""
    for name, lit in (("combustion_generator_door", False), ("combustion_generator_door_on", True)):
        canvas = Canvas(fill=STEEL[2])
        canvas.bevel(0, 0, 8, 7, STEEL, base=2, up=2, down=1)
        if lit:
            canvas.ascii([".oyyyo", "oyyWyo", "yyWWyy", "yWWWyy"], {"o": GLOW[1], "y": GLOW[3], "W": GLOW[5]},
                         x0=1, y0=1)
            canvas.hline(1, 5, 6, GLOW[2])
        else:
            canvas.rect(1, 1, 6, 5, INK)
            canvas.hline(1, 5, 6, STEEL[3])
            canvas.px(2, 5, STEEL[5])
            canvas.px(5, 5, STEEL[4])
        for x in (2, 5):                              # barreaux
            canvas.vline(x, 1, 5, STEEL[1])
        canvas.save(f"block/{name}")


# -------------------------------------------------------------- armure (64×32)

SUIT = dict(zip("abcde", WHITE))


def box_uv(u, v, w, h, d):
    """Zones (x, y, largeur, hauteur) d'un pavé du modèle humanoïde."""
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
            "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}


HEAD, BODY, ARM, LEG = box_uv(0, 0, 8, 8, 8), box_uv(16, 16, 8, 12, 4), box_uv(40, 16, 4, 12, 4), box_uv(0, 16, 4, 12, 4)


def cloth(canvas, rect, rows=None):
    """Toile blanche : ourlet clair en haut, ombre en bas ; rows = (début, fin) partiels."""
    x, y, w, h = rect
    first, last = rows or (0, h)
    y, h = y + first, last - first
    canvas.rect(x, y, w, h, SUIT["d"])
    canvas.hline(x, y, w, SUIT["e"])
    canvas.hline(x, y + h - 1, w, SUIT["c"])
    canvas.vline(x, y, h, SUIT["e"])
    canvas.vline(x + w - 1, y, h, SUIT["c"])


def armor_layers():
    layer = Canvas(64, 32)
    # Cagoule intégrale.
    for name, rect in HEAD.items():
        cloth(layer, rect)
    x, y, _, _ = HEAD["front"]
    layer.rect(x, y + 2, 8, 4, STEEL[2])                      # joint de visière
    layer.rect(x + 1, y + 3, 6, 2, BLUEPRINT[3])
    layer.hline(x + 1, y + 3, 6, BLUEPRINT[4])
    layer.px(x + 1, y + 3, GLASS[4])
    layer.px(x + 2, y + 3, GLASS[3])
    layer.hline(x + 2, y + 6, 4, SUIT["b"])                   # masque respiratoire
    layer.hline(x + 3, y + 7, 2, SUIT["b"])
    for side, column in (("right", 7), ("left", 0)):          # visière qui déborde sur les côtés
        x, y, _, _ = HEAD[side]
        layer.vline(x + column, y + 2, 4, STEEL[2])
    # Veste : fermeture éclair, col, badge, ceinture.
    for rect in BODY.values():
        cloth(layer, rect)
    x, y, _, _ = BODY["front"]
    layer.vline(x + 3, y, 12, STEEL[4])
    layer.vline(x + 4, y, 12, SUIT["b"])
    layer.hline(x + 2, y, 4, SUIT["b"])
    layer.rect(x + 5, y + 2, 2, 2, BLUEPRINT[3])
    for side in ("front", "back", "right", "left"):
        x, y, w, _ = BODY[side]
        layer.hline(x, y + 9, w, SUIT["b"])
    # Manches et gants.
    for name, rect in ARM.items():
        cloth(layer, rect)
    for side in ("front", "back", "right", "left"):
        x, y, w, _ = ARM[side]
        layer.hline(x, y + 8, w, SUIT["b"])
        layer.rect(x, y + 9, w, 3, BLUEPRINT[2])
        layer.hline(x, y + 9, w, BLUEPRINT[4])
    x, y, w, h = ARM["bottom"]
    layer.rect(x, y, w, h, BLUEPRINT[1])
    # Surbottes : le bas des jambes seulement.
    for side in ("front", "back", "right", "left"):
        cloth(layer, LEG[side], (7, 12))
        x, y, w, _ = LEG[side]
        layer.hline(x, y + 8, w, BLUEPRINT[3])
        layer.hline(x, y + 11, w, STEEL[3])
    x, y, w, h = LEG["bottom"]
    layer.rect(x, y, w, h, STEEL[3])
    layer.save("models/armor/clean_suit_layer_1")

    layer = Canvas(64, 32)
    # Pantalon : taille (bas du torse) et jambes entières.
    for side in ("front", "back", "right", "left"):
        cloth(layer, BODY[side], (8, 12))
        x, y, w, _ = BODY[side]
        layer.hline(x, y + 9, w, SUIT["b"])
        cloth(layer, LEG[side])
        x, y, w, _ = LEG[side]
        layer.hline(x, y + 5, w, SUIT["c"])
        layer.hline(x, y + 6, w, SUIT["e"])
    x, y, w, h = BODY["bottom"]
    layer.rect(x, y, w, h, SUIT["c"])
    layer.save("models/armor/clean_suit_layer_2")


def main():
    materials()
    discs()
    quartz_and_mask()
    tester_screen()
    clean_room_filter()
    combustion_generator()
    armor_layers()


if __name__ == "__main__":
    main()
