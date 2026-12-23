"""Modèles de la phase 6 : l'ordinateur RV32I (châssis, terminal, programmateur
de ROM, banc de certification) et les modèles d'items.

Usage : python3 art/make_models_phase6.py
Mêmes conventions que make_models.py : pixels, façade au nord ; vu de face, les
x élevés sont à gauche.
"""
from make_models import (GLOWING, MOD, bench_frame, box, lamp_box, lit_block, patch, region, solid, write)
from make_models_phase5 import CUTOUT, plane

# Matières unies partagées avec les machines des phases 4 et 5.
MATERIALS = {m: f"machine_{m}" for m in (
    "steel", "iron", "black", "brass", "red", "ivory", "lamp_off", "lamp_on")}


def screen(lo, hi, texture, lit):
    """Écran plat visible de face, émissif quand il est allumé."""
    return box(lo, hi, {"north": region("north", lo, hi, 0, 0, texture)}, **(GLOWING if lit else {}))


# --------------------------------------------------------------------- châssis

# Connecteur de 10×10 px au centre de la face, comme le plus large des câbles de
# bus (32 conducteurs) : (coin min, coin max, face cachée contre le coffret).
PORTS = {
    "west": ((0, 3, 3), (1, 13, 13), "east"),
    "east": ((15, 3, 3), (16, 13, 13), "west"),
    "up": ((3, 15, 3), (13, 16, 13), "down"),
    "down": ((3, 0, 3), (13, 1, 13), "up"),
}


def chassis():
    def elements(lit):
        result = []
        # Pieds, puis le cadre : plancher, toit et deux joues autour d'une baie 12×10.
        for x in (1, 13):
            for z in (1, 13):
                result.append(solid((x, 0, z), (x + 2, 1, z + 2), "black", skip=("up",), cull=("down",)))
        for y0, y1, inner in ((1, 3, "up"), (13, 15, "down")):
            result.append(patch((1, y0, 1), (15, y1, 14), "#side", skip=("south",),
                                per={"north": (0, 0, "#front"), inner: (0, 0, "#inside")}))
        for x0, x1, inner in ((1, 2, "east"), (14, 15, "west")):
            result.append(patch((x0, 3, 1), (x1, 13, 14), "#side", skip=("south", "up", "down"),
                                per={"north": (0, 0, "#front"), inner: (0, 0, "#inside")}))
        # Panneau arrière à prise : lu à sa place (u = x, v = 16 − y), prise centrée.
        lo, hi = (1, 1, 14), (15, 15, 16)
        back = patch(lo, hi, "#side", cull=("south",), per={"north": (1, 1, "#inside")})
        back["faces"]["south"] = region("south", lo, hi, 1, 1, "#back", "south")
        result.append(back)
        # Six cartes : plaque avant, circuit derrière, témoin et levier d'extraction.
        for k in range(6):
            x = 12.25 - 2 * k                     # k = 0 à gauche vu de face
            lo, hi = (x, 3, 2.5), (x + 1.5, 13, 3.5)
            result.append(patch(lo, hi, "#steel", skip=("up", "down", "south"),
                                per={"north": (2 * k, 0, "#cards")}))
            result.append(solid((x + 0.5, 3, 3.5), (x + 1, 13, 14), "board", skip=("up", "down", "north", "south")))
            result.append(lamp_box((x + 0.25, 7.5, 2.25), (x + 1.25, 8.5, 2.5), lit, skip=("south",)))
            result.append(solid((x + 0.25, 3.25, 1.75), (x + 1.25, 4.25, 2.5), "ivory", skip=("south",)))
        # Voyant de mise sous tension et cartouche, sur la traverse haute.
        result.append(lamp_box((12.5, 13.5, 0.75), (13.5, 14.5, 1), lit, skip=("south",)))
        result.append(solid((5, 13.5, 0.75), (11, 14.5, 1), "black", skip=("south",)))
        # Connecteurs de broches des côtés, du dessus et du dessous.
        for direction, (lo, hi, hidden) in PORTS.items():
            result.append(patch(lo, hi, "#steel", skip=(hidden,), cull=(direction,),
                                per={direction: (0, 0, "#port")}))
        return result

    lit_block("chassis", lambda lit: {
        "particle": "chassis_side", "side": "chassis_side", "front": "chassis_front", "back": "chassis_back",
        "inside": "chassis_inside", "port": "chassis_port", "board": "pcb_board",
        "cards": "chassis_cards_on" if lit else "chassis_cards", **MATERIALS}, elements)


# -------------------------------------------------------------------- terminal

