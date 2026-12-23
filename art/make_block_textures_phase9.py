"""Textures des blocs de la phase 9 (industrie) : convoyeur, aiguillage, moteur,
capteur optique et bras robotisé.

Usage : python3 art/make_block_textures_phase9.py
Les zones dessinées ici sont reprises par make_models_phase9.py.
"""
import json

from PIL import Image

from common import TEXTURES_DIR
from pixelart import BRASS, INK, RED, STEEL, Canvas

# Orange « robot industriel », caoutchouc de la bande et jaune de signalisation.
ORANGE = ["#5a1f04", "#8f3606", "#c4530a", "#ee7412", "#ff9a3c", "#ffc27c"]
RUBBER = ["#0d0e10", "#17191d", "#22252a", "#2f333a"]
YELLOW = ["#5c4300", "#8f6b00", "#c99a05", "#f2c318", "#ffdd55", "#fff0a0"]

# Pas des nervures de la bande : un diviseur de 16, donc aucune couture d'un bloc à l'autre.
BELT_PITCH = 4


def animated(name, frames, animation):
    """Bande verticale de vignettes 16×16 et son .png.mcmeta."""
    sheet = Image.new("RGBA", (16, 16 * len(frames)))
    for i, frame in enumerate(frames):
        sheet.paste(frame.img, (0, 16 * i))
    path = TEXTURES_DIR / "block" / f"{name}.png"
    sheet.save(path, optimize=True)
    path.with_name(f"{name}.png.mcmeta").write_text(json.dumps({"animation": animation}) + "\n", encoding="utf-8")


def belt_frame(shift):
    """Bande vue de dessus, avant en haut (v = z) ; shift : avance vers le nord en px."""
    canvas = Canvas(fill=RUBBER[2])
    for y in range(16):
        phase = (y + shift) % BELT_PITCH
        if phase == 0:
            canvas.hline(0, y, 16, RUBBER[3])      # crête de nervure éclairée
        elif phase == 1:
            canvas.hline(0, y, 16, RUBBER[0])      # son ombre
    # Lisières cousues, fixes : elles cadrent la bande sans gêner le défilement.
    for x in (1, 14):
        canvas.vline(x, 0, 16, RUBBER[1])
    return canvas


def belt():
    belt_frame(0).save("block/conveyor_belt")
    # 4 px en 5 ticks = 16 px en 20 ticks, soit 1 bloc par seconde.
    animated("conveyor_belt_running", [belt_frame(k) for k in range(BELT_PITCH)],
             {"frametime": 1, "frames": [0, 1, 2, {"index": 3, "time": 2}]})


def rollers():
    """Table à billes : billes d'acier de 2×2 en damier, au pas de 4 px."""
    canvas = Canvas(fill=STEEL[2])
    for y in range(0, 16, 4):
        for x in range(0, 16, 4):
            for dx, dy in ((0, 0), (2, 2)):
                bx, by = x + dx, y + dy
                canvas.px(bx, by, STEEL[6])
                canvas.px(bx + 1, by, STEEL[5])
                canvas.px(bx, by + 1, STEEL[4])
                canvas.px(bx + 1, by + 1, STEEL[0])
    return canvas


def sorter_top():
    """Table à billes et trois chevrons jaunes : nord (haut), est (droite), ouest."""
    canvas = rollers()
    # Chevron pointant au nord ; les deux autres en sont les quarts de tour.
    north = [(7, 1), (8, 1), (6, 2), (7, 2), (8, 2), (9, 2), (5, 3), (6, 3), (9, 3), (10, 3)]
    east = [(15 - y, x) for x, y in north]
    west = [(y, x) for x, y in north]
    for shape in (north, east, west):
        for x, y in shape:
            canvas.px(x, y + 1, INK)
        for x, y in shape:
            canvas.px(x, y, YELLOW[3])
    canvas.save("block/conveyor_sorter_top")


def frame():
    """Atlas du châssis : (0,0) longeron 16×2 boulonné ; (0,2) bout avec rouleau 16×2 ;
    (0,4) flanc de rail 16×2."""
    canvas = Canvas(fill=STEEL[3])
    canvas.hline(0, 0, 16, STEEL[4])
    canvas.hline(0, 1, 16, STEEL[2])
    for x in (2, 7, 12):
        canvas.px(x, 0, STEEL[6])
        canvas.px(x + 1, 1, STEEL[0])
    canvas.hline(0, 2, 16, STEEL[2])
    canvas.hline(0, 3, 16, STEEL[0])
    canvas.hline(2, 2, 12, STEEL[5])                 # rouleau de renvoi
    canvas.hline(2, 3, 12, STEEL[1])
    canvas.hline(0, 4, 16, STEEL[6])
    canvas.hline(0, 5, 16, STEEL[4])
    for x in (3, 11):
        canvas.px(x, 5, BRASS[4])
    canvas.save("block/conveyor_frame")


