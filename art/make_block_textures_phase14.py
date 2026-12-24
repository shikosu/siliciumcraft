"""Textures des blocs de la phase 14 (industrie, livraison 6) : les quatre machines
de semi-conducteurs par lots, le rail de plafond, le chariot et les boîtes de tranches.

Usage : python3 art/make_block_textures_phase14.py
Les zones dessinées ici sont reprises par make_models_phase14.py. Les textures
de carrosserie sont lues « en place » (u, v = position dans le bloc, v = 16 − y).
"""
import math

from make_block_textures_phase9 import animated
from make_block_textures_phase12 import FRAMES, flat
from make_block_textures_phase13 import moving
from pixelart import BRASS, GLOW, PHOSPHOR, STEEL, UV, Canvas

# Carrosserie blanche brillante et vitres sombres, communes à la famille.
GLOSS = ["#aeb7c4", "#ccd4de", "#e6ebf1", "#f4f7fa", "#ffffff"]
DARK = ["#090d15", "#121a27", "#1e2a3d", "#38495f", "#7d93ad"]
# Un accent par machine : (ombre, ton, lumière).
ACCENTS = {
    "sky": ("#2b86bd", "#54bdf0", "#b5e8ff"),
    "amber": ("#c07300", "#f4a51c", "#ffd87a"),
    "violet": ("#33136b", "#57249f", "#8f5be0"),
    "emerald": ("#08704a", "#10a86c", "#6ce8b2"),
}
ORANGE = ["#7c3304", "#b95207", "#e8730f", "#ffa13c", "#ffd29a"]
# Ambre foncé des boîtes de tranches.
POD = ["#3f1a04", "#6e2f06", "#9b470a", "#c4620f", "#ee9438"]


def body():
    """Tôle laquée : liseré de reflet en haut, grand reflet oblique, joint du socle."""
    canvas = Canvas(fill=GLOSS[2])
    canvas.hline(0, 0, 16, GLOSS[4])
    canvas.hline(0, 1, 16, GLOSS[3])
    for y in range(2, 13):
        for x in range(16):
            if (x + y) % 16 in (5, 6):
                canvas.px(x, y, GLOSS[3])
    canvas.hline(0, 13, 16, GLOSS[1])
    canvas.hline(0, 14, 16, GLOSS[0])
    canvas.hline(0, 15, 16, GLOSS[0])
    canvas.save("block/semi_white")
    return canvas


def side(name, accent):
    """Joue d'extrémité : la tôle, le liseré d'accent et une vitre sombre."""
    canvas = body()
    canvas.hline(0, 1, 16, accent[1])
    canvas.rect(2, 3, 12, 9, STEEL[3])
    canvas.rect(3, 4, 10, 7, DARK[1])
    for x, y in ((4, 8), (5, 7), (6, 6), (7, 5)):
        canvas.px(x, y, DARK[3])
    canvas.hline(3, 4, 10, DARK[0])
    canvas.save(f"block/semi_side_{name}")


def dark():
    """Intérieur et panneau de verre sombre : dégradé et un reflet oblique."""
    canvas = Canvas(fill=DARK[1])
    for y in range(16):
        for x in range(16):
            if y >= 11:
                canvas.px(x, y, DARK[0])
            elif (x + y) % 16 in (9, 10, 13):
                canvas.px(x, y, DARK[2])
    canvas.save("block/semi_dark")


def pane():
    """Vitre (découpe) : quelques reflets obliques dans deux coins seulement."""
    canvas = Canvas()
    for x, y in ((3, 6), (4, 5), (5, 4), (12, 11), (13, 10)):
        canvas.px(x, y, DARK[4])
    canvas.save("block/semi_pane")


def deck():
    """Platine de chargement 12×12 lue depuis le coin haut gauche."""
    canvas = Canvas(fill=STEEL[2])
    canvas.rect(0, 0, 12, 12, STEEL[3])
    canvas.rect(1, 1, 10, 10, STEEL[2])
    for x, y in ((1, 1), (10, 1), (1, 10), (10, 10)):
        canvas.px(x, y, STEEL[5])
    # Repère de centrage.
    canvas.rect(5, 4, 2, 4, STEEL[1])
    canvas.rect(4, 5, 4, 2, STEEL[1])
    canvas.save("block/semi_deck")


