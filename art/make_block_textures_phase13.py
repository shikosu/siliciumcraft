"""Textures des blocs de la phase 13 (industrie, livraison 5) : ligne de
composants passifs et ligne de transistors.

Usage : python3 art/make_block_textures_phase13.py
Les zones dessinées ici sont reprises par make_models_phase13.py.
"""
import math

from make_block_textures_phase9 import animated
from make_block_textures_phase12 import FRAMES, flat
from pixelart import BRASS, GLASS, GLOW, INK, IVORY, STEEL, Canvas

# Beige sable et liseré brun (passifs), framboise (transistors).
SAND = ["#8f7440", "#b99a5c", "#dcc084", "#f2ddaa"]
BROWN = ["#2e1a0c", "#4a2b14", "#6b4020", "#8d5a30"]
MAGENTA = ["#6e0c3c", "#a81459", "#d92476", "#ff6fae"]
# Silicium poli, bleu ardoise.
SILICON = ["#232c42", "#3d4a6b", "#5d6f98", "#a9bade"]


def moving(name, draw, animation=None):
    """Texture fixe (vignette 0) et sa version animée `name_on`."""
    draw(0, False).save(f"block/{name}")
    animated(f"{name}_on", [draw(k, True) for k in range(FRAMES)], animation or {"frametime": 2})


# ------------------------------------------------------------- composants passifs

def powder():
    """Poudre de céramique blanche derrière le hublot de la trémie."""
    canvas = Canvas(fill=IVORY[4])
    for y in range(16):
        for x in range(16):
            noise = (x * 5 + y * 11 + x * y) % 13
            if noise in (0, 1):
                canvas.px(x, y, IVORY[3])
            elif noise == 6:
                canvas.px(x, y, "#ffffff")
    canvas.save("block/passive_powder")


def pane():
    """Vitre des bobineuses (découpe) : reflets dans le coin bas gauche seulement,
    pour ne rien voiler des bobines."""
    canvas = Canvas()
    for x, y in ((0, 6), (1, 5), (1, 7)):
        canvas.px(x, y, GLASS[3])
    canvas.save("block/passive_pane")


def tape(shift, lit):
    """Bande de céramique crue (2 px de haut lus) : crème, marques qui avancent."""
    canvas = Canvas(fill=IVORY[3])
    canvas.hline(0, 0, 16, IVORY[4])
    canvas.hline(0, 1, 16, IVORY[2])
    for x in range(16):
        if (x - shift) % 4 == 0:
            canvas.px(x, 0, IVORY[2])
            canvas.px(x, 1, IVORY[1])
    return canvas


def printing(shift, lit):
    """Masque d'impression 5×4 : électrodes grises sur céramique, racle qui passe."""
    canvas = Canvas(fill=IVORY[3])
    for y in (0, 2):
        for x in range(0, 6, 2):
            canvas.px(x, y, STEEL[3])
            canvas.px(x, y + 1, STEEL[4])
    canvas.vline(shift + 1 if lit else 0, 0, 4, BROWN[2])
    return canvas


def porthole(shift, lit):
    """Bouche du four 4×4 : sombre, puis braise qui ondule."""
    canvas = Canvas(fill="#1c0e08")
    if lit:
        canvas.rect(0, 0, 4, 4, GLOW[1])
        canvas.rect(1, 1, 2, 2, GLOW[3])
        canvas.px(shift % 4, 0, GLOW[2])
        canvas.px((shift + 2) % 4, 3, GLOW[2])
        canvas.px(1 + shift % 2, 1, GLOW[4])
    else:
        canvas.px(0, 0, "#4a2a1c")
        canvas.px(1, 0, "#4a2a1c")
    return canvas


def reel(flange, body, spoke):
    """Bobine 7×7 (découpe) : flasque, couronne de composants à trois rayons, moyeu."""
    def draw(shift, lit):
        canvas = Canvas()
        for y in range(7):
            for x in range(7):
                dx, dy = x - 3, y - 3
                radius = math.hypot(dx, dy)
                if radius > 3.6:
                    continue
                if radius > 2.5:
                    canvas.px(x, y, flange)
                elif radius > 1.2:
                    # Un tiers de tour en quatre vignettes : la boucle se referme.
                    turn = (math.atan2(dy, dx) / math.tau * 3 + 0.75 - shift / FRAMES) % 1
                    canvas.px(x, y, spoke if turn < 0.3 else body)
                else:
                    canvas.px(x, y, STEEL[5])
        canvas.px(3, 3, STEEL[1])
        return canvas
    return draw


