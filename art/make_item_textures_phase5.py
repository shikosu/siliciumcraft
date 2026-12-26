"""Icônes 16×16 de la phase 5 : silicium, wafers, consommables, boîtiers et
combinaison de salle blanche.

Usage : python3 art/make_item_textures_phase5.py
"""
from make_block_textures_phase5 import SILICON, SUIT, WHITE, disc
from pixelart import BAKELITE, BLUEPRINT, BRASS, COPPER, GLASS, INK, IVORY, RED, STEEL, UV, Canvas


def icon(name, rows, legend):
    assert len(rows) == 16 and all(len(row) == 16 for row in rows), name
    canvas = Canvas()
    canvas.ascii(rows, legend)
    canvas.save(f"item/{name}")


def ramp_legend(ramp, first=0):
    return {str(i): color for i, color in enumerate(ramp[first:])}


def raw_silicon():
    """Fragments anguleux de silicium métallurgique, gris bleuté et mat."""
    icon("raw_silicon", [
        "................",
        "................",
        "......00........",
        ".....0440.......",
        "....044320......",
        "....04332100....",
        "...0433221440...",
        "..00332211432...",
        ".044011111332 0.".replace(" ", "1"),
        "0443201100222 0.".replace(" ", "1"),
        "0433220.0222110.",
        "033221100.01110.",
        ".022111100.0000.",
        "..00111100......",
        "....0000........",
        "................",
    ], {**ramp_legend(SILICON), "0": SILICON[0]})


def ingot(name, shades, sparkle=()):
    """Lingot cylindrique en biais, avec son cône d'amorçage en haut à droite."""
    dark, low, mid, high, light = shades
    canvas = Canvas()
    canvas.ascii([
        "................",
        "............00..",
        "...........0440.",
        ".........00433 0".replace(" ", "0"),
        "........0444330.",
        ".......04433210.",
        "......044332210.",
        ".....0443322100.",
        "....0443322100..",
        "...0443322100...",
        "..044332210 0...".replace(" ", "0"),
        ".03443221 00....".replace(" ", "0"),
        ".0233321100.....",
        ".012221100......",
        "..0111100.......",
        "...0000.........",
    ], {"0": dark, "1": low, "2": mid, "3": high, "4": light})
    for x, y in sparkle:
        canvas.px(x, y, "#ffffff")
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            canvas.px(x + dx, y + dy, light)
    canvas.save(f"item/{name}")


def silicon_ingots():
    ingot("silicon_ingot", SILICON[:5])
    ingot("refined_silicon_ingot", (SILICON[2], SILICON[3], SILICON[4], "#d3def0", SILICON[5]),
          sparkle=((10, 6), (4, 11)))


