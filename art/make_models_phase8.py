"""Modèles de la phase 8 : accumulateur au plomb, disjoncteur, câble de puissance
et tréfileuse, avec leurs modèles d'items.

Usage : python3 art/make_models_phase8.py
Mêmes conventions que make_models.py : pixels, façade au nord ; vu de face, les
x élevés sont à gauche.
"""
from make_models import (ALL_FACES, FACING_ROTATION, GLOWING, MOD, block_model, box, bus_cable, face,
                         lamp_box, patch, region, solid, tex, write)
from make_models_phase5 import cylinder, silicon_machine
from make_models_phase7 import terminal_block


def facing_states(name, prop, values):
    """Blockstate orientable à une propriété ; values : {valeur: modèle}."""
    write(f"blockstates/{name}", {"variants": {
        f"{prop}={value},facing={facing}": {"model": tex(model), **({"y": angle} if angle else {})}
        for facing, angle in FACING_ROTATION.items() for value, model in values.items()}})


# --------------------------------------------------------- accumulateur au plomb

SEGMENTS = ("lead_battery_segment_low", "machine_heat", "machine_lamp_on", "machine_lamp_on")


def lead_battery():
    def elements(charge):
        # Armoire ouverte : socle, quatre montants, étagère, toit et dos à prise.
        result = [solid((0, 0, 1), (16, 1.5, 14.5), "iron", skip=(), cull=("down", "east", "west"))]
        back = patch((0, 0, 14.5), (16, 16, 16), "#iron", cull=("south", "east", "west", "up", "down"))
        back["faces"]["south"] = region("south", (0, 0, 14.5), (16, 16, 16), 0, 0, "#back", "south")
        result.append(back)
        # Doublage clair du fond : les bacs et les bornes noires s'y détachent.
        result.append(solid((1, 1.5, 14.25), (15, 15, 14.5), "steel", skip=("south", "down", "up", "east", "west")))
        for x in (0, 15):
            result.append(solid((x, 1.5, 1), (x + 1, 13, 2.5), "steel", skip=("down", "up")))
        result.append(solid((0, 7, 4), (16, 7.75, 14.5), "steel", skip=("south",), cull=("east", "west")))
        result.append(solid((0, 15, 3), (16, 16, 14.5), "iron", skip=("north", "south"),
                            cull=("up", "east", "west")))
        # Quatre batteries : deux par niveau, rouge à gauche et noire à droite vu de face.
        for y in (1.5, 7.75):
            for x in (1.5, 8.5):
                lo, hi = (x, y, 4.5), (x + 6, y + 3.75, 13.5)
                result.append(patch(lo, hi, "#case", (7, 0), skip=("down", "up"),
                                    per={"north": (0, 0)}))
                result.append(solid((x, y + 3.75, 4.5), (x + 6, y + 4.25, 13.5), "black", skip=()))
                for dx, color in ((4, "red"), (0.25, "black_post")):
                    result.append(solid((x + dx, y + 4.25, 4.75), (x + dx + 1.75, y + 5.5, 6.5), color))
            # Cavalier entre les deux batteries du niveau.
            result.append(solid((7.25, y + 4.5, 5.25), (8.75, y + 5.25, 6), "copper", skip=("east", "west")))
        # Liaison entre les deux niveaux : de la noire du bas à la rouge du haut.
        result.append(solid((1, 6, 3), (1.75, 12.75, 3.75), "copper", skip=()))
        result.append(solid((1, 6, 3.75), (2.25, 6.5, 4.75), "copper", skip=("north",)))
        result.append(solid((1, 12.25, 3.75), (2.25, 12.75, 4.75), "copper", skip=("north",)))
        # Bandeau de façade et indicateur à quatre segments, remplis de gauche à droite.
        result.append(solid((0, 13, 1), (16, 16, 3), "iron", skip=(), cull=("up", "east", "west")))
        result.append(solid((0.5, 13.25, 0.75), (15.5, 15.75, 1), "black", skip=("south",)))
        for k in range(4):
            x = 11.75 - 3.5 * k
            on = k < charge
            result.append(solid((x, 13.5, 0.25), (x + 3, 15.5, 0.75), f"seg{k}" if on else "off",
                                skip=("south",), **(GLOWING if on else {})))
        return result

    textures = {"particle": "machine_iron", "case": "lead_battery_case", "back": "lead_battery_back",
                "off": "lead_battery_segment_off", "black_post": "machine_black",
                **{m: f"machine_{m}" for m in ("iron", "steel", "black", "red", "copper")},
                **{f"seg{k}": name for k, name in enumerate(SEGMENTS)}}
    models = {}
    for charge in range(5):
        model = f"lead_battery_{charge}" if charge else "lead_battery"
        models[charge] = model
        built = elements(charge)
        used = {f["texture"][1:] for e in built for f in e["faces"].values()} | {"particle"}
        block_model(model, textures={k: tex(v) for k, v in textures.items() if k in used}, elements=built)
    facing_states("lead_battery", "charge", models)
    write("models/item/lead_battery", {"parent": tex("lead_battery")})


