"""Modèles de la phase 7 (relais et tubes à vide) : bobineuse, pompe à vide,
contacteur de puissance et modèles d'items.

Usage : python3 art/make_models_phase7.py
Mêmes conventions que make_models.py : pixels, façade au nord ; vu de face, les
x élevés sont à gauche.
"""
from make_models import (ALL_FACES, FACING_ROTATION, GLOWING, MOD, block_model, box, casing, lamp_box, patch,
                         region, solid, tex, write)
from make_models_phase5 import CUTOUT, cylinder, plane, silicon_machine


# ------------------------------------------------------------------- bobineuse

def coil_winder():
    # Broche horizontale le long de x, à la hauteur AXIS_Y et à la profondeur AXIS_Z.
    AXIS_Y, AXIS_Z = 10.5, 5

    def body(lit):
        # Moteur à droite de la broche (à gauche vu de face), sur sa semelle.
        result = [solid((11.5, 6, 3), (14.5, 7.5, 7), "black", skip=("down", "up")),
                  solid((11, 7.5, 2), (15.5, 13, 8), "iron", skip=()),
                  solid((10.5, 9.5, 4), (11, 11.5, 6), "brass", skip=("east",))]
        for x in (11.75, 13, 14.25):                                      # ailettes
            result.append(solid((x, 13, 2.5), (x + 0.5, 13.75, 7.5), "steel"))
        result.append(lamp_box((12, 9.5, 1.75), (14.5, 11, 2), lit, skip=("south",)))
        # Bobine en cours : deux joues et les spires.
        for x in (5, 9):
            result += cylinder("x", AXIS_Y, AXIS_Z, x, x + 1, 8, "black")
        result += cylinder("x", AXIS_Y, AXIS_Z, 6, 9, 6, "turns", skip=("east", "west"))
        # Arbre : visible entre le volant, la contre-pointe, la bobine et le moteur.
        result.append(solid((1.5, 10, 4.5), (2.5, 11, 5.5), "steel", skip=("east", "west")))
        result.append(solid((4, 10, 4.5), (5, 11, 5.5), "steel", skip=("east", "west")))
        result.append(solid((2.5, 6, 3.5), (4, 12, 6.5), "steel"))
        # Volant à manivelle ; la poignée a fait un demi-tour en marche.
        result += cylinder("x", AXIS_Y, AXIS_Z, 0.75, 1.5, 6, "brass")
        knob = 8 if lit else 12
        result.append(solid((0, knob, 4.5), (0.75, knob + 1, 5.5), "red", skip=("east",)))
        # Dévidoir : bobine de fil debout à l'arrière et sa broche.
        result += cylinder("y", 3, 10, 6, 7, 6, "black", skip=("down",))
        result += cylinder("y", 3, 10, 7, 14, 4, "spool", skip=("down", "up"))
        result += cylinder("y", 3, 10, 14, 14.5, 6, "black")
        result.append(solid((2.5, 14.5, 9.5), (3.5, 16, 10.5), "brass", cull=("up",)))
        # Le fil file du dévidoir à la bobine en deux brins à angle droit.
        result.append(solid((5, 13.5, 9.25), (7.75, 14, 9.75), "copper", skip=("west",)))
        result.append(solid((7.25, 13.5, AXIS_Z - 0.25), (7.75, 14, 9.25), "copper", skip=("south",)))
        return result

    silicon_machine("coil_winder", body,
                    lambda lit: {"turns": "coil_winder_turns", "spool": "coil_winder_spool"})


# ----------------------------------------------------------------- pompe à vide

def vacuum_pump():
    def body(lit):
        # Moteur à ailettes (à gauche vu de face) et capot de ventilateur.
        result = cylinder("x", 10, 8.5, 9.5, 14.5, 6, "blue", skip=("west", "east"))
        for x in (10.5, 12.75):
            result += cylinder("x", 10, 8.5, x, x + 0.75, 8, "blue")
        result += cylinder("x", 10, 8.5, 14.5, 16, 8, "black")
        result.append(solid((11.25, 6, 7.25), (12.5, 7.5, 9.75), "black", skip=("down", "up")))
        # Corps de pompe à palettes, voyant d'huile et échappement.
        result.append(solid((6.5, 6, 5.5), (9.5, 12.5, 11.5), "red"))
        result.append(solid((7, 7, 5.25), (9, 9, 5.5), "brass", skip=("south",)))
        result.append(solid((7, 12.5, 8), (9, 14, 10), "black"))
        # Manomètre devant la pompe.
        result.append(solid((7.5, 11.5, 5.25), (8.5, 12.5, 5.5), "brass", skip=("north", "south")))
        result.append(solid((6, 11.5, 4.5), (10, 15.5, 5.25), "brass", skip=()))
        result.append(plane("north", (5.5, 11, 4.45), (10.5, 16, 4.45), (0, 0), "#gauge"))
        # Embase de scellage et canalisation vers la pompe.
        result.append(solid((1.5, 6, 2.5), (5.5, 7.5, 6.5), "brass"))
        result.append(solid((5.5, 6.25, 5.5), (6.5, 7.25, 6.5), "copper", skip=("east", "west")))
        # Tube en cours de scellage : verre, plaque, filament et queusot.
        lo, hi = (2, 7.5, 3), (5, 13.5, 6)
        result.append(box(lo, hi, {d: region(d, lo, hi, 0, 0, "#quartz")
                                   for d in ("north", "south", "east", "west", "up")}))
        result.append(solid((2.75, 8.5, 3.75), (4.25, 11.5, 5.25), "iron", skip=()))
        result.append(solid((3.25, 7.5, 4.25), (3.75, 8.5, 4.75), "steel", skip=("down", "up")))
        result.append(lamp_box((3.25, 11.5, 4.25), (3.75, 12.75, 4.75), lit, "heat", "steel", skip=("down",)))
        result.append(lamp_box((3, 13.5, 4), (4, 15, 5), lit, "heat", "steel", skip=("down",)))
        # Chalumeau sur sa potence ; flamme orange en marche.
        result.append(solid((0.25, 6, 6.5), (1.25, 13.75, 7.5), "steel", skip=("down", "up")))
        result.append(solid((0.25, 13.75, 4), (1.25, 14.75, 7.5), "iron", skip=()))
        result.append(solid((1.25, 14, 4.25), (1.75, 14.5, 4.75), "brass", skip=("west",)))
        if lit:
            result.append(lamp_box((1.75, 13.75, 4), (3, 14.75, 5), True, "heat", skip=("west",)))
            result.append(lamp_box((2.25, 14.75, 4.25), (3, 15.5, 4.75), True, "melt", skip=("down",)))
        return result

    silicon_machine("vacuum_pump", body,
                    lambda lit: {"gauge": "vacuum_pump_gauge_on" if lit else "vacuum_pump_gauge"})


