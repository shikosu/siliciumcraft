"""Textures des blocs de la phase 6 : châssis, terminal, programmateur de ROM et
banc de certification.

Usage : python3 art/make_block_textures_phase6.py
Les zones dessinées ici sont reprises par make_models_phase6.py.
"""
from make_block_textures import _grid_port
from make_block_textures_phase5 import disc
from pixelart import BAKELITE, BLUEPRINT, BRASS, INK, IVORY, PHOSPHOR, RED, STEEL, UV, Canvas

# Teinte de l'étiquette de chaque carte du rack, de gauche à droite vu de face.
# Ce sont les couleurs des plaques des items correspondants.
CARD_TAGS = (RED[3], PHOSPHOR[3], BLUEPRINT[3], BRASS[4], UV[3], IVORY[3])


# --------------------------------------------------------------------- châssis

def chassis():
    # Tôle extérieure sombre : cadre biseauté, ouïes et vis. Lue par les flancs.
    canvas = Canvas(fill=STEEL[3])
    canvas.bevel(0, 0, 16, 16, STEEL, base=3, up=2, down=2)
    for x in (4, 7, 10):
        canvas.vline(x, 4, 8, STEEL[1])
        canvas.vline(x + 1, 4, 8, STEEL[4])
    canvas.save("block/chassis_side")

    # Façade du cadre : traverses haute et basse avec leurs rails perforés.
    canvas = Canvas(fill=STEEL[4])
    canvas.bevel(0, 0, 16, 16, STEEL, base=4, up=2, down=2)
    for y in (2, 13):                              # rails de guidage (lignes visibles)
        for x in range(2, 14, 2):
            canvas.px(x, y, INK)
    canvas.save("block/chassis_front")

    # Dos : la prise réseau au centre de la face, comme sur les machines.
    canvas = Canvas(fill=STEEL[3])
    canvas.bevel(0, 0, 16, 16, STEEL, base=3, up=2, down=2)
    canvas.rect(2, 2, 12, 12, STEEL[2])
    _grid_port(canvas)
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        canvas.rivet(x, y, BRASS, base=3)
    canvas.save("block/chassis_back")

    # Fond de panier : presque noir, avec les quatre bus horizontaux.
    canvas = Canvas(fill=STEEL[0])
    for y, color in ((4, BRASS[2]), (7, BRASS[1]), (10, BRASS[2]), (13, RED[1])):
        canvas.hline(0, y, 16, color)
    canvas.save("block/chassis_inside")

    # Six plaques avant de 1,5 × 10 px, une tous les 2 px : (2k, 0).
    for name, lit in (("chassis_cards", False), ("chassis_cards_on", True)):
        canvas = Canvas(fill=STEEL[5])
        for k, tag in enumerate(CARD_TAGS):
            x = 2 * k
            canvas.vline(x, 0, 10, STEEL[6])
            canvas.vline(x + 1, 0, 10, STEEL[4])
            canvas.rect(x, 1, 2, 2, tag)           # étiquette de couleur
            for y in (6, 7):                       # témoins d'activité
                on = lit and (k + y) % 3 != 0
                canvas.px(x, y, PHOSPHOR[4] if on else STEEL[2])
            canvas.px(x, 4, STEEL[2])
        canvas.save(f"block/{name}")

    # Connecteur de broches 10×10 : boîtier noir, liseré d'acier et neuf broches
    # dorées isolées (un pixel noir entre elles).
    canvas = Canvas(fill=STEEL[1])
    canvas.bevel(0, 0, 10, 10, STEEL, base=3, up=2, down=2)
    canvas.rect(1, 1, 8, 8, INK)
    for x in (2, 5, 7):
        for y in (2, 5, 7):
            canvas.px(x, y, BRASS[5])
    for x, y in ((2, 2), (7, 7)):
        canvas.px(x, y, BRASS[3])
    canvas.save("block/chassis_port")


