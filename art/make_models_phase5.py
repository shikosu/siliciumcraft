"""Modèles de la phase 5 : les neuf machines de la chaîne silicium, le caisson de
filtration, le groupe électrogène et les modèles d'items.

Usage : python3 art/make_models_phase5.py
Mêmes conventions que make_models.py : pixels, façade au nord ; vu de face, les
x élevés sont à gauche. Les formes rondes sont faites de tranches jointives,
pour qu'aucune face n'en recouvre une autre dans le même plan.
"""
from make_models import (GLOWING, MACHINE_TEXTURES, SIDES, box, casing, lamp_box, lit_block, machine,
                         patch, region, solid, tex, write, MOD)

CUTOUT = "minecraft:cutout"
PHASE5_MATERIALS = {m: f"machine_{m}" for m in (
    "white", "blue", "ivory", "silicon", "red_hot", "melt", "discs", "quartz", "mask", "blade")}

# Profils des ronds : tranches (début, fin, demi-largeur), symétriques.
PROFILES = {
    4: ((-2, -1, 1), (-1, 1, 2), (1, 2, 1)),
    6: ((-3, -2, 1.5), (-2, 2, 3), (2, 3, 1.5)),
    8: ((-4, -3, 2), (-3, -2, 3), (-2, 2, 4), (2, 3, 3), (3, 4, 2)),
    10: ((-5, -4, 2), (-4, -3, 4), (-3, 3, 5), (3, 4, 4), (4, 5, 2)),
    12: ((-6, -5, 2.5), (-5, -3.5, 4.5), (-3.5, 3.5, 6), (3.5, 5, 4.5), (5, 6, 2.5)),
}


def cylinder(axis, a, b, start, end, diameter, material, skip=(), emissive=False, first=None, last=None):
    """Cylindre approché le long de `axis`, centré en (a, b) sur les deux autres axes
    pris dans l'ordre x, y, z. `first` / `last` : matière des deux bouts."""
    result = []
    ends = {"x": ("west", "east"), "y": ("down", "up"), "z": ("north", "south")}[axis]
    for t0, t1, half in PROFILES[diameter]:
        if axis == "y":
            lo, hi = (a + t0, start, b - half), (a + t1, end, b + half)
        elif axis == "x":
            lo, hi = (start, a + t0, b - half), (end, a + t1, b + half)
        else:
            lo, hi = (a + t0, b - half, start), (a + t1, b + half, end)
        per = {}
        for direction, other in zip(ends, (first, last)):
            if other:
                per[direction] = (0, 0, f"#{other}")
        result.append(patch(lo, hi, f"#{material}", skip=skip, per=per, **(GLOWING if emissive else {})))
    return result


def plane(direction, lo, hi, spot, texture="#discs", **extra):
    """Plan sans épaisseur, visible d'un seul côté."""
    return box(lo, hi, {direction: region(direction, lo, hi, spot[0], spot[1], texture)}, **extra)


def wafer_flat(x, y, z, size=6):
    """Wafer posé à plat, de coin (x, z)."""
    spot = (0, 0) if size == 10 else (10, 0)
    return plane("up", (x, y, z), (x + size, y, z + size), spot)


def silicon_machine(name, body, extra=lambda lit: {}):
    """Meuble commun des machines + corps, en rendu « cutout » (wafers ronds, quartz)."""
    def textures(lit):
        return {**MACHINE_TEXTURES, **PHASE5_MATERIALS, **extra(lit)}
    lit_block(name, textures, lambda lit: casing(lit) + body(lit), render_type=CUTOUT)


# ------------------------------------------------------------- 1. four tubulaire