def filter_plate():
    """Porte-étiquette 4×4 où le code dessine l'icône du filtre."""
    canvas = Canvas(fill=STEEL[1])
    canvas.rect(0, 0, 4, 4, STEEL[4])
    canvas.rect(1, 1, 3, 3, STEEL[2])
    canvas.rect(1, 1, 2, 2, STEEL[1])
    canvas.save("block/conveyor_filter_plate")


def signal_socket():
    """Connecteur de signal : zone 9×6 en (0,0), huit broches dorées sur plastique noir."""
    canvas = Canvas(fill=STEEL[1])
    canvas.bevel(0, 0, 9, 6, STEEL, base=1, up=1, down=1)
    for x in (1, 3, 5, 7):
        for y in (1, 3):
            canvas.px(x, y, BRASS[5])
            canvas.px(x, y + 1, BRASS[2])
    canvas.save("block/signal_socket")


def fan_frame(angle):
    """Ventilateur 6×6 sous grille : deux positions de pales."""
    canvas = Canvas(fill=STEEL[1])
    canvas.rect(0, 0, 6, 6, STEEL[0])
    blades = (((2, 0), (3, 0), (2, 1), (3, 1), (2, 4), (3, 4), (2, 5), (3, 5),
               (0, 2), (0, 3), (1, 2), (1, 3), (4, 2), (4, 3), (5, 2), (5, 3)),
              ((0, 0), (1, 0), (0, 1), (1, 1), (4, 0), (5, 0), (4, 1), (5, 1),
               (0, 4), (1, 4), (0, 5), (1, 5), (4, 4), (5, 4), (4, 5), (5, 5)))[angle]
    for x, y in blades:
        canvas.px(x, y, STEEL[5] if x + y < 5 else STEEL[4])
    canvas.rect(2, 2, 2, 2, BRASS[3])
    canvas.px(2, 2, BRASS[5])
    return canvas


def fan():
    fan_frame(0).save("block/conveyor_motor_fan")
    animated("conveyor_motor_fan_on", [fan_frame(0), fan_frame(1)], {"frametime": 1})


def sensor():
    """Boîtier jaune à bande noire et lentille rouge (éteinte, puis lumineuse)."""
    canvas = Canvas(fill=YELLOW[3])
    canvas.hline(0, 0, 16, YELLOW[4])
    canvas.vline(0, 0, 16, YELLOW[4])
    for x, y in ((3, 2), (9, 3), (5, 6), (12, 8), (2, 10), (8, 12)):
        canvas.hline(x, y, 3, YELLOW[2])
    canvas.save("block/optical_sensor_yellow")
    for name, ramp in (("optical_sensor_lens", RED[1:5]), ("optical_sensor_lens_on", ["#ff3a2a", "#ff6a4a", "#ffa080", "#ffe4d8"])):
        canvas = Canvas(fill=ramp[1])
        canvas.rect(0, 0, 2, 2, ramp[1])
        canvas.px(0, 0, ramp[3])
        canvas.px(1, 1, ramp[0])
        canvas.save(f"block/{name}")


def robot():
    """Tôle orange peinte, et flasque d'articulation 8×8 boulonnée."""
    canvas = Canvas(fill=ORANGE[3])
    canvas.hline(0, 0, 16, ORANGE[4])
    canvas.vline(0, 0, 16, ORANGE[4])
    for x, y in ((3, 2), (9, 3), (5, 6), (12, 8), (2, 10), (8, 12), (4, 14)):
        canvas.hline(x, y, 3, ORANGE[2])
    canvas.save("block/robot_orange")

    # Flasque : orange sombre, moyeu d'acier et quatre boulons, centrée dans 6×6.
    canvas = Canvas(fill=ORANGE[2])
    canvas.bevel(0, 0, 6, 6, ORANGE, base=2, up=1, down=1)
    canvas.rect(2, 2, 2, 2, STEEL[5])
    canvas.px(2, 2, STEEL[6])
    canvas.px(3, 3, STEEL[3])
    for x, y in ((1, 1), (4, 1), (1, 4), (4, 4)):
        canvas.px(x, y, STEEL[1])
    canvas.save("block/robot_joint")


def main():
    belt()
    rollers().save("block/conveyor_rollers")
    sorter_top()
    frame()
    filter_plate()
    signal_socket()
    fan()
    sensor()
    robot()


if __name__ == "__main__":
    main()