# -------------------------------------------------------------------- terminal

def terminal():
    # Écran en 32×32 (22×16 texels utiles) : verre éteint avec reflet ; allumé,
    # des lignes de texte d'un texel et le curseur.
    for name, lit in (("terminal_screen", False), ("terminal_screen_on", True)):
        canvas = Canvas(32, 32, fill=PHOSPHOR[0])
        for x, y in ((0, 0), (21, 0), (0, 15), (21, 15)):   # coins arrondis du tube
            canvas.px(x, y, INK)
        if lit:
            canvas.rect(1, 1, 20, 14, "#0a2618")
            for y, words in ((2, ((2, 5), (8, 3), (12, 6))), (4, ((2, 2), (5, 7))),
                             (6, ((4, 4), (9, 2), (12, 5))), (8, ((4, 6), (11, 4))),
                             (10, ((2, 3),)), (12, ((2, 1), (4, 1)))):
                for x, w in words:
                    canvas.hline(x, y, w, PHOSPHOR[3])
            canvas.rect(6, 11, 2, 3, PHOSPHOR[4])           # curseur
        else:
            canvas.hline(3, 2, 6, STEEL[2])
            canvas.hline(2, 3, 2, STEEL[3])
            canvas.vline(2, 4, 4, STEEL[2])
        canvas.save(f"block/{name}")

    # Dessus du clavier en 32×32 (24×8 texels) : rangées de touches claires
    # décalées, touche « retour » ambrée et barre d'espace.
    canvas = Canvas(32, 32, fill=STEEL[1])
    for row in range(3):
        for x in range(1 + row, 21 + row, 2):
            canvas.px(x, 2 * row, STEEL[6])
            canvas.px(x, 2 * row + 1, STEEL[4])
    canvas.rect(22, 2, 2, 3, BRASS[4])
    canvas.hline(7, 6, 10, STEEL[6])
    canvas.hline(7, 7, 10, STEEL[4])
    canvas.save("block/terminal_keys")

    # Plastique ivoire à ouïes, pour le dessus du moniteur et la bosse du tube.
    canvas = Canvas(fill=IVORY[2])
    canvas.hline(0, 0, 16, IVORY[3])
    canvas.vline(0, 0, 16, IVORY[3])
    for y in (2, 4):
        canvas.hline(2, y, 8, IVORY[0])
    canvas.save("block/terminal_vent")


# ------------------------------------------------------- programmateur de ROM