# ------------------------------------------------------------------- disjoncteur

def circuit_breaker():
    def elements(closed):
        # Socle, isolateurs et bornes : exactement ceux du contacteur.
        result = [solid((3, 0, 0), (13, 2, 16), "black", skip=(), cull=("down", "north", "south"))]
        for z, outer in ((0, "north"), (12, "south")):
            result.append(solid((5.5, 2, z + 1), (10.5, 5, z + 3), "ivory", skip=("down", "up")))
            result.append(solid((4.5, 3, z + 0.5), (11.5, 4, z + 3.5), "ivory", skip=()))
            result.append(terminal_block(z, z + 4, outer))
            result.append(solid((7, 11, z + 1.25), (9, 11.5, z + 2.75), "steel"))     # vis de serrage
        # Rail DIN en oméga sous le module, débordant des deux côtés.
        result.append(solid((1, 2, 6), (15, 2.5, 10), "steel"))
        for z in (5, 10):
            result.append(solid((1, 2.5, z), (15, 3, z + 1), "steel", skip=()))
        # Module blanc à deux marches, avec sa rainure sur les flancs.
        result.append(solid((4, 3, 4), (12, 11, 12), "white", skip=()))
        for x0, x1, hidden in ((3.75, 4, "east"), (12, 12.25, "west")):
            result.append(solid((x0, 7.5, 4), (x1, 8.5, 12), "black", skip=(hidden,)))
        result.append(solid((4.5, 11, 4.5), (11.5, 13, 11.5), "white"))
        # Fenêtre d'état : en façade et sur le dessus, rouge fermé, verte ouvert.
        window = "red" if closed else "green"
        result.append(solid((5.5, 11.25, 4.25), (10.5, 12.75, 4.5), window, skip=("south",)))
        result.append(solid((5.5, 13, 5), (10.5, 13.25, 7.5), window))
        # Manette : dressée (fermé) ou rabattue à plat vers l'arrière (ouvert).
        if closed:
            result.append(solid((6, 13, 8.25), (10, 15.25, 10), "handle"))
            result.append(solid((5.5, 15.25, 8), (10.5, 16, 10.25), "handle", skip=(), cull=("up",)))
        else:
            result.append(solid((6, 13, 8.25), (10, 14, 12.5), "handle"))
            result.append(solid((5.5, 13, 12.5), (10.5, 14.25, 14), "handle", skip=()))
        return result

    textures = {"particle": tex("machine_white"), "joint": tex("copper_cable_joint"),
                "handle": tex("machine_black"), "green": tex("circuit_breaker_green"),
                **{m: tex(f"machine_{m}") for m in ("black", "ivory", "steel", "white", "red")}}
    for model, closed in (("circuit_breaker", False), ("circuit_breaker_closed", True)):
        built = elements(closed)
        used = {f["texture"][1:] for e in built for f in e["faces"].values()} | {"particle"}
        block_model(model, textures={k: v for k, v in textures.items() if k in used}, elements=built)
    facing_states("circuit_breaker", "closed", {"false": "circuit_breaker", "true": "circuit_breaker_closed"})
    write("models/item/circuit_breaker", {"parent": tex("circuit_breaker")})


# ------------------------------------------------------------ câble de puissance

def power_cable():
    """Gaine de 10 px à pans coupés, de la largeur de la prise des machines.

    Le blockstate est celui des câbles de bus (bus_cable) ; seuls les modèles de
    pièces sont réécrits pour arrondir la section.
    """
    name, low, high = "power_cable", 3, 13
    bus_cable(name, high - low)
    textures = {"particle": tex(name), "cable": tex(name), "joint": tex(f"{name}_joint"),
                "end": tex(f"{name}_end")}

    def section(z0, z1, ends=(), cull=()):
        """Trois pavés jointifs le long de z : la section est un carré aux coins ôtés."""
        result = []
        for x0, x1, y0, y1, sides in ((low, low + 1, low + 1, high - 1, ("west", "up", "down")),
                                      (low + 1, high - 1, low, high, ("west", "east", "up", "down")),
                                      (high - 1, high, low + 1, high - 1, ("east", "up", "down"))):
            lo, hi = (x0, y0, z0), (x1, y1, z1)
            # v traverse le flanc ; la texture continue d'un pavé à l'autre.
            maps = {"up": lambda x, y, z: (z, x - low), "down": lambda x, y, z: (z, high - x),
                    "east": lambda x, y, z: (z, high - y), "west": lambda x, y, z: (16 - z, high - y)}
            faces = {d: face(d, lo, hi, maps[d], "#cable") for d in sides}
            for d in ends:
                u = high - x1 if d == "north" else x0 - low
                faces[d] = region(d, lo, hi, u, high - y1, "#end", d if d in cull else None)
            result.append(box(lo, hi, faces))
        return result

    lo, hi = (low - 0.5,) * 3, (high + 0.5,) * 3
    joint = box(lo, hi, {d: region(d, lo, hi, 0, 0, "#joint") for d in ALL_FACES})
    block_model(f"{name}_arm", textures=textures, elements=section(0, low, ("north",), ("north",)))
    block_model(f"{name}_straight", textures=textures, elements=section(low, high))
    block_model(f"{name}_joint", textures=textures, elements=[joint])
    block_model(f"{name}_inventory", textures=textures, elements=section(0, 16, ("north", "south")) + [joint],
                display={"gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.64] * 3},
                         "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.35] * 3},
                         "fixed": {"rotation": [0, 90, 0], "translation": [0, 0, 0], "scale": [0.75] * 3}})