def diffusion_furnace():
    def body(lit):
        coil = "red_hot" if lit else "copper"
        result = []
        # Deux berceaux sous le four.
        for x in (0.5, 7):
            result.append(solid((x, 6, 3.5), (x + 1.5, 7, 10.5), "iron", skip=("down", "up")))
        # Corps : deux flasques claires, réfractaire et quatre spires en saillie.
        for x0, x1 in ((0, 1), (8, 9)):
            result += cylinder("x", 11, 7, x0, x1, 10, "white")
        result += cylinder("x", 11, 7, 1, 8, 8, "ivory", skip=("east", "west"))
        for k in range(4):
            x = 1.5 + 1.75 * k
            result += cylinder("x", 11, 7, x, x + 0.75, 10, coil, emissive=lit)
        # Bouche : collerette sombre d'où sort le tube.
        result.append(solid((9, 8.5, 4.5), (9.5, 13.5, 9.5), "black", skip=("west",)))
        # Tube de quartz (6×5) ouvert vers la gauche vue de face, nacelle et wafers debout.
        lo, hi = (9.5, 8, 4), (16, 15, 10)
        result.append(box(lo, hi, {d: region(d, lo, hi, 0, 0, "#quartz") for d in ("north", "south", "up", "down")}))
        result.append(solid((9.5, 8.25, 5.5), (15.75, 8.75, 8.5), "white", skip=()))
        for x in (11, 12.75, 14.5):
            for direction in ("west", "east"):
                result.append(plane(direction, (x, 8.75, 4), (x, 14.75, 10), (10, 0),
                                    rotation={"origin": [x, 11.75, 7], "axis": "y", "angle": 22.5}))
        # Support du bout libre et régulateur de température.
        result.append(solid((14, 6, 6), (15, 8, 8), "iron", skip=("down", "up")))
        result.append(solid((1, 6, 2), (6, 7, 3.5), "black"))
        result.append(lamp_box((2, 6.25, 1.75), (5, 6.75, 2), lit, "heat", "steel", skip=("south",)))
        return result

    silicon_machine("diffusion_furnace", body)


# ------------------------------------------------------------------ 2. four à arc

def arc_furnace():
    def body(lit):
        # Cuve ronde trapue, joint de voûte (incandescent en marche) et voûte.
        result = cylinder("y", 8, 7, 6, 9, 12, "iron", skip=("down",))
        result += cylinder("y", 8, 7, 9, 10, 10, "melt" if lit else "black", skip=("down",), emissive=lit)
        result += cylinder("y", 8, 7, 10, 11, 12, "steel")
        result += cylinder("y", 8, 7, 11, 11.5, 8, "iron", skip=("down",))
        # Bec de coulée vers l'avant.
        result.append(solid((7, 8, 0), (9, 9, 1), "iron", skip=("south",)))
        result.append(lamp_box((7.5, 9, 0), (8.5, 9.25, 1), lit, "melt", "black", skip=("down", "south")))
        result.append(lamp_box((7.25, 6, 0.5), (8.75, 8, 1), lit, "melt", "black", skip=("south", "up", "down")))
        # Trois longues électrodes de graphite et leurs pinces en cuivre.
        for x, z in ((4.5, 5), (10, 5), (7.25, 8.5)):
            result.append(lamp_box((x - 0.25, 11.5, z - 0.25), (x + 1.75, 12, z + 1.75), lit, "melt", "steel",
                                   skip=("down",)))
            result.append(solid((x, 12, z), (x + 1.5, 16, z + 1.5), "black"))
            result.append(solid((x - 0.25, 13.5, z - 0.25), (x + 1.75, 14.25, z + 1.75), "copper", skip=()))
        # Bras porte-câbles jusqu'au coffret arrière.
        for x, z in ((4.75, 6.75), (10.25, 6.75), (7.5, 10.25)):
            result.append(solid((x, 13.6, z), (x + 1, 14.1, 12.25), "copper", skip=("north", "south")))
        result.append(solid((4, 13.25, 12.25), (12, 14.5, 13), "iron", skip=()))
        return result

    silicon_machine("arc_furnace", body)


# ------------------------------------------------------ 3. tireuse Czochralski