def wafer():
    """Disque poli irisé, méplat d'orientation en bas."""
    canvas = Canvas()
    bands = (SILICON[3], SILICON[4], "#8fd8c8", "#c8e6a0", "#e8cf8a", "#e8a0b0", "#b79ae8", SILICON[3])

    def color(i, j, d):
        if d > 0.86:
            return SILICON[0]
        if d > 0.72:
            return SILICON[5] if i + j < 14 else SILICON[2]
        return bands[min(7, max(0, (i + j - 3) * 8 // 22))]

    disc(canvas, 1, 1, 14, color)
    canvas.rect(0, 13, 16, 3, INK, 0)             # méplat
    canvas.hline(3, 12, 10, SILICON[0])
    canvas.save("item/wafer")


def bottles():
    icon("photoresist", [
        "................",
        "......kkkk......",
        "......kSSk......",
        "......kssk......",
        ".....kkkkkk.....",
        ".....k4332k.....",
        "....kk4332kk....",
        "...k44333221k...",
        "...k4WWWWWW1k...",
        "...k4WvvuuW1k...",
        "...k4WWWWWW1k...",
        "...k44332211k...",
        "...k43322111k...",
        "...k33221110k...",
        "....kkkkkkkk....",
        "................",
    ], {"k": COPPER[0], "0": COPPER[1], "1": "#8a3a08", "2": "#b4560c", "3": "#d3700f", "4": "#ffa928",
        "S": STEEL[5], "s": STEEL[3], "W": IVORY[4], "v": UV[2], "u": UV[1]})
    icon("process_gas", [
        "......kSSk......",
        "....kkkbbkkk....",
        "......kbbk......",
        ".....kkkkkk.....",
        "....k443221k....",
        "...k44332210k...",
        "...k4W332210k...",
        "...k4W332210k...",
        "...kyyyyyyyyk...",
        "...krrrrrrrrk...",
        "...k4W332210k...",
        "...k4W332210k...",
        "...k44332210k...",
        "...k43322100k...",
        "....kkkkkkkk....",
        "................",
    ], {"k": INK, "S": STEEL[6], "b": BRASS[3], "0": BLUEPRINT[0], "1": BLUEPRINT[1], "2": BLUEPRINT[2],
        "3": BLUEPRINT[3], "4": BLUEPRINT[4], "W": GLASS[4], "y": IVORY[3], "r": RED[3]})


def masks():
    """Plaque de quartz carrée ; le jeu de masques en est un empilement gravé."""
    canvas = Canvas()
    canvas.rect(2, 2, 12, 12, GLASS[0])
    canvas.rect(3, 3, 10, 10, GLASS[2])
    canvas.hline(3, 3, 10, GLASS[4])
    canvas.vline(3, 3, 10, GLASS[3])
    for k in range(4):
        canvas.px(5 + k, 9 - k, GLASS[4])
    canvas.px(9, 10, GLASS[3])
    canvas.px(10, 9, GLASS[3])
    canvas.save("item/mask_blank")

    canvas = Canvas()
    for offset, edge, face in ((4, STEEL[1], GLASS[0]), (2, STEEL[2], GLASS[1])):
        canvas.rect(1 + offset, 5 - offset, 10, 10, edge)
        canvas.rect(2 + offset, 6 - offset, 8, 8, face)
    canvas.rect(1, 5, 11, 11, BRASS[1])
    canvas.rect(2, 6, 9, 9, GLASS[3])
    canvas.hline(2, 6, 9, GLASS[4])
    for x, y, w, h in ((3, 7, 3, 1), (3, 7, 1, 4), (7, 7, 3, 3), (5, 10, 4, 1), (3, 12, 3, 2), (7, 12, 1, 2),
                       (9, 11, 1, 3)):
        canvas.rect(x, y, w, h, STEEL[1])
    canvas.save("item/mask_set")


def packages():
    """Boîtiers vierges (céramique claire) et puce finie marquée (résine noire)."""
    def dip(name, body, light, dark, marking):
        canvas = Canvas()
        for x in (2, 5, 8, 11):
            canvas.rect(x, 2, 2, 3, STEEL[5])
            canvas.vline(x + 1, 2, 3, STEEL[3])
            canvas.rect(x, 11, 2, 3, STEEL[5])
            canvas.vline(x + 1, 11, 3, STEEL[3])
        canvas.rect(1, 4, 14, 8, body)
        canvas.hline(1, 4, 14, light)
        canvas.hline(1, 11, 14, dark)
        canvas.vline(14, 4, 8, dark)
        canvas.rect(1, 7, 2, 2, dark)             # encoche de la broche 1
        marking(canvas)
        canvas.save(f"item/{name}")

    def blank(canvas):
        canvas.rect(5, 6, 6, 4, IVORY[1])         # logement de la puce, encore vide
        canvas.rect(6, 7, 4, 2, BRASS[4])

    def printed(canvas):
        for x, w in ((4, 2), (7, 1), (9, 3)):
            canvas.hline(x, 6, w, IVORY[3])
        for x, w in ((4, 1), (6, 3), (10, 2)):
            canvas.hline(x, 8, w, IVORY[2])
        canvas.px(4, 10, IVORY[4])

    dip("dip_package", IVORY[2], IVORY[3], IVORY[0], blank)
    dip("chip", STEEL[1], STEEL[3], INK, printed)

    canvas = Canvas()
    for k in (4, 6, 8, 10):                        # pattes sur les quatre côtés
        canvas.rect(k, 1, 1, 2, STEEL[5])
        canvas.rect(k, 13, 1, 2, STEEL[4])
        canvas.rect(1, k, 2, 1, STEEL[5])
        canvas.rect(13, k, 2, 1, STEEL[4])
    canvas.rect(3, 3, 10, 10, IVORY[2])
    canvas.hline(3, 3, 10, IVORY[3])
    canvas.vline(3, 3, 10, IVORY[3])
    canvas.hline(3, 12, 10, IVORY[0])
    canvas.vline(12, 3, 10, IVORY[0])
    canvas.rect(5, 5, 6, 6, IVORY[1])
    canvas.rect(6, 6, 4, 4, BRASS[4])
    canvas.px(4, 4, INK)
    canvas.save("item/qfp_package")


def silicon_scrap():
    """Éclats de wafer brisé, encore irisés."""
    icon("silicon_scrap", [
        "................",
        "................",
        "..kk............",
        "..k5k.....kkkk..",
        "..k45k....k54tk.",
        "..k445k....kt3k.",
        "..k44tk.....k3k.",
        "..k4t33k.....k..",
        "..kkkkkk........",
        ".......kk.......",
        ".....kk54kk.....",
        "....k5544pp3k...",
        "..k554tt433k....",
        "...kk433kkk.....",
        ".....kkk........",
        "................",
    ], {"k": SILICON[0], "3": SILICON[3], "4": SILICON[4], "5": SILICON[5], "t": "#8fd8c8", "p": "#b79ae8"})


def quartz_crystal():
    """Résonateur HC-49 : capot métallique oblong sur sa collerette, deux pattes."""
    icon("quartz_crystal", [
        "................",
        "....kkkkkkkk....",
        "...k66555443k...",
        "..k6655554433k..",
        "..k65555544332..",
        "..k65tttttt332..",
        "..k65555544332..",
        "..k65ttttt4332..",
        "..k65555544332..",
        "..k65555544332..",
        ".k666665554433k.",
        ".k222222222222k.",
        "....kk....kk....",
        "....65....65....",
        "....65....65....",
        "....43....43....",
    ], {"k": INK, "2": STEEL[2], "3": STEEL[3], "4": STEEL[4], "5": STEEL[5], "6": STEEL[6], "t": STEEL[2]})


def clean_suit():
    legend = {"k": WHITE[0], "c": SUIT["c"], "d": SUIT["d"], "e": SUIT["e"], "s": STEEL[2],
              "v": BLUEPRINT[3], "V": GLASS[3], "b": BLUEPRINT[2], "B": BLUEPRINT[4], "g": STEEL[3]}
    icon("clean_suit_helmet", [
        "................",
        ".....kkkkkk.....",
        "...kkeeedddkk...",
        "..keeeddddddck..",
        "..kedddddddddk..",
        ".keddddddddddck.",
        ".kssssssssssssk.",
        ".ksVVvvvvvvvvsk.",
        ".ksVvvvvvvvvvsk.",
        ".kssssssssssssk.",
        ".kedddccccdddck.",
        ".keddccccccddck.",
        "..kedddccdddck..",
        "..kcddddddddck..",
        "...kkkkkkkkkk...",
        "................",
    ], legend)
    icon("clean_suit_chestplate", [
        "................",
        "..kkk.kkkk.kkk..",
        ".keeekcsscdddck.",
        "keeeddesgddddcck",
        "keeddddsgddddcck",
        "keddkdesgdvvkdck",
        "keddkdesgdvvkdck",
        "kccckdesgddckcck",
        "kBBbkdesgddckbbk",
        "kvvbkdesgddckvbk",
        "kbbbkccsgccckbbk",
        ".kkkkdesgddckkk.",
        "....kdesgddck...",
        "....kccccccck...",
        "....kkkkkkkkk...",
        "................",
    ], legend)
    icon("clean_suit_leggings", [
        "................",
        "...kkkkkkkkkk...",
        "...kcccccccck...",
        "...keddddddck...",
        "...keddkkdddk...",
        "...kedck.kddk...",
        "...kedck.kddk...",
        "...kedck.kddk...",
        "...kccck.kcck...",
        "...kedck.kddk...",
        "...kedck.kddk...",
        "...kedck.kddk...",
        "...kedck.kddk...",
        "...kccck.kcck...",
        "...kkkkk.kkkk...",
        "................",
    ], legend)
    icon("clean_suit_boots", [
        "................",
        "................",
        "................",
        "..kkkkk..kkkkk..",
        "..kccck..kccck..",
        "..kedck..kedck..",
        "..kedck..kedck..",
        "..kbbbk..kbbbk..",
        "..kedck..kedck..",
        "..kedck..kedck..",
        ".keddck..keddck.",
        "keddddk..kddddek",
        "kcccccck.kcccccck"[:16],
        "kggggggk.kggggggk"[:16],
        "kkkkkkkk.kkkkkkk",
        "................",
    ], legend)


def main():
    raw_silicon()
    silicon_ingots()
    wafer()
    bottles()
    masks()
    packages()
    silicon_scrap()
    quartz_crystal()
    clean_suit()


if __name__ == "__main__":
    main()