def strip(name, ramp):
    """Rampe lumineuse : un point clair qui court."""
    def draw(shift, lit):
        canvas = Canvas(fill=ramp[1])
        for x in range(16):
            if (x - shift * 2) % 8 < 3:
                canvas.vline(x, 0, 16, ramp[2])
        return canvas
    animated(name, [draw(k, True) for k in range(FRAMES)], {"frametime": 4})


def amber_room():
    """Fond de la salle de lithographie en marche : lumière jaune qui respire à peine."""
    def draw(shift):
        warm = ("#f0a018", "#f4a820", "#f8b02a", "#f4a820")[shift]
        canvas = Canvas(fill=warm)
        for y in range(16):
            if y < 6:
                canvas.hline(0, y, 16, "#ffc445")
            elif y > 11:
                canvas.hline(0, y, 16, "#c97c08")
        return canvas
    animated("semi_amber_on", [draw(k) for k in range(FRAMES)], {"frametime": 8, "interpolate": True})


def disc(canvas, size, paint):
    """Disque plein de `size` px dans le coin haut gauche ; paint(x, y, rayon, angle)."""
    c = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            r = math.hypot(x - c, y - c)
            if r <= size / 2 + 0.15:
                canvas.px(x, y, paint(x, y, r, math.atan2(y - c, x - c)))


def spin(shift, lit):
    """Tournette 8×8 : tranche grise, résine ambrée en spirale qui tourne."""
    canvas = Canvas()

    def paint(x, y, r, a):
        if r > 3.3:
            return STEEL[5]
        turn = (a / math.tau * 2 + r * 0.22 - shift / FRAMES) % 1
        if lit and turn < 0.4:
            return "#d4450c" if r > 1.2 else "#ff8a2a"
        return "#8697b8" if (x + y) % 5 else "#b9c8e4"

    disc(canvas, 8, paint)
    for x, y in ((3, 3), (4, 4), (3, 4), (4, 3)):
        canvas.px(x, y, "#b4380a" if lit else STEEL[4])
    return canvas


def exposure(shift, lit):
    """Tranche insolée 8×8 : puces gravées, fente violette qui balaie."""
    canvas = Canvas()

    def paint(x, y, r, a):
        if x % 3 == 2 or y % 3 == 2:
            return "#3d4a6b"
        if lit and y < 2 + shift * 2:
            return "#c99bff"
        return "#8697b8"

    disc(canvas, 8, paint)
    if lit:
        row = 1 + shift * 2
        for x in range(8):
            if math.hypot(x - 3.5, row - 3.5) <= 4.1:
                canvas.px(x, row, UV[5])
    return canvas


def plasma(shift, lit):
    """Hublot rond 8×8 : chambre noire, puis plasma violet-rose qui ondule."""
    canvas = Canvas()

    def paint(x, y, r, a):
        if not lit:
            return "#1c1730" if (x, y) not in ((2, 1), (1, 2), (3, 1)) else "#5b527a"
        wave = math.sin(a * 2 + shift * math.tau / FRAMES) * 0.6 + r
        if wave < 1.3:
            return "#ffe0fb"
        if wave < 2.3:
            return "#ff7ce4"
        if wave < 3.3:
            return "#c43fd8"
        return "#6d22b4"

    disc(canvas, 8, paint)
    return canvas


def wafer_map(shift, lit):
    """Carte de tranche 10×10 : disque quadrillé vert, puces mauvaises en rouge."""
    canvas = Canvas(fill="#06140e")
    if not lit:
        disc(canvas, 10, lambda x, y, r, a: "#0d2a1d" if (x + y) % 2 else "#0a2117")
        return canvas
    bad = {(2, 3), (6, 2), (7, 6), (3, 7)}
    seen = (10, 3, 5, 7)[shift]             # carte complète, puis le test reprend rangée par rangée

    def paint(x, y, r, a):
        if y >= seen:
            return "#14452e" if (x + y) % 2 else "#0f3624"
        if (x, y) in bad:
            return "#ff3b30"
        return PHOSPHOR[3] if (x + y) % 2 else "#24a055"

    disc(canvas, 10, paint)
    if seen < 10:
        for x in range(10):
            if math.hypot(x - 4.5, seen - 4.5) <= 5.15:
                canvas.px(x, seen, PHOSPHOR[4])
    return canvas