def crystal_puller():
    def body(lit):
        # Creuset en graphite cerclé ; le bain affleure.
        result = cylinder("y", 8, 7, 6, 8, 10, "black", skip=("down", "up"))
        result += cylinder("y", 8, 7, 8, 8.75, 10, "red_hot" if lit else "iron", skip=("down",),
                           emissive=lit, last="melt" if lit else "black")
        # Lingot : cône d'amorçage, fût, col, germe et tige.
        result += cylinder("y", 8, 7, 9.25, 10, 4, "silicon")
        result += cylinder("y", 8, 7, 10, 13, 6, "silicon")
        result += cylinder("y", 8, 7, 13, 13.5, 4, "silicon", skip=("down",))
        result.append(solid((7.5, 13.5, 6.5), (8.5, 14, 7.5), "brass", skip=("down", "up")))
        # Bâti : deux colonnes chromées et la tête de tirage ronde.
        for x in (0.5, 13.5):
            result.append(solid((x, 6, 6), (x + 2, 14, 8), "white", skip=("down", "up")))
            result.append(solid((x, 14, 6), (x + 2, 15, 8), "steel", skip=("down",)))
        result.append(solid((2.5, 14, 6.5), (3, 14.75, 7.5), "steel", skip=("west",)))
        result.append(solid((13, 14, 6.5), (13.5, 14.75, 7.5), "steel", skip=("east",)))
        result += cylinder("y", 8, 7, 14, 15, 10, "steel")
        result += cylinder("y", 8, 7, 15, 16, 6, "red", skip=("down",))
        result.append(lamp_box((7, 14.25, 1.75), (9, 14.75, 2), lit, skip=("south",)))
        return result

    silicon_machine("crystal_puller", body)


# -------------------------------------------------------------- 4. scie à wafers

def wafer_saw():
    def body(lit):
        # Lingot couché sur son berceau en V, à gauche vu de face.
        result = cylinder("x", 10, 8.5, 9.5, 15, 6, "silicon", first="discs")
        for x in (10, 13.5):
            result.append(solid((x, 6, 6.5), (x + 1, 7, 10.5), "iron", skip=("down",)))
        result.append(solid((15, 8, 6.5), (16, 12, 10.5), "brass", skip=("west",)))
        # Grande lame diamantée et son carter rouge.
        for direction, x in (("west", 8.25), ("east", 8.75)):
            result.append(plane(direction, (x, 5.75, 2.5), (x, 15.75, 12.5), (0, 0), "#blade"))
        result += cylinder("x", 10.75, 7.5, 8.25, 8.75, 10, "steel", skip=("east", "west"))
        result.append(solid((7.5, 15.25, 5.25), (9.5, 16, 9.75), "red", skip=()))       # carter
        result.append(solid((7.75, 6, 12.25), (9.25, 11.5, 13), "iron", skip=("down", "south")))
        result.append(solid((7.75, 10, 8.5), (8.25, 11.5, 12.25), "iron", skip=("south",)))    # bras d'axe
        if lit:     # étincelles de coupe
            for x, y, z in ((9.25, 6.75, 4.5), (9.5, 7.5, 3.5), (7.25, 6.5, 4)):
                result.append(lamp_box((x, y, z), (x + 0.5, y + 0.5, z + 0.5), True, "melt"))
        # Plateau de polissage à droite, wafer dessus, tête et bras.
        result += cylinder("y", 4, 5.5, 6, 7.5, 6, "iron", skip=("down",))
        result += cylinder("y", 4, 5.5, 7.5, 8, 6, "blue", skip=("down",))
        result.append(wafer_flat(1, 8.05, 2.5))
        result += cylinder("y", 4, 8.5 - (2 if lit else 0), 8.75, 10, 4, "brass")
        result.append(solid((3, 10, 6), (5, 11, 12), "steel", skip=()))
        result.append(solid((3, 6, 10.5), (5, 10, 12), "steel", skip=("down", "up")))
        return result

    silicon_machine("wafer_saw", body)


# --------------------------------------------------------- 5. aligneur à contact

