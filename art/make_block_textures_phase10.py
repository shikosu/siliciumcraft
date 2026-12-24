"""Textures des blocs de la phase 10 (industrie, livraison 2) : machines de la
ligne de cartes, poste de supervision, embobineuse et câble réseau.

Usage : python3 art/make_block_textures_phase10.py
Les zones dessinées ici sont reprises par make_models_phase10.py.
"""
from make_block_textures_phase5 import WHITE
from make_block_textures_phase9 import RUBBER, YELLOW, animated
from pixelart import BLUEPRINT, BRASS, COPPER, GLASS, GLOW, INK, PHOSPHOR, RED, STEEL, Canvas

# Gris mat de la pâte à braser.
PASTE = ["#4a4d55", "#686c75", "#868a93", "#a5a9b0"]


def panel():
    """Tôle laquée claire du bâti : seule l'arête haute est marquée, pour que deux
    cases voisines se raccordent sans couture verticale."""
    canvas = Canvas(fill=WHITE[2])
    canvas.hline(0, 0, 16, WHITE[3])
    for x, y in ((2, 3), (9, 2), (5, 7), (12, 9), (3, 12), (10, 13)):
        canvas.hline(x, y, 3, "#b4bbc5")
    canvas.save("block/line_panel")


def bed():
    """Convoyeur interne vu de dessus (u = x, v = z − 3) : deux courroies de rive
    et, entre elles, des galets sur fond sombre. Pas de 4 px : aucune couture."""
    canvas = Canvas(fill=STEEL[1])
    for y in (0, 8):
        canvas.rect(0, y, 16, 2, RUBBER[2])
        for x in range(0, 16, 4):
            canvas.vline(x, y, 2, RUBBER[3])
            canvas.vline(x + 1, y, 2, RUBBER[0])
    for x in range(1, 16, 4):
        canvas.vline(x, 3, 4, STEEL[3])
        canvas.vline(x + 1, 3, 4, STEEL[0])
    canvas.save("block/line_bed")


def glass():
    """Vitre découpée : transparente, quelques reflets en biais."""
    canvas = Canvas()
    for x, y, n in ((1, 3, 3), (9, 4, 4), (13, 2, 2)):
        for k in range(n):
            canvas.px(x + n - 1 - k, y - n + 1 + k + 1, GLASS[3])
    canvas.px(4, 2, GLASS[4])
    canvas.save("block/line_glass")


def net_port():
    """Prise informatique 4×4 : carré sombre à liseré jaune, deux contacts dorés."""
    canvas = Canvas(fill=STEEL[1])
    canvas.rect(0, 0, 4, 4, YELLOW[3])
    canvas.hline(0, 0, 4, YELLOW[4])
    canvas.vline(0, 0, 4, YELLOW[4])
    canvas.rect(1, 1, 2, 2, INK)
    canvas.px(1, 2, BRASS[4])
    canvas.px(2, 2, BRASS[3])
    canvas.save("block/net_port")


def lights():
    """Rampe d'éclairage intérieur, éteinte puis allumée."""
    for name, base, spot in (("line_light", GLASS[1], GLASS[2]), ("line_light_on", "#eaf8ff", "#ffffff")):
        canvas = Canvas(fill=base)
        for x in range(1, 16, 4):
            canvas.hline(x, 0, 2, spot)
        canvas.save(f"block/{name}")


def screen(name, width, height, draw):
    """Écran `width`×`height` lu en (0,0), versions éteinte et allumée."""
    for suffix, lit in (("", False), ("_on", True)):
        canvas = Canvas(fill=PHOSPHOR[0])
        if lit:
            canvas.rect(0, 0, width, height, PHOSPHOR[1])
            draw(canvas)
        else:
            canvas.px(0, 0, PHOSPHOR[2])
            canvas.px(1, 0, PHOSPHOR[2])
        canvas.save(f"block/{name}{suffix}")


def screens():
    # Sérigraphe (6×5) : plan du pochoir et barre de progression.
    def printer(c):
        c.hline(0, 0, 6, PHOSPHOR[2])
        for x in (0, 2, 4):
            c.px(x + 1, 2, PHOSPHOR[4])
        c.hline(0, 3, 4, PHOSPHOR[3])
        c.hline(4, 3, 2, PHOSPHOR[2])

    # Placeuse (6×3 utiles) : carte et composants.
    def placer(c):
        c.hline(0, 0, 8, PHOSPHOR[2])
        for x, y, tone in ((1, 1, 4), (2, 1, 4), (4, 1, 3), (6, 1, 3), (1, 2, 3), (3, 2, 4), (4, 2, 4), (6, 2, 2)):
            c.px(x, y, PHOSPHOR[tone])

    screen("line_screen_printer", 6, 5, printer)
    screen("line_screen_placer", 8, 4, placer)

    # Four : afficheur à sept segments, « 245 » en ambre.
    digits = ["###.#.#.###",
              "..#.#.#.#..",
              "###.###.###",
              "#.....#...#",
              "###...#.###"]
    for suffix, tone, back in (("", "#3a1a10", "#160a08"), ("_on", GLOW[2], "#2a0d05")):
        canvas = Canvas(fill=back)
        for y, row in enumerate(digits):
            for x, char in enumerate(row):
                if char == "#":
                    canvas.px(x, y, tone)
        canvas.save(f"block/reflow_display{suffix}")

    # Supervision (7×5 utiles) : courbe à gauche, barres à droite.
    def curve(c):
        for y in (1, 3):
            c.hline(0, y, 7, PHOSPHOR[2])
        for x, y in enumerate((3, 3, 2, 1, 1, 2, 0)):
            c.px(x, y, PHOSPHOR[4])

    def bars(c):
        for x, h in ((0, 2), (2, 4), (4, 3), (6, 5)):
            c.vline(x, 5 - h, h, PHOSPHOR[3])
            c.px(x, 5 - h, PHOSPHOR[4])

    screen("supervision_curve", 7, 5, curve)
    screen("supervision_bars", 7, 5, bars)