# -------------------------------------------------------------------- tréfileuse

def wire_drawer():
    def body(lit):
        # Couronne de fil machine debout, face à l'avant (à gauche vu de face).
        result = []
        for y0, y1 in ((7.5, 9.5), (13.5, 15.5)):
            result.append(patch((10.5, y0, 4), (14, y1, 7), "#turns", skip=()))
        for x0, x1 in ((9, 10.5), (14, 15.5)):
            result.append(patch((x0, 9, 4), (x1, 14, 7), "#bundle", skip=()))
        # Moyeu, bras en croix et potence derrière la couronne.
        result.append(solid((10.5, 11, 5.5), (14, 12, 6.5), "steel", skip=("east", "west")))
        result.append(solid((11.75, 9.5, 5.5), (12.75, 11, 6.5), "steel", skip=("up", "down")))
        result.append(solid((11.75, 12, 5.5), (12.75, 13.5, 6.5), "steel", skip=("up", "down")))
        result.append(solid((11.5, 10.75, 3.5), (13, 12.25, 5.5), "brass", skip=("south",)))
        result.append(solid((11.5, 6, 7.5), (13, 12.5, 9), "iron"))
        result.append(solid((11.75, 11, 6.5), (12.75, 12, 7.5), "steel", skip=("north", "south")))
        # Filière au centre : pied, porte-filière rouge et noyau de laiton (chaud en marche).
        result.append(solid((6.5, 6, 4), (8.5, 7, 7), "black"))
        result.append(solid((6.5, 7, 3.5), (8.5, 11.5, 7.5), "red", skip=()))
        result.append(solid((8.5, 7.5, 4.5), (9, 9.5, 6.5), "brass", skip=("west",)))
        result.append(solid((6, 7.5, 4.5), (6.5, 9.5, 6.5), "brass", skip=("east",)))
        # Pastille de la filière en façade, percée ; elle chauffe en marche.
        result.append(lamp_box((6.5, 8, 3), (8.5, 10.5, 3.5), lit, "heat", "brass", skip=("south",)))
        result.append(solid((7, 8.75, 2.75), (8, 9.75, 3), "black", skip=("south",)))
        result.append(solid((7, 11.5, 4.5), (8, 12.5, 6.5), "brass"))          # graisseur
        # Gros fil de la couronne à la filière, fil fin de la filière à la bobine.
        result.append(solid((9, 8, 5), (10.5, 9, 6), "copper", skip=("east", "west")))
        result.append(solid((4.5, 8.25, 5.25), (6, 8.75, 5.75), "copper", skip=("east", "west")))
        # Bobine de fil fin debout (à droite vu de face) et son entraînement.
        result += cylinder("y", 3, 5.5, 6, 7, 6, "black", skip=("down",))
        result += cylinder("y", 3, 5.5, 7, 11, 4, "fine", skip=("down", "up"))
        result += cylinder("y", 3, 5.5, 11, 12, 6, "black")
        result.append(solid((2.5, 12, 5), (3.5, 13, 6), "brass"))
        result.append(lamp_box((2.5, 13, 5), (3.5, 13.75, 6), lit, skip=("down",)))
        # Moteur à ailettes derrière la bobine.
        result.append(solid((1, 6, 9.5), (6, 10.5, 13), "blue", skip=("down", "south")))
        for x in (1.5, 3.25, 5):
            result.append(solid((x, 10.5, 9.5), (x + 0.5, 11.25, 13), "steel"))
        return result

    silicon_machine("wire_drawer", body,
                    lambda lit: {"turns": "coil_winder_turns", "bundle": "coil_winder_spool",
                                 "fine": "wire_drawer_fine"})


def main():
    for build in (lead_battery, circuit_breaker, power_cable, wire_drawer):
        build()
    for name in ("regulator", "op_amp"):
        write(f"models/item/{name}", {"parent": "minecraft:item/generated",
                                      "textures": {"layer0": f"{MOD}:item/{name}"}})


if __name__ == "__main__":
    main()