def contact_aligner():
    def body(lit):
        # Platine, mandrin et wafer.
        result = [solid((2, 6, 1.5), (14, 7, 12), "iron")]
        result += cylinder("y", 8, 6.5, 7, 7.75, 8, "steel", skip=("down",))
        result.append(wafer_flat(5, 7.8, 3.5))
        # Porte-masque : quatre plots et la plaque chromée au-dessus.
        for x in (2.5, 12.5):
            for z in (1.5, 10.5):
                result.append(solid((x, 7, z), (x + 1, 9, z + 1), "brass", skip=("down",)))
        for direction in ("up", "down"):
            result.append(plane(direction, (3, 9.05, 1.5), (13, 9.05, 11.5), (0, 0), "#mask"))
        # Lanterne UV ronde sur sa colonne arrière, cheminée de refroidissement.
        result.append(solid((6.5, 6, 11.5), (9.5, 12, 13), "steel", skip=("down", "south")))
        result += cylinder("y", 8, 8, 12, 14.5, 10, "black")
        result += cylinder("y", 8, 8, 14.5, 15.25, 8, "red", skip=("down",))
        result += cylinder("y", 8, 8, 15.25, 16, 4, "steel", skip=("down",))
        result += cylinder("y", 8, 8, 10.5, 12, 6, "uv_on" if lit else "uv_off", skip=("up",), emissive=lit)
        # Binoculaire à droite vu de face, tubes penchés vers l'opérateur.
        result.append(solid((0.5, 6, 6), (2, 11, 8), "steel", skip=("down",)))
        result.append(solid((0.5, 11, 5), (5.25, 12, 8), "steel", skip=()))
        tilt = {"rotation": {"origin": [3, 12.5, 5], "axis": "x", "angle": -22.5}}
        for x in (1, 3.25):
            result.append(solid((x, 12, 3), (x + 1.75, 13.75, 7.5), "black", skip=(), **tilt))
            result.append(solid((x + 0.25, 12.25, 2), (x + 1.5, 13.5, 3), "white", skip=("south",), **tilt))
        return result

    silicon_machine("contact_aligner", body)


# ------------------------------------------------------------------ 6. stepper

def wafer_stepper():
    def body(lit):
        # Table XY : rails croisés, chariot, mandrin et wafer (décalé en marche).
        dx = 1.5 if lit else 0
        result = []
        for z in (2, 9):
            result.append(solid((0.5, 6, z), (15.5, 6.75, z + 1), "steel"))
        result.append(solid((3.5 + dx, 6.75, 1.5), (11.5 + dx, 7.75, 10.5), "iron", skip=()))
        result.append(solid((4 + dx, 7.75, 2.5), (11 + dx, 8.5, 9.5), "black", skip=("down",)))
        result.append(wafer_flat(4.5 + dx, 8.55, 3))
        # Colonne optique : lentilles de diamètres étagés, bagues de laiton.
        result += cylinder("y", 8, 6, 9.5, 10.25, 4, "black", last="black")
        result += cylinder("y", 8, 6, 10.25, 11.5, 6, "steel")
        result += cylinder("y", 8, 6, 11.5, 12, 8, "brass")
        result += cylinder("y", 8, 6, 12, 14, 6, "steel", skip=("down", "up"))
        result += cylinder("y", 8, 6, 14, 14.5, 8, "brass")
        result.append(lamp_box((7, 9, 5), (9, 9.5, 7), lit, "uv_on", "uv_off", skip=("up",)))
        if lit:     # faisceau d'exposition entre l'objectif et le wafer
            result += cylinder("y", 8, 6, 8.6, 9.5, 4, "uv_on", skip=("down", "up"), emissive=True)
        # Capot clair : deux joues à l'arrière et toit avec la source.
        for x in (0, 13):
            result.append(solid((x, 6.75, 10), (x + 3, 14.5, 13), "white", skip=("down",)))
        result.append(solid((0, 14.5, 4), (3.75, 16, 13), "white", skip=()))
        result.append(solid((12.25, 14.5, 4), (16, 16, 13), "white", skip=()))
        result.append(solid((3.75, 14.5, 3), (12.25, 16, 13), "white", skip=("east", "west")))
        result.append(lamp_box((4.5, 15, 2.75), (11.5, 15.5, 3), lit, "lamp_on", "blue", skip=("south",)))
        return result

    silicon_machine("wafer_stepper", body)


# ---------------------------------------------------------- 7. scanner excimère