def status(shift, lit):
    """Petit écran : seuls les 4×2 px du coin sont lus ; points de mesure qui défilent."""
    canvas = Canvas(fill="#06140e")
    for x in range(4):
        if not lit:
            canvas.px(x, 1, PHOSPHOR[1])
            continue
        high = (x + shift) % 4 in (0, 1)
        canvas.px(x, 0 if high else 1, PHOSPHOR[4 if high else 3])
        if high:
            canvas.px(x, 1, PHOSPHOR[2])
    return canvas


def probe_wafer():
    """Tranche 8×8 sur la table à pointes."""
    canvas = Canvas()
    disc(canvas, 8, lambda x, y, r, a: "#3d4a6b" if x % 2 == 1 and y % 2 == 1 else
         ("#a9bade" if x + y < 6 else "#7488b4"))
    canvas.save("block/semi_probe_wafer")


def rail():
    """Acier clair du rail : bande uniforme dans la longueur, pour se raccorder partout."""
    canvas = Canvas(fill="#b9c1cc")
    canvas.save("block/semi_rail")
    Canvas(fill="#7f8996").save("block/semi_rail_web")
    canvas = Canvas(fill="#f2c318")
    canvas.save("block/semi_rail_yellow")
    Canvas(fill="#d8793a").save("block/semi_rail_copper")


def sling():
    """Sangle : rayures verticales seulement, l'étirement en hauteur ne se voit pas."""
    canvas = Canvas(fill="#2a2e36")
    for x in range(16):
        canvas.vline(x, 0, 16, ("#4b5260", "#2a2e36")[x % 2])
    canvas.save("block/semi_sling")


def pod():
    """Coques des boîtes : flancs (tranches en lignes fines ou vides), dessus, porte."""
    for name, ramp, wafers in (("pod_side", POD, True), ("pod_side_empty", [POD[1], POD[2], POD[3], POD[4], "#ffc276"], False)):
        canvas = Canvas(fill=ramp[2])
        canvas.hline(0, 8, 16, ramp[4])
        canvas.hline(0, 9, 16, ramp[3])
        canvas.hline(0, 15, 16, ramp[1])
        canvas.vline(4, 9, 7, ramp[1])
        canvas.vline(12, 9, 7, ramp[1])
        if wafers:
            # Les tranches, vues par transparence : lignes grises entre deux nervures.
            for y in (10, 12, 14):
                canvas.hline(5, y, 7, "#c3cbdd")
                canvas.hline(5, y + 1, 7, ramp[0])
        else:
            for y in (10, 12, 14):
                canvas.px(5, y, ramp[1])
                canvas.px(11, y, ramp[1])
            for x, y in ((7, 13), (8, 12), (9, 11)):
                canvas.px(x, y, ramp[4])
        canvas.save(f"block/{name}")
    for name, ramp in (("pod_top", POD[1:]), ("pod_top_empty", [POD[2], POD[3], POD[4], "#ffc276"])):
        canvas = Canvas(fill=ramp[2])
        canvas.bevel(3, 3, 10, 10, ramp, base=2, up=1, down=1)
        canvas.save(f"block/{name}")
    # Porte : u = 16 − x (4..12), v = 16 − y (9..15).
    canvas = Canvas(fill=STEEL[5])
    canvas.hline(0, 9, 16, STEEL[6])
    canvas.hline(0, 14, 16, STEEL[4])
    for x in (5, 10):
        canvas.rect(x, 11, 1, 2, STEEL[2])
    canvas.rect(7, 10, 2, 1, STEEL[3])
    canvas.save("block/pod_door")


def main():
    body()
    for name, accent in ACCENTS.items():
        flat(f"semi_{name}", accent)
        side(name, accent)
    dark()
    pane()
    deck()
    strip("semi_light_sky_on", ("#2b86bd", "#54bdf0", "#d6f3ff"))
    strip("semi_light_violet_on", ("#7d2bb0", "#d24fd8", "#ffc2f6"))
    strip("semi_light_emerald_on", ("#08704a", "#2fd68f", "#d0ffe9"))
    amber_room()
    moving("semi_spin", spin, {"frametime": 2})
    moving("semi_expose", exposure, {"frametime": 6})
    moving("semi_plasma", plasma, {"frametime": 3, "interpolate": True})
    moving("semi_map", wafer_map, {"frametime": 12})
    moving("semi_status", status, {"frametime": 6})
    probe_wafer()
    rail()
    sling()
    pod()
    flat("semi_orange", ORANGE[1:4])
    flat("semi_lamp_orange", GLOW[2:5])
    flat("semi_bolt", BRASS[2:5])


if __name__ == "__main__":
    main()
