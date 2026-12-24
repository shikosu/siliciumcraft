"""Textures des blocs de la phase 8 : accumulateur au plomb, disjoncteur,
câble de puissance et tréfileuse.

Usage : python3 art/make_block_textures_phase8.py
Les zones dessinées ici sont reprises par make_models_phase8.py.
"""
from make_block_textures import _grid_port, copper_section
from pixelart import BRASS, COPPER, INK, IVORY, PHOSPHOR, RED, STEEL, Canvas


def battery():
    """Bac de batterie (6×4 en (0,0)) avec son étiquette, et flanc nervuré en (7,0)."""
    canvas = Canvas(fill=STEEL[1])
    canvas.ascii(["ssssss",
                  "YYYYYY",
                  "YrYYkY",
                  "dddddd"],
                 {"s": STEEL[3], "Y": BRASS[5], "r": RED[2], "k": INK, "d": STEEL[0]})
    # Flanc : nervures verticales sur toute la zone lue (9 px de profondeur).
    for x in range(7, 16, 2):
        canvas.vline(x, 0, 4, STEEL[2])
    canvas.save("block/lead_battery_case")


def battery_back():
    """Panneau arrière 16×16 : la même prise réseau que les autres appareils."""
    canvas = Canvas(fill=STEEL[3])
    canvas.bevel(0, 0, 16, 16, STEEL, base=3, up=2, down=2)
    canvas.rect(2, 2, 12, 12, STEEL[2])
    for x, y in ((0, 0), (14, 0), (0, 14), (14, 14)):
        canvas.rivet(x, y, BRASS, base=3)
    _grid_port(canvas)
    canvas.save("block/lead_battery_back")


def segments():
    """Segments de charge : éteint (gris moyen) et alerte rouge vif."""
    for name, fill, edge in (("lead_battery_segment_off", STEEL[3], STEEL[4]),
                             ("lead_battery_segment_low", RED[3], RED[4])):
        canvas = Canvas(fill=fill)
        canvas.hline(0, 0, 16, edge)
        canvas.vline(0, 0, 16, edge)
        canvas.save(f"block/{name}")


def breaker_green():
    """Fenêtre d'état « ouvert » : vert franc, non lumineux."""
    canvas = Canvas(fill=PHOSPHOR[3])
    canvas.save("block/circuit_breaker_green")


# Profil d'un flanc de gaine (10 px) : symétrique, donc continu d'un bras à l'autre.
SHEATH = [STEEL[0], STEEL[1], STEEL[2], STEEL[2], RED[2], RED[2], STEEL[2], STEEL[2], STEEL[1], STEEL[0]]


def power_cable():
    canvas = Canvas(fill=STEEL[1])
    for row, tone in enumerate(SHEATH):
        canvas.hline(0, row, 16, tone)
    canvas.save("block/power_cable")

    # Bout : gaine épaisse autour d'une âme 6×6 identique à celle du câble de cuivre.
    canvas = Canvas(fill=STEEL[1])
    canvas.bevel(0, 0, 10, 10, STEEL, base=1, up=1, down=1)
    canvas.rect(1, 1, 8, 8, IVORY[1])
    copper_section(canvas, 2, 2)
    canvas.save("block/power_cable_end")

    # Boîte de dérivation 11×11 : noire, quatre vis et pastille rouge.
    canvas = Canvas(fill=STEEL[1])
    canvas.bevel(0, 0, 11, 11, STEEL, base=2, up=2, down=2)
    canvas.bevel(3, 3, 5, 5, RED, base=2, up=1, down=1)
    for x, y in ((1, 1), (8, 1), (1, 8), (8, 8)):
        canvas.rivet(x, y, STEEL, base=4)
    canvas.save("block/power_cable_joint")


def fine_wire():
    """Spires de fil fin : une par pixel."""
    canvas = Canvas(fill=COPPER[3])
    for y in range(16):
        canvas.hline(0, y, 16, COPPER[5] if y % 2 == 0 else COPPER[3])
    canvas.save("block/wire_drawer_fine")


def main():
    battery()
    battery_back()
    segments()
    breaker_green()
    power_cable()
    fine_wire()


if __name__ == "__main__":
    main()