# ------------------------------------------------------------------- contacteur

def terminal_block(z0, z1, outer):
    """Borne de laiton à la section exacte du câble de cuivre (6×6, de 5 à 11)."""
    lo, hi = (5, 5, z0), (11, 11, z1)
    faces = {d: region(d, lo, hi, 0, 0, "#joint") for d in ALL_FACES}
    # Bout : la même section de cuivre que celle du câble qui vient s'y raccorder.
    faces[outer] = region(outer, lo, hi, 8, 0, "#joint", outer)
    return box(lo, hi, faces)


def contactor():
    # Axe de l'équipage mobile (parallèle à x), au-dessus de la borne arrière.
    PIVOT = [8, 11.75, 13]

    def elements(closed):
        # Socle isolant, puis sous chaque borne un isolateur en porcelaine à collerette.
        result = [solid((3, 0, 0), (13, 2, 16), "black", skip=(), cull=("down", "north", "south"))]
        for z, outer in ((0, "north"), (12, "south")):
            result.append(solid((5.5, 2, z + 1), (10.5, 5, z + 3), "ivory", skip=("down", "up")))
            result.append(solid((4.5, 3, z + 0.5), (11.5, 4, z + 3.5), "ivory", skip=()))
            result.append(terminal_block(z, z + 4, outer))
        # Plot de contact fixe sur la borne avant.
        result.append(solid((6, 11, 1), (10, 11.25, 3.75), "copper"))
        # Électro-aimant : joues, spires et noyau de fer.
        result += cylinder("y", 8, 8, 2, 3, 8, "black", skip=("down",))
        result += cylinder("y", 8, 8, 3, 8, 6, "coil", skip=("down", "up"))
        result += cylinder("y", 8, 8, 8, 8.75, 8, "black")
        result += cylinder("y", 8, 8, 8.75, 10.25, 4, "steel", skip=("down",))
        # Équipage mobile : collé sur le noyau, ou levé de 22,5° par son ressort.
        lift = {} if closed else {"rotation": {"origin": PIVOT, "axis": "x", "angle": 22.5}}
        result.append(solid((6, 11.25, 3.25), (10, 12.25, 14), "copper", skip=(), **lift))
        result.append(solid((5.5, 10.25, 6), (10.5, 11.25, 10), "steel", skip=("up",), **lift))
        result.append(solid((6.5, 12.25, 6.5), (9.5, 13, 9.5), "red", **lift))
        # Chape et axe.
        for x in (5, 10):
            result.append(solid((x, 11, 12), (x + 1, 12.75, 14), "brass"))
        result.append(solid((4.5, 11.5, 12.75), (11.5, 12, 13.25), "steel", skip=()))
        return result

    textures = {"particle": tex("machine_black"), "joint": tex("copper_cable_joint"), "coil": tex("coil_winder_spool"),
                **{m: tex(f"machine_{m}") for m in ("black", "ivory", "steel", "copper", "brass", "red")}}
    for model, closed in (("contactor", False), ("contactor_closed", True)):
        block_model(model, textures=textures, elements=elements(closed))
    write("blockstates/contactor", {"variants": {
        f"closed={'true' if closed else 'false'},facing={facing}":
            {"model": tex("contactor_closed" if closed else "contactor"), **({"y": angle} if angle else {})}
        for facing, angle in FACING_ROTATION.items() for closed in (False, True)}})
    write("models/item/contactor", {"parent": tex("contactor")})


# --------------------------------------------------------------------------- items

ITEMS = ("relay", "transformer", "vacuum_diode", "triode", "zener", "led", "potentiometer", "capacitor_hv",
         "buzzer", "tube_grid")


def main():
    for build in (coil_winder, vacuum_pump, contactor):
        build()
    for name in ITEMS:
        write(f"models/item/{name}", {"parent": "minecraft:item/generated",
                                      "textures": {"layer0": f"{MOD}:item/{name}"}})


if __name__ == "__main__":
    main()