def rom_burner():
    # Dessus du pupitre 16×14 : tôle avec liseré, grille d'aération et marquages.
    canvas = Canvas(fill=STEEL[4])
    canvas.bevel(0, 0, 16, 14, STEEL, base=4, up=2, down=2)
    canvas.hline(9, 8, 5, STEEL[6])
    for x in range(2, 7, 2):
        canvas.vline(x, 2, 5, STEEL[1])
    canvas.save("block/rom_burner_top")

    # Façade 16×5 : bande d'accent orange et cartouche.
    canvas = Canvas(fill=STEEL[3])
    canvas.bevel(0, 0, 16, 5, STEEL, base=3, up=2, down=2)
    canvas.hline(1, 1, 14, "#d3700f")
    canvas.rect(6, 2, 4, 2, IVORY[2])
    canvas.hline(7, 2, 2, IVORY[0])
    canvas.save("block/rom_burner_front")

    # Support ZIF 7×6 : corps vert, deux rangées de contacts autour de la gorge.
    canvas = Canvas(fill=PHOSPHOR[3])
    canvas.bevel(0, 0, 7, 6, PHOSPHOR, base=3, up=1, down=1)
    canvas.rect(1, 2, 5, 2, PHOSPHOR[1])
    for x in range(1, 6, 2):
        for y in (1, 4):
            canvas.px(x, y, INK)
    canvas.save("block/rom_burner_zif")

    # EPROM 5×4 : céramique noire, fenêtre de quartz sur la puce.
    canvas = Canvas(fill=STEEL[1])
    canvas.hline(0, 0, 5, STEEL[3])
    canvas.rect(1, 1, 3, 2, UV[4])
    canvas.px(1, 1, UV[5])
    canvas.px(3, 2, BRASS[4])
    canvas.save("block/rom_burner_chip")

    # Bande perforée tendue entre les bobines (10×2) : papier crème et trous.
    canvas = Canvas(fill=IVORY[3])
    canvas.hline(0, 0, 16, IVORY[4])
    for x in range(0, 16, 2):
        canvas.px(x, 1, BAKELITE[1])
    canvas.save("block/rom_burner_tape")

    # Bout de bande posé sur le pupitre, en 32×32 (4×15 texels) : deux pistes de
    # trous autour de la ligne d'entraînement.
    canvas = Canvas(32, 32, fill=IVORY[3])
    canvas.vline(0, 0, 32, IVORY[4])
    for y, columns in enumerate(("1", "13", "3", "13", "1", "1", "3", "13")):
        for x in columns:
            canvas.px(int(x) - 1 if x == "1" else int(x), 2 * y, BAKELITE[1])
    canvas.save("block/rom_burner_tape_tail")

    # Bobine ronde en 32×32 (12×12 texels, découpe) : flasque d'acier à trois
    # lumières qui laissent voir la bande enroulée.
    canvas = Canvas(32, 32)

    def reel(i, j, d):
        if d > 0.84:
            return STEEL[6] if i + j < 11 else STEEL[4]
        if d < 0.34:
            return STEEL[5]
        spoke = i in (5, 6) and j < 6 or j - 5 == abs(i - 5.5) - 0.5
        if spoke:
            return STEEL[5]
        return IVORY[2] if d > 0.56 else IVORY[1]

    disc(canvas, 0, 0, 12, reel)
    canvas.save("block/rom_burner_reel")


# -------------------------------------------------------- banc de certification

def certification_bench():
    # Écran d'oscilloscope en 32×32 (12×8 texels) : graticule éteint, puis un
    # signal carré d'un texel.
    for name, lit in (("certification_bench_scope", False), ("certification_bench_scope_on", True)):
        canvas = Canvas(32, 32, fill=PHOSPHOR[0])
        for x in range(2, 12, 3):
            for y in (1, 4, 6):
                canvas.px(x, y, PHOSPHOR[1])
        if lit:
            canvas.ascii(["WWWW....WWWW",
                          "W..W....W..W",
                          "W..W....W..W",
                          "W..WWWWWW..W"], {"W": PHOSPHOR[4]}, y0=2)
        else:
            canvas.hline(1, 1, 3, STEEL[2])
        canvas.save(f"block/{name}")

    # Voyant de résultat 5×5 : verre bombé, un seul reflet en haut à gauche.
    for name, ramp in (("certification_bench_lamp", (PHOSPHOR[1], PHOSPHOR[1], PHOSPHOR[2])),
                       ("certification_bench_lamp_on", (PHOSPHOR[3], "#5fe892", PHOSPHOR[4]))):
        canvas = Canvas(fill=ramp[0])
        canvas.rect(1, 1, 3, 3, ramp[1])
        canvas.px(1, 1, ramp[2])
        canvas.save(f"block/{name}")

    # Carte sous test 6×6 : verte, pistes et pastilles dorées.
    canvas = Canvas(fill=PHOSPHOR[2])
    canvas.bevel(0, 0, 6, 6, PHOSPHOR, base=2)
    for k in (1, 3):
        canvas.px(0, k + 1, BRASS[5])
        canvas.px(5, k, BRASS[5])
        canvas.px(k + 1, 0, BRASS[4])
        canvas.px(k, 5, BRASS[4])
    canvas.save("block/certification_bench_board")


def main():
    chassis()
    terminal()
    rom_burner()
    certification_bench()


if __name__ == "__main__":
    main()