def stencil_sheet():
    """Tôle d'acier 12×10 ajourée de petites ouvertures (découpe)."""
    canvas = Canvas(fill=STEEL[5])
    canvas.hline(0, 0, 16, STEEL[6])
    for x, y, w, h in ((1, 1, 2, 2), (4, 1, 1, 2), (6, 1, 1, 2), (8, 1, 3, 3), (1, 4, 1, 1), (3, 4, 1, 1),
                       (5, 4, 2, 1), (1, 6, 3, 2), (5, 6, 1, 2), (7, 5, 1, 3), (9, 5, 2, 1), (9, 7, 2, 1)):
        canvas.rect(x, y, w, h, INK, 0)
    canvas.save("block/printer_stencil")


def paste():
    canvas = Canvas(fill=PASTE[2])
    canvas.hline(0, 0, 16, PASTE[3])
    for x, y in ((2, 1), (7, 2), (11, 1), (4, 3), (9, 4), (13, 3)):
        canvas.px(x, y, PASTE[1])
        canvas.px(x + 1, y, PASTE[3])
    canvas.save("block/solder_paste_gray")


def reel_face():
    """Flasque de bobine 8×8 : jante blanche, ruban noir, moyeu clair (découpe)."""
    canvas = Canvas()
    canvas.ascii(["..wwww..",
                  ".wkkkkg.",
                  "wkkiikkg",
                  "wkiwwgkg",
                  "wkiwggkg",
                  "wkkggkkg",
                  ".wkkkkg.",
                  "..gggg.."], {"w": WHITE[4], "g": WHITE[2], "i": WHITE[3], "k": "#17181c"})
    canvas.save("block/reel_face")


def oven_textures():
    """Parois chauffantes du tunnel (éteintes, rougeoyantes) et rideaux."""
    canvas = Canvas(fill=STEEL[1])
    for x in range(1, 16, 3):
        canvas.vline(x, 0, 16, STEEL[3])
    canvas.save("block/reflow_liner")
    canvas = Canvas(fill=GLOW[1])
    for x in range(1, 16, 3):
        canvas.vline(x, 0, 16, GLOW[3])
    canvas.hline(0, 0, 16, GLOW[2])
    canvas.save("block/reflow_liner_on")


def depaneler_disc():
    """Disque de coupe 4×4 : denture d'acier et moyeu (découpe)."""
    canvas = Canvas()
    canvas.ascii([".ab.",
                  "bhha",
                  "ahhb",
                  ".ba."], {"a": STEEL[6], "b": STEEL[4], "h": BRASS[4]})
    canvas.save("block/depaneler_disc")


def keyboard():
    """Clavier 8×4 du pupitre."""
    canvas = Canvas(fill=STEEL[1])
    for y in (0, 2):
        for x in range(y // 2, 8, 2):
            canvas.px(x, y, STEEL[6])
    canvas.hline(2, 3, 4, STEEL[5])
    canvas.save("block/supervision_keyboard")


def network_cable():
    """Gaine jaune vif (nappe 16×4), manchon 5×5, section 4×4 et fiche transparente."""
    canvas = Canvas(fill=YELLOW[3])
    for row, tone in enumerate((YELLOW[4], YELLOW[3], YELLOW[3], YELLOW[2])):
        canvas.hline(0, row, 16, tone)
    canvas.save("block/network_cable")

    canvas = Canvas(fill=YELLOW[2])
    canvas.bevel(0, 0, 5, 5, YELLOW, base=3, up=1, down=1)
    canvas.rect(1, 1, 3, 3, YELLOW[3])
    canvas.px(2, 2, BLUEPRINT[3])
    canvas.save("block/network_cable_joint")

    canvas = Canvas(fill=YELLOW[2])
    canvas.rect(0, 0, 4, 4, GLASS[2])
    canvas.hline(0, 0, 4, GLASS[3])
    for x in (0, 1, 2, 3):
        canvas.px(x, 2, BRASS[4] if x % 2 == 0 else BRASS[2])
    canvas.save("block/network_cable_end")

    # Fiche : plastique clair et ajouré, contacts dorés (faces de 4,5 × 1,5 px).
    canvas = Canvas(fill=GLASS[3])
    canvas.hline(0, 0, 16, GLASS[4])
    for x in range(1, 16, 2):
        canvas.px(x, 1, BRASS[4])
    canvas.save("block/network_cable_plug")


def main():
    panel()
    bed()
    glass()
    net_port()
    lights()
    screens()
    stencil_sheet()
    paste()
    reel_face()
    oven_textures()
    depaneler_disc()
    keyboard()
    network_cable()


if __name__ == "__main__":
    main()