def excimer_scanner():
    def body(lit):
        # Carénage blanc : bas, bandeau de la fente, haut, puis toit en retrait.
        result = [solid((0, 6, 2), (12, 9, 13), "white", skip=("down",)),
                  solid((0, 10, 2), (12, 13, 13), "white", skip=()),
                  solid((0, 9, 2.75), (12, 10, 13), "black", skip=("down", "up")),
                  solid((1, 13, 3), (11, 14.5, 12), "white", skip=("down",)),
                  solid((2, 14.5, 4), (6, 16, 9), "white", skip=("down",)),
                  solid((7, 14.5, 4), (10, 15, 11), "blue", skip=("down",))]
        # Fente violette sur toute la façade.
        result.append(lamp_box((0.5, 9.25, 2.5), (11.5, 9.75, 2.75), lit, "uv_on", "uv_off", skip=("south",)))
        # Trappe de chargement et poignée.
        result.append(solid((3, 6.5, 1.5), (9, 8.5, 2), "steel", skip=("south",)))
        result.append(solid((4.5, 7.75, 1), (7.5, 8.25, 1.5), "black", skip=("south",)))
        # Laser à excimère latéral (à gauche vu de face) : caisson sombre, bande de
        # danger rouge, ouïes et guide de faisceau vers le carénage.
        result.append(solid((12.5, 7, 1.5), (16, 12, 12.5), "black", skip=(), cull=("east",)))
        for z in (3, 10):
            result.append(solid((13, 6, z), (15.5, 7, z + 1), "iron", skip=("down", "up")))
        result.append(solid((13.25, 12, 2), (15.25, 12.5, 12), "red", skip=("down",)))
        result.append(solid((12.5, 12, 5), (13.25, 14, 6.5), "steel", skip=("down", "east")))
        result.append(solid((11, 13, 5), (12.5, 14, 6.5), "steel", skip=("west",)))
        result.append(lamp_box((13.25, 8.5, 1.25), (15.25, 10.5, 1.5), lit, "uv_on", "uv_off", skip=("south",)))
        return result

    silicon_machine("excimer_scanner", body)


# --------------------------------------------------------- 8. station de procédé

def process_station():
    def body(lit):
        glow = GLOWING if lit else {}
        # Chambre à plasma : virole, brides et dôme, à gauche vu de face.
        result = cylinder("y", 10, 7, 6, 7, 12, "iron", skip=("down",))
        result += cylinder("y", 10, 7, 7, 12, 10, "steel", skip=("down", "up"))
        result += cylinder("y", 10, 7, 12, 13, 12, "iron")
        result += cylinder("y", 10, 7, 13, 14, 8, "steel", skip=("down",))
        result += cylinder("y", 10, 7, 14, 15, 4, "brass", skip=("down",))
        # Hublot sur la face avant de la virole.
        result.append(plane("north", (7, 7, 1.9), (13, 13, 1.9),
                            (6 if lit else 0, 10), **glow))
        if lit:     # témoin de plasma sur le dôme
            result.append(lamp_box((8.25, 13.9, 3.25), (11.75, 14.1, 3.5), True, "uv_on", skip=("south",)))
        # Deux bouteilles de gaz à droite vu de face, robinets en laiton.
        for x, z, color in ((2, 4, "red"), (2, 9.5, "blue")):
            result += cylinder("y", x, z, 6, 13, 4, color, skip=("down",))
            result.append(solid((x - 0.5, 13, z - 0.5), (x + 0.5, 14, z + 0.5), "brass", skip=("down",)))
            result.append(solid((x - 1, 14, z - 1), (x + 1, 14.75, z + 1), "black", skip=()))
            # Tuyau du robinet à la chambre.
            result.append(solid((x + 0.5, 13.25, z - 0.25), (6.5, 13.75, z + 0.25), "copper", skip=("west",)))
        return result

    silicon_machine("process_station", body)


# ------------------------------------------------------------ 9. testeur de puces