def passive_paper(shift, lit):
    """Bande de papier (3 px) : perforations, puis résistances et condensateurs."""
    canvas = Canvas(fill="#d8c49a")
    for x in range(16):
        if (x - shift) % 2 == 0:
            canvas.px(x, 0, BROWN[1])
        phase = (x - shift) % 8
        if phase in (0, 1):                        # résistance : corps noir, bouts clairs
            canvas.px(x, 1, INK)
            canvas.px(x, 2, STEEL[6])
        elif phase in (4, 5):                      # condensateur : céramique brune
            canvas.px(x, 1, BROWN[3])
            canvas.px(x, 2, BROWN[2])
    return canvas


# -------------------------------------------------------------------- transistors

def furnace(shift, lit):
    """Intérieur du tube de diffusion (12×5 lus) : spires, froides puis rouges."""
    canvas = Canvas(fill="#20181a")
    for x in range(16):
        coil = x % 3 == 0
        if lit:
            canvas.vline(x, 0, 16, GLOW[1] if coil else "#a3300c")
            if coil:
                for y in range(16):
                    if (y + shift) % 4 == 0:
                        canvas.px(x, y, GLOW[3])
            elif (x + shift) % 4 == 0:
                canvas.vline(x, 1, 3, GLOW[0])
        elif coil:
            canvas.vline(x, 0, 16, "#4c2c22")
    return canvas


def quartz():
    """Paroi du tube (découpe) : arêtes claires et deux reflets obliques."""
    canvas = Canvas()
    canvas.hline(0, 0, 16, GLASS[4])
    canvas.hline(0, 4, 16, GLASS[2])
    for x in (1, 7):
        for k in range(3):
            canvas.px(x + 2 - k, 1 + k, GLASS[3])
    canvas.save("block/discrete_quartz")


def silicon_disc(shift, lit):
    """Tranche 7×7 (découpe) quadrillée en puces ; la scie suit un trait clair."""
    canvas = Canvas()
    for y in range(7):
        for x in range(7):
            if math.hypot(x - 3, y - 3) > 3.6:
                continue
            street = x in (2, 4) or y in (2, 4)
            canvas.px(x, y, SILICON[1] if street else SILICON[3 if (x + y) % 4 == 0 else 2])
    if lit:
        row = 2 + 2 * (shift % 2)
        canvas.hline(1, row, 5, SILICON[0])
        canvas.px(1 + shift, row, "#ffffff")
    return canvas


def leadframe(shift, lit):
    """Grille de connexion (3 px) : puces bleutées sur cuivre doré."""
    canvas = Canvas(fill=BRASS[3])
    canvas.hline(0, 0, 16, BRASS[4])
    for x in range(16):
        phase = (x - shift) % 4
        if phase in (0, 1):
            canvas.px(x, 1, SILICON[1])
        elif phase == 3:
            canvas.px(x, 2, BRASS[1])
    return canvas


def discrete_paper(shift, lit):
    """Bande (4 px) : perforations, boîtiers noirs, puis leurs trois pattes."""
    canvas = Canvas(fill="#d8c49a")
    for x in range(16):
        if (x - shift) % 2 == 0:
            canvas.px(x, 0, BROWN[1])
        phase = (x - shift) % 4
        if phase < 3:
            canvas.px(x, 1, INK)
            canvas.px(x, 2, INK)
            canvas.px(x, 3, STEEL[2] if phase != 1 else STEEL[3])
        if phase == 0:
            canvas.px(x, 1, STEEL[3])
    return canvas


def main():
    flat("passive_sand", SAND[1:])
    flat("passive_brown", BROWN[1:])
    powder()
    pane()
    moving("passive_tape", tape)
    moving("passive_print", printing)
    moving("passive_fire", porthole, {"frametime": 3})
    moving("passive_reel", reel(BROWN[1], IVORY[2], BROWN[3]), {"frametime": 3})
    moving("passive_paper", passive_paper)
    flat("discrete_magenta", MAGENTA[1:])
    moving("discrete_furnace", furnace, {"frametime": 3, "interpolate": True})
    quartz()
    flat("discrete_silicon", SILICON[1:])
    moving("discrete_disc", silicon_disc, {"frametime": 4})
    moving("discrete_frame", leadframe)
    moving("discrete_reel", reel(STEEL[4], INK, STEEL[3]), {"frametime": 3})
    moving("discrete_paper", discrete_paper)


if __name__ == "__main__":
    main()