def terminal():
    def elements(lit):
        # Clavier détaché devant, touches sur un plateau légèrement relevé.
        result = [solid((1, 0, 0.5), (15, 1.5, 5.5), "ivory", skip=()),
                  patch((2, 1.5, 1), (14, 2, 5), "#black", skip=("down",), per={"up": (0, 0, "#keys")})]
        # Pied, puis caisson du moniteur.
        result.append(solid((4, 0, 8), (12, 2, 13.5), "black", skip=("up",), cull=("down",)))
        result.append(solid((3, 2, 7.5), (13, 3, 14), "ivory", skip=("up",)))
        result.append(patch((1, 3, 7), (15, 15, 14), "#ivory", skip=("north",), per={"up": (0, 0, "#vent")}))
        # Lunette en saillie autour du tube.
        result.append(solid((1, 13.5, 6), (15, 15, 7), "ivory", skip=("south",)))
        result.append(solid((1, 3, 6), (15, 5.5, 7), "ivory", skip=("south",)))
        result.append(solid((1, 5.5, 6), (2.5, 13.5, 7), "ivory", skip=("south", "up", "down")))
        result.append(solid((13.5, 5.5, 6), (15, 13.5, 7), "ivory", skip=("south", "up", "down")))
        result.append(screen((2.5, 5.5, 6.75), (13.5, 13.5, 6.75), "#screen", lit))
        # Voyant à droite vu de face, fente sombre à gauche.
        result.append(lamp_box((2.5, 3.75, 5.75), (3.5, 4.75, 6), lit, skip=("south",)))
        result.append(solid((9, 4, 5.75), (13, 4.5, 6), "black", skip=("south",)))
        # Bosse arrière du tube, à ouïes.
        lo, hi = (3, 5, 14), (13, 13, 16)
        result.append(patch(lo, hi, "#vent", skip=("north",), cull=("south",)))
        return result

    lit_block("terminal", lambda lit: {
        "particle": "machine_ivory", "keys": "terminal_keys", "vent": "terminal_vent",
        "screen": "terminal_screen_on" if lit else "terminal_screen", **MATERIALS}, elements)


# ------------------------------------------------------- programmateur de ROM

def power_cabinet(lo, hi, material="#steel", **extra):
    """Coffret arrière à prise réseau, au même endroit que sur les machines de la phase 4."""
    cabinet = patch(lo, hi, material, cull=("south",), **extra)
    # Le dos se lit à sa place dans la texture (u = x, v = 16 − y) : la prise est au centre du bloc.
    cabinet["faces"]["south"] = region("south", lo, hi, lo[0], 16 - hi[1], "#back", "south")
    return cabinet


def rom_burner():
    def elements(lit):
        # Pupitre, puis coffret de la prise derrière le lecteur de bande.
        lo, hi = (0, 0, 1), (16, 5, 16)
        desk = patch(lo, hi, "#steel", cull=("down", "east", "west", "south"),
                     per={"up": (0, 0, "#top"), "north": (0, 0, "#front")})
        desk["faces"]["south"] = region("south", lo, hi, 0, 11, "#back", "south")
        result = [desk, power_cabinet((3, 5, 13), (13, 13.5, 16), skip=("down", "north"))]
        # Support ZIF à gauche vu de face ; l'EPROM n'y est que pendant la gravure.
        result.append(patch((7.5, 5, 2), (14.5, 6, 8), "#black", skip=("down",), per={"up": (0, 0, "#zif")}))
        if lit:
            result.append(patch((8.5, 6, 3), (13.5, 7, 7), "#black", skip=("down",), per={"up": (0, 0, "#chip")}))
            for z in (3, 6.5):
                result.append(solid((8.75, 6, z - 0.25), (13.25, 6.25, z), "steel", skip=("down", "south")))
        # Levier sur son axe : abaissé quand le support serre la puce, levé sinon.
        arm = {} if lit else {"rotation": {"origin": [15, 5.5, 8], "axis": "x", "angle": 45}}
        result.append(solid((14.75, 5.25, 2.5), (15.25, 5.75, 8), "steel", skip=(), **arm))
        result.append(solid((14.5, 5.1, 1.25), (15.5, 6.1, 2.5), "red", skip=(), **arm))
        result.append(solid((14.5, 5, 7.5), (15.5, 6, 8.5), "iron"))
        # Lecteur de bande : platine verticale, deux bobines, tête de lecture et bande.
        result.append(solid((0.5, 5, 11), (15.5, 14, 13), "iron"))
        for x in (1.5, 8.5):
            result.append(plane("north", (x, 7, 10.5), (x + 6, 13, 10.5), (0, 0), "#reel"))
            result.append(solid((x + 2.5, 9.5, 10), (x + 3.5, 10.5, 11), "brass", skip=("south",)))
        result.append(plane("north", (3, 5.75, 10.75), (13, 7.75, 10.75), (0, 0), "#tape"))
        result.append(solid((7, 5, 9.5), (9, 8, 10.6), "black"))
        result.append(lamp_box((7.5, 6.5, 9.25), (8.5, 7.5, 9.5), lit, skip=("south",)))
        # La bande sort du lecteur et retombe sur le pupitre, à droite vu de face.
        result.append(patch((2, 5, 2), (4, 5.25, 9.5), "#tail", skip=("down",)))
        # Voyants de façade : gravure en cours.
        for k, x in enumerate((13, 11.5)):
            result.append(lamp_box((x, 1, 0.75), (x + 1, 2, 1), lit, "lamp_on" if k else "red",
                                   "lamp_off", skip=("south",)))
        result.append(solid((2, 1, 0.5), (4.5, 2.5, 1), "black", skip=("south",)))
        return result

    lit_block("rom_burner", lambda lit: {
        "particle": "rom_burner_top", "top": "rom_burner_top", "front": "rom_burner_front",
        "zif": "rom_burner_zif", "chip": "rom_burner_chip", "tape": "rom_burner_tape",
        "tail": "rom_burner_tape_tail", "back": "machine_back",
        "reel": "rom_burner_reel", **MATERIALS}, elements, render_type=CUTOUT)