def chip_tester():
    def body(lit):
        # Mandrin et wafer, à droite de l'axe.
        result = cylinder("y", 6, 7, 6, 7.25, 12, "steel", skip=("down",))
        result.append(wafer_flat(1, 7.3, 2, 10))
        # Carte à pointes : anneau carré vert sur deux colonnes, quatre aiguilles.
        for x0, z0, x1, z1 in ((2, 3, 10, 4.5), (2, 9.5, 10, 11), (2, 4.5, 3.5, 9.5), (8.5, 4.5, 10, 9.5)):
            result.append(solid((x0, 10, z0), (x1, 10.75, z1), "lamp_off", skip=()))
        for x, z in ((2, 10.5), (8.5, 10.5)):
            result.append(solid((x, 6, z + 0.5), (x + 1.5, 10, z + 2), "iron", skip=("down",)))
        for x, z, axis, angle in ((3.5, 6.75, "z", 22.5), (8, 6.75, "z", -22.5),
                                  (5.75, 4.5, "x", -22.5), (5.75, 9, "x", 22.5)):
            result.append(solid((x, 7.4, z), (x + 0.5, 10.25, z + 0.5), "brass", skip=(),
                                rotation={"origin": [x + 0.25, 10, z + 0.25], "axis": axis, "angle": angle}))
        if lit:
            result.append(lamp_box((5.5, 7.4, 6.5), (6.5, 7.9, 7.5), True, "lamp_on", skip=("down",)))
        # Écran sur pied, à gauche vu de face.
        result.append(solid((12.5, 6, 11.5), (13.5, 9.5, 12.5), "iron", skip=("down", "up")))
        result.append(patch((7, 9.5, 11.25), (16, 16, 13), "#black"))
        result.append(box((7.5, 9.75, 11.15), (15.5, 15.75, 11.15), {"north": {"uv": [0, 0, 8, 6], "texture": "#screen"}},
                          **(GLOWING if lit else {})))
        # Magasin de boîtiers : rail incliné empli de DIP noirs.
        result.append(solid((12.5, 6, 2), (15.5, 7, 9.5), "iron", skip=("down",)))
        for x in (12.5, 15):
            result.append(solid((x, 7, 2), (x + 0.5, 9, 9.5), "white", skip=("down",)))
        for k in range(3):
            z = 2.5 + 2.4 * k
            result.append(solid((13.25, 7, z), (14.75, 8.25, z + 1.8), "black", skip=("down",)))
            result.append(solid((13, 7.25, z + 0.3), (13.25, 7.75, z + 1.5), "steel", skip=("east",)))
            result.append(solid((14.75, 7.25, z + 0.3), (15, 7.75, z + 1.5), "steel", skip=("west",)))
        return result

    silicon_machine("chip_tester", body,
                    lambda lit: {"screen": "chip_tester_screen_on" if lit else "chip_tester_screen"})


# ------------------------------------------------------- caisson de filtration

def clean_room_filter():
    def elements(lit):
        side = "#side"
        # Caisson plein au-dessus de la grille.
        lo, hi = (0, 1, 0), (16, 16, 16)
        shell = patch(lo, hi, side, (0, 0), cull=(*SIDES, "up"), skip=("down",), per={"up": (0, 0, "#top"), "north": (0, 0, "#front")})
        result = [shell]
        # Cadre de soufflage d'un pixel, puis le média filtrant en retrait.
        for lo, hi in (((0, 0, 0), (16, 1, 1)), ((0, 0, 15), (16, 1, 16)),
                       ((0, 0, 1), (1, 1, 15)), ((15, 0, 1), (16, 1, 15))):
            cull = ["down"] + [d for d, edge in (("north", lo[2] == 0), ("south", hi[2] == 16),
                                                 ("west", lo[0] == 0), ("east", hi[0] == 16)) if edge]
            frame = patch(lo, hi, "#steel", skip=("up",), cull=tuple(cull))
            for d in cull:
                if d != "down":      # la face extérieure prolonge la tôle du flanc
                    frame["faces"][d] = region(d, lo, hi, 0, 15, side, d)
            result.append(frame)
        result.append(box((1, 1, 1), (15, 1, 15), {"down": region("down", (1, 1, 1), (15, 1, 15), 1, 1, "#grille")},
                          **(GLOWING if lit else {})))
        # Barre centrale de protection et voyant de façade.
        result.append(solid((7.5, 0.25, 1), (8.5, 1, 15), "white", skip=("up", "north", "south")))
        return result

    lit_block("clean_room_filter", lambda lit: {
        "particle": "clean_room_filter_side", "side": "clean_room_filter_side", "top": "clean_room_filter_top",
        "grille": "clean_room_filter_grille_on" if lit else "clean_room_filter_grille",
        "front": "clean_room_filter_front_on" if lit else "clean_room_filter_front",
        "steel": "machine_steel", "white": "machine_white"}, elements, render_type=CUTOUT)
    # Le bloc s'oriente dans les six directions ; le modèle de base souffle vers le bas.
    turns = {"down": {}, "up": {"x": 180}, "north": {"x": 270}, "east": {"x": 270, "y": 90},
             "south": {"x": 270, "y": 180}, "west": {"x": 270, "y": 270}}
    write("blockstates/clean_room_filter", {"variants": {
        f"facing={facing},lit={'true' if lit else 'false'}":
            {"model": tex("clean_room_filter_lit" if lit else "clean_room_filter"), **turn}
        for facing, turn in turns.items() for lit in (False, True)}})


# ------------------------------------------------------------ groupe électrogène

def combustion_generator():
    def elements(lit):
        # Châssis sur patins.
        result = []
        for x in (1, 12):
            result.append(solid((x, 0, 1), (x + 3, 1, 15), "black", skip=(), cull=("down",)))
        result.append(solid((0, 1, 0.5), (16, 3, 13), "iron", skip=()))
        # Paroi arrière à prise réseau, à la même place que sur les machines.
        lo, hi = (0, 1, 13), (16, 14, 16)
        back = patch(lo, hi, "#steel", cull=("south", "east", "west"))
        back["faces"]["south"] = region("south", lo, hi, 0, 2, "#back", "south")
        result.append(back)
        # Foyer à gauche vu de face : caisson rouge, porte grillagée.
        result.append(solid((7, 3, 1.5), (15, 12, 9), "red", skip=("down",)))
        lo, hi = (7, 3.5, 1), (15, 10.5, 1.5)
        result.append(patch(lo, hi, "#black", skip=("south",), per={"north": (0, 0, "#door")},
                            **(GLOWING if lit else {})))
        result.append(solid((8, 11, 1), (14, 11.5, 1.5), "brass", skip=("south",)))
        # Cheminée coudée, chapeau et braise au sommet en marche.
        result += cylinder("y", 11, 6, 12, 15, 4, "black", skip=("down", "up"))
        result += cylinder("y", 11, 6, 15, 16, 6, "iron", last="melt" if lit else "black")
        # Alternateur à droite vu de face : tambour cannelé de cuivre.
        result += cylinder("z", 4, 7, 2, 3, 8, "steel", first="steel")
        result += cylinder("z", 4, 7, 3, 9.5, 6, "copper", skip=("north", "south"))
        for z in (4, 6, 8):
            result += cylinder("z", 4, 7, z, z + 0.75, 8, "iron")
        result += cylinder("z", 4, 7, 9.5, 11, 8, "steel")
        result.append(solid((3, 6, 1), (5, 8, 2), "brass", skip=("south",)))
        result.append(lamp_box((3.5, 10.5, 1.75), (4.5, 11.5, 3.25), lit, skip=("down",)))
        # Réservoir sur le dessus arrière, bouchon.
        result.append(solid((0.5, 11, 8), (6.5, 14, 13), "blue", skip=("south",)))
        result.append(solid((2.5, 14, 9.5), (4.5, 14.75, 11.5), "brass", skip=("down",)))
        # Arbre entre moteur et alternateur, tuyau de carburant.
        result.append(solid((3.25, 3, 4.25), (4.75, 3.5, 9), "iron", skip=("down",)))
        result.append(solid((6.25, 11.25, 8.25), (7.5, 11.75, 8.75), "copper", skip=()))
        return result

    lit_block("combustion_generator", lambda lit: {
        "particle": "machine_red", **{m: f"machine_{m}" for m in (
            "steel", "iron", "black", "brass", "red", "copper", "blue", "melt", "back", "lamp_off", "lamp_on")},
        "door": "combustion_generator_door_on" if lit else "combustion_generator_door"}, elements)


# --------------------------------------------------------------------------- items

ITEMS = ("raw_silicon", "silicon_ingot", "refined_silicon_ingot", "wafer", "photoresist", "process_gas",
         "mask_blank", "mask_set", "dip_package", "qfp_package", "chip", "silicon_scrap", "quartz_crystal",
         "clean_suit_helmet", "clean_suit_chestplate", "clean_suit_leggings", "clean_suit_boots")

MACHINES = (diffusion_furnace, arc_furnace, crystal_puller, wafer_saw, contact_aligner, wafer_stepper,
            excimer_scanner, process_station, chip_tester)


def main():
    for build in (*MACHINES, clean_room_filter, combustion_generator):
        build()
    for name in ITEMS:
        write(f"models/item/{name}", {"parent": "minecraft:item/generated",
                                      "textures": {"layer0": f"{MOD}:item/{name}"}})


if __name__ == "__main__":
    main()