# -------------------------------------------------------- banc de certification

def certification_bench():
    def elements(lit):
        # Même meuble que les établis, avec un tapis antistatique.
        # Le plateau s'arrête au coffret de la prise, et le contourne des deux côtés.
        result = bench_frame()[1:]
        for lo, hi in (((0, 9, 0), (16, 11, 13)), ((0, 9, 13), (3, 11, 16)), ((13, 9, 13), (16, 11, 16))):
            result.append(patch(lo, hi, "#side", (0, 0), cull=("north", "south", "east", "west"),
                                per={"up": (0, 0, "#top"), "down": (0, 0, "#top")}))
        result.append(power_cabinet((3, 3, 13), (13, 13.5, 16), skip=()))
        result.append(patch((1, 11, 1), (15, 11.25, 13), "#mat", skip=("down",)))
        # Oscilloscope à gauche vu de face : coffret, écran, trois boutons.
        result.append(solid((6.5, 11.25, 9), (15.5, 16, 14), "steel", cull=("up",)))
        result.append(solid((8.75, 11.5, 8.75), (15.25, 15.75, 9), "black", skip=("south",)))
        result.append(screen((9, 11.75, 8.7), (15, 15.75 - 0.25, 8.7), "#scope", lit))
        for y, material in ((14.25, "brass"), (13, "ivory"), (11.75, "red")):
            result.append(solid((7, y, 8.5), (8, y + 0.75, 9), material, skip=("south",)))
        # Carte sous test et son circuit, à droite vu de face.
        result.append(patch((1.5, 11.25, 2), (7.5, 11.75, 8), "#brass", skip=("down",), per={"up": (0, 0, "#dut")}))
        result.append(solid((3, 11.75, 3.5), (6, 12.75, 6.5), "black"))
        for z in (3.75, 4.75, 5.75):
            for x in (2.5, 6):
                result.append(solid((x, 11.75, z), (x + 0.5, 12, z + 0.5), "steel",
                                    skip=("down", "east" if x < 3 else "west")))
        # Sonde : pointe, corps rouge, cordon qui file jusqu'à l'oscilloscope.
        result.append(solid((4.25, 12.75, 4.25), (4.75, 13.5, 4.75), "brass"))
        result.append(solid((4, 13.5, 4), (5, 15.5, 5), "red", skip=()))
        result.append(solid((4.25, 15.5, 4.25), (4.75, 16, 4.75), "black", cull=("up",)))
        result.append(solid((4.25, 15.5, 4.75), (4.75, 16, 7.75), "black", skip=("north",), cull=("up",)))
        result.append(solid((4.25, 12.5, 7.25), (4.75, 15.5, 7.75), "black", skip=("up",)))
        result.append(solid((4.75, 12.5, 7.25), (8, 13, 7.75), "black", skip=("west",)))
        result.append(solid((7.5, 12.5, 7.75), (8, 13, 9), "black", skip=("south", "north")))
        # Voyant de résultat sur son mât, à l'arrière droit vu de face.
        result.append(solid((1.5, 11.25, 11), (4.5, 12, 14), "iron"))
        result.append(solid((2.5, 12, 12), (3.5, 13, 13), "steel", skip=("down", "up")))
        result.append(lamp_box((1.75, 13, 11.25), (4.25, 15.25, 13.75), lit, "result_on", "result"))
        result.append(solid((2.25, 15.25, 11.75), (3.75, 16, 13.25), "steel", cull=("up",)))
        return result

    lit_block("certification_bench", lambda lit: {
        "particle": "electronic_workbench_top", "top": "electronic_workbench_top",
        "side": "electronic_workbench_side", "mat": "soldering_station_mat", "dut": "certification_bench_board",
        "result": "certification_bench_lamp", "result_on": "certification_bench_lamp_on",
        "scope": "certification_bench_scope_on" if lit else "certification_bench_scope", "back": "machine_back",
        **MATERIALS}, elements)


# --------------------------------------------------------------------------- items

ITEMS = ("cpu_card", "ram_card", "rom_card", "io_card", "power_card", "program_tape", "macro_plan")


def main():
    for build in (chassis, terminal, rom_burner, certification_bench):
        build()
    for name in ITEMS:
        write(f"models/item/{name}", {"parent": "minecraft:item/generated",
                                      "textures": {"layer0": f"{MOD}:item/{name}"}})


if __name__ == "__main__":
    main()
