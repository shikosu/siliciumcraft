"""Textures des blocs : phase 1 (câble, lampe, convertisseurs, dynamo) et
phase 2 (établi électronique, banc de test).

Usage : python3 art/make_block_textures.py
Les coordonnées des zones dessinées ici sont celles que reprennent
make_models.py (modèles JSON) et make_obj.py (modèles OBJ).
"""
from common import DYNAMO_REGIONS
from pixelart import (BAKELITE, BLUEPRINT, BRASS, COPPER, GLASS, GLOW, INK, IVORY, PHOSPHOR, RED, STEEL, UV,
                      Canvas)

# --------------------------------------------------------------------------- câble

# Torsade à trois brins : le ton dépend de (abscisse le long du câble + position
# sur le périmètre) modulo 8. Le périmètre fait 24 px = 3 × 8 : l'hélice se
# referme. Le motif vérifie ton[k] = ton[4 − k] : une rotation de 180° du bras
# redonne exactement la même hélice, d'où la continuité entre deux bras opposés.
TWIST_TONES = [3, 4, 4, 4, 3, 3, 1, 3]


def twisted_strip(canvas, y0, phase):
    """Bande de 16×6 px : le câble est couché le long de u."""
    for r in range(6):
        for u in range(16):
            tone = TWIST_TONES[(u + r + phase) % len(TWIST_TONES)]
            if r in (0, 5):
                tone = max(tone - 1, 1)
            canvas.px(u, y0 + r, COPPER[tone])


def copper_section(canvas, x, y):
    """Section de câble 6×6 : gaine sombre, âme de cuivre éclairée en haut à gauche."""
    canvas.rect(x, y, 6, 6, COPPER[1])
    canvas.bevel(x + 1, y + 1, 4, 4, COPPER, base=3, up=1, down=1)
    canvas.rect(x + 2, y + 2, 2, 2, COPPER[3])
    canvas.px(x + 2, y + 2, COPPER[5])


def copper_cable():
    canvas = Canvas(fill=COPPER[2])
    twisted_strip(canvas, 0, 0)     # dessus et dessous
    twisted_strip(canvas, 6, 6)     # flancs, 6 px plus loin sur le périmètre
    canvas.save("block/copper_cable")


def copper_cable_joint():
    """Manchon de jonction en laiton (7×7) et section du câble (6×6)."""
    canvas = Canvas(fill=BRASS[2])
    canvas.bevel(0, 0, 7, 7, BRASS, base=3, up=1, down=2)
    canvas.bevel(2, 2, 3, 3, BRASS, base=3, up=2, down=2)
    copper_section(canvas, 8, 0)
    canvas.save("block/copper_cable_joint")


# --------------------------------------------------------------------------- lampe

def lamp_base():
    """Socle en bakélite à deux marches : dessus 14×14, puis les flancs."""
    canvas = Canvas(fill=BAKELITE[2])
    canvas.bevel(0, 0, 14, 14, BAKELITE, base=4, up=1, down=1)
    canvas.bevel(1, 1, 12, 12, BAKELITE, base=3, up=2, down=1)
    for x, y in ((2, 2), (10, 2), (2, 10), (10, 10)):
        canvas.rivet(x, y, BRASS, base=3)
    canvas.save("block/lamp_base")

    # Flancs : marche basse 14×2 en (0,0), marche haute 12×4 en (0,2).
    canvas = Canvas(fill=BAKELITE[2])
    for y, tone in enumerate((4, 1, 5, 3, 3, 1)):
        canvas.hline(0, y, 14, BAKELITE[tone])
    canvas.save("block/lamp_side")


def lamp_socket():
    """Douille à vis (dessus 6×6, flanc fileté 6×2) et bornes latérales en laiton."""
    canvas = Canvas(fill=BRASS[2])
    canvas.bevel(0, 0, 6, 6, BRASS, base=3, up=1, down=2)
    canvas.rect(1, 1, 4, 4, BRASS[1])
    for x, tone in enumerate((4, 5, 4, 3, 3, 2)):
        canvas.px(x, 6, BRASS[tone])
        canvas.px(x, 7, BRASS[max(tone - 2, 0)])
    # Borne : face 6×6 en (8,0) avec sa vis, dessus 6×2 en (8,6), joue 2×6 en (14,0).
    canvas.bevel(8, 0, 6, 6, BRASS, base=3, up=1, down=2)
    canvas.rivet(10, 2, STEEL, base=4)
    canvas.hline(8, 6, 6, BRASS[4])
    canvas.hline(8, 7, 6, BRASS[3])
    canvas.vline(14, 0, 6, BRASS[3])
    canvas.vline(15, 0, 6, BRASS[2])
    canvas.save("block/lamp_socket")


def lamp_filament(name, support, wire, hot):
    """Filament tendu entre deux supports (7×7), sur fond transparent."""
    canvas = Canvas()
    rows = [
        ".h.h.h.",
        ".sw.ws.",
        ".s...s.",
        ".s...s.",
        "..s.s..",
        "..s.s..",
        "..sss..",
    ]
    canvas.ascii(rows, {"s": support, "w": wire, "h": hot})
    canvas.save(f"block/{name}")


def lamp_glass(name, ramp, alphas):
    """Verre : une bande verticale par facette de l'ampoule (8 px = 2 facettes).

    alphas = (fond, reflet, bord) : le reflet est sur la facette de gauche.
    """
    body, shine, edge = alphas
    canvas = Canvas(fill=ramp[1])
    for x0 in (0, 8):
        canvas.rect(x0, 0, 8, 16, ramp[2], body)
        canvas.vline(x0 + 7, 0, 16, ramp[1], edge)
        canvas.vline(x0 + 2, 3, 4, ramp[4], shine)
        canvas.hline(x0, 0, 8, ramp[1], edge)
        canvas.hline(x0, 15, 8, ramp[0], edge)
    canvas.save(f"block/{name}")


# ------------------------------------------------------------------- convertisseurs

def converter_plate(name, ramp, port):
    """Plaque d'extrémité 16×16 : cadre riveté et prise centrale de 8×8 px."""
    canvas = Canvas()
    canvas.bevel(0, 0, 16, 16, ramp, base=3, up=2, down=2)
    canvas.rect(2, 2, 12, 12, ramp[2])
    canvas.hline(2, 2, 12, ramp[1])
    canvas.vline(2, 2, 12, ramp[1])
    canvas.hline(3, 13, 11, ramp[4])
    canvas.vline(13, 3, 11, ramp[4])
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        canvas.rivet(x, y, BRASS, base=3)
    if port == "grid":
        _grid_port(canvas)
    else:
        _fe_port(canvas)
    canvas.save(f"block/{name}")


def _grid_port(canvas):
    """Prise réseau : bague de laiton et section de câble en cuivre."""
    canvas.rect(4, 3, 8, 10, BRASS[3])
    canvas.rect(3, 4, 10, 8, BRASS[3])
    canvas.hline(4, 3, 8, BRASS[5])
    canvas.vline(3, 4, 8, BRASS[5])
    canvas.hline(4, 12, 8, BRASS[1])
    canvas.vline(12, 4, 8, BRASS[1])
    canvas.hline(5, 4, 6, INK)
    canvas.vline(4, 5, 6, INK)
    canvas.hline(5, 11, 6, BRASS[2])
    canvas.vline(11, 5, 6, BRASS[2])
    copper_section(canvas, 5, 5)


def _fe_port(canvas):
    """Prise FE : puits carré sombre et éclair rouge lumineux."""
    canvas.bevel(3, 3, 10, 10, STEEL, base=3, up=2, down=2)
    canvas.rect(4, 4, 8, 8, INK)
    legend = {"r": RED[1], "R": RED[3], "o": RED[4], "O": RED[5]}
    canvas.ascii([
        "...rROR.",
        "..rROR..",
        ".rROR...",
        ".ROOOOR.",
        "..rrROR.",
        "...ROR..",
        "..ROR...",
        ".rRr....",
    ], legend, 4, 4)


def converter_side(name, ramp, accent):
    """Flanc 16×16 ; u = 0 est l'avant (la sortie), les chevrons pointent vers lui."""
    canvas = Canvas(fill=ramp[2])
    # Tranches des deux plaques (3 px chacune, toute la hauteur).
    for x in (0, 13):
        canvas.bevel(x, 0, 3, 16, ramp, base=3, up=2, down=1)
    # Coffret central (10×11 px, à partir de y = 5).
    canvas.bevel(3, 5, 10, 11, ramp, base=2, up=1, down=1)
    canvas.hline(3, 15, 10, ramp[0])
    canvas.rect(4, 7, 8, 7, INK)
    for x0, tone in ((4, 3), (7, 2)):
        for j in range(7):
            shift = abs(j - 3)
            canvas.hline(x0 + shift, 7 + j, 2, accent[tone + 1 if j <= 3 else tone])
    canvas.save(f"block/{name}")


def converter_parts(name, ramp, kind):
    """Pièces du dessus : fond du bac, bobines ou cellules, tranche des plaques."""
    canvas = Canvas(fill=ramp[1])
    # (0,0) 16×3 : dessus d'une plaque ; (0,3) 16×10 : fond du bac, dans l'ombre.
    canvas.bevel(0, 0, 16, 3, ramp, base=3, up=2, down=1)
    canvas.rect(0, 3, 16, 10, ramp[1])
    canvas.hline(0, 3, 16, ramp[0])
    canvas.vline(0, 4, 9, ramp[2])
    canvas.vline(15, 4, 9, ramp[2])
    canvas.save(f"block/{name}")

    # Face interne des plaques : seuls les 5 px du haut dépassent du bac.
    canvas = Canvas(fill=ramp[2])
    canvas.bevel(0, 0, 16, 16, ramp, base=2, up=2, down=1)
    canvas.hline(1, 4, 14, ramp[1])
    canvas.save(f"block/{name.replace('_bed', '_inner')}")

    canvas = Canvas(fill=STEEL[2])
    if kind == "coil":
        # (0,0) 4×8 : bobine vue de dessus ; (0,8) 4×4 : flanc ; fils le long de v.
        for x, tone in enumerate((3, 5, 2, 4)):
            canvas.vline(x, 0, 12, COPPER[tone])
        canvas.hline(0, 0, 4, COPPER[1])
        canvas.hline(0, 7, 4, COPPER[1])
        canvas.hline(0, 11, 4, COPPER[1])
        # (4,0) 8×4 : joue de la bobine, spires vues en bout.
        for j in range(4):
            for i in range(8):
                on_rim = i in (0, 7) or j == 0
                canvas.px(4 + i, j, COPPER[4 if j == 0 else 3 if on_rim else 1])
        # (4,4) 12×6 : tôles du noyau ; (4,10) 12×3 : flanc des tôles.
        for j in range(9):
            canvas.hline(4, 4 + j, 12, STEEL[5 if j % 2 == 0 else 3])
    else:
        # (0,0) 3×8 : cellule vue de dessus ; (3,0) 4×8 : flanc ; (8,0) 3×4 : embout.
        for j in range(8):
            cap = j in (0, 7)
            for i, tone in enumerate((4, 5, 3)):
                canvas.px(i, j, BRASS[tone] if cap else RED[tone])
            for i, tone in enumerate((4, 3, 2, 1)):
                canvas.px(3 + i, j, BRASS[tone] if cap else RED[tone])
            if j in (3, 4):
                canvas.px(1, j, RED[4])
        canvas.bevel(8, 0, 3, 4, BRASS, base=3, up=1, down=2)
    canvas.save(f"block/{name.replace('_bed', '')}_{kind}")


# -------------------------------------------------------------------------- dynamo

def _region(name):
    return DYNAMO_REGIONS[name]


def hand_crank_dynamo():
    canvas = Canvas(32, 32, fill=STEEL[2])

    # Plateau : tôle biseautée, quatre boulons.
    x, y, w, h = _region("base_top")
    canvas.bevel(x, y, w, h, STEEL, base=3, up=2, down=1)
    for bx, by in ((1, 1), (11, 1), (1, 10), (11, 10)):
        canvas.rivet(x + bx, y + by, STEEL, base=4)
    x, y, w, h = _region("base_side")
    canvas.hline(x, y, w, STEEL[4])
    canvas.hline(x, y + 1, w, STEEL[1])

    # Boîte à bornes en bakélite ; prise de câble 6×6 à l'arrière.
    x, y, w, h = _region("box_back")
    canvas.bevel(x, y, w, h, BAKELITE, base=3, up=2, down=2)
    canvas.rect(x + 1, y + 2, 6, 6, BRASS[3])
    canvas.hline(x + 1, y + 2, 6, BRASS[5])
    canvas.vline(x + 1, y + 2, 6, BRASS[4])
    canvas.hline(x + 1, y + 7, 6, BRASS[1])
    canvas.vline(x + 6, y + 2, 6, BRASS[1])
    canvas.bevel(x + 2, y + 3, 4, 4, COPPER, base=2, up=2, down=1)
    canvas.rect(x + 3, y + 4, 2, 2, COPPER[3])
    canvas.px(x + 3, y + 4, COPPER[5])
    canvas.bevel(*_region("box_plain"), BAKELITE, base=3, up=1, down=1)
    x, y, w, h = _region("box_side")
    canvas.vline(x, y, h, BAKELITE[4])
    canvas.vline(x + 1, y, h, BAKELITE[2])
    x, y, w, h = _region("box_top")
    canvas.hline(x, y, w, BAKELITE[5])
    canvas.hline(x, y + 1, w, BAKELITE[4])

    # Bobines : une colonne = un fil, l'enroulement tourne autour de la couronne.
    x, y, w, h = _region("coil_outer")
    for i, tone in enumerate((3, 5, 2, 4)):
        canvas.vline(x + i, y, h, COPPER[tone])
    x, y, w, h = _region("coil_face")
    for i, tone in enumerate((3, 5, 2, 4)):
        canvas.vline(x + i, y, h, COPPER[tone])
    canvas.hline(x, y + h - 1, w, COPPER[1])

    # Stator : tôles empilées, une ligne sur deux plus sombre.
    for name in ("stator_outer", "stator_inner"):
        x, y, w, h = _region(name)
        for j in range(h):
            canvas.hline(x, y + j, w, STEEL[(5 if j % 2 == 0 else 3) - (1 if name == "stator_inner" else 0)])
    x, y, w, h = _region("stator_face")
    canvas.hline(x, y, w, STEEL[5])
    canvas.hline(x, y + 1, w, STEEL[3])

    # Rotor : tambour sombre à encoches de cuivre.
    x, y, w, h = _region("rotor_side")
    canvas.vline(x, y, h, STEEL[2])
    canvas.vline(x + 1, y, h, COPPER[3])
    x, y, w, h = _region("rotor_face")
    canvas.rect(x, y, w, h, STEEL[2])
    canvas.rect(x + 1, y + 1, 4, 4, COPPER[2])
    canvas.rect(x + 2, y + 2, 2, 2, STEEL[5])

    # Palier avant : montant en acier et coussinet en laiton.
    x, y, w, h = _region("pillar_face")
    canvas.bevel(x, y, w, h, STEEL, base=3, up=1, down=1)
    canvas.vline(x + 2, y + 2, 5, STEEL[4])
    canvas.vline(x + 5, y + 2, 5, STEEL[2])
    x, y, w, h = _region("pillar_side")
    canvas.vline(x, y, h, STEEL[4])
    canvas.vline(x + 1, y, h, STEEL[2])
    x, y, w, h = _region("bearing_face")
    canvas.bevel(x, y, w, h, BRASS, base=3, up=2, down=2)
    canvas.bevel(*_region("bearing_side"), BRASS, base=3, up=1, down=1)

    # Manivelle : moyeu en laiton, bras en acier clair, poignée en bakélite rouge-brun.
    x, y, w, h = _region("hub_face")
    canvas.bevel(x, y, w, h, BRASS, base=3, up=2, down=2)
    canvas.rect(x + 1, y + 1, 2, 2, STEEL[1])
    canvas.px(x + 1, y + 1, STEEL[4])
    canvas.bevel(*_region("hub_side"), BRASS, base=3, up=1, down=1)
    x, y, w, h = _region("arm_face")
    canvas.hline(x, y, w, STEEL[6])
    canvas.hline(x, y + 1, w, STEEL[4])
    canvas.hline(*_region("arm_edge")[:3], STEEL[5])
    x, y, w, h = _region("handle_side")
    canvas.px(x, y, RED[3])
    canvas.px(x, y + 1, RED[2])
    canvas.px(x, y + 2, BRASS[3])
    x, y, w, h = _region("handle_face")
    canvas.rect(x, y, w, h, RED[2])
    canvas.px(x, y, RED[4])

    # Berceau sous la couronne.
    x, y, w, h = _region("cradle_face")
    canvas.hline(x, y, w, STEEL[4])
    canvas.hline(x, y + 1, w, STEEL[2])
    x, y, w, h = _region("cradle_side")
    canvas.hline(x, y, w, STEEL[4])
    canvas.hline(x, y + 1, w, STEEL[2])
    canvas.save("block/hand_crank_dynamo")


# ------------------------------------------------------------- établi électronique

def workbench_top():
    """Plateau en bois : quatre planches, joints sombres, cornières en laiton."""
    canvas = Canvas(fill=BAKELITE[4])
    for y0 in (0, 4, 8, 12):
        canvas.hline(0, y0, 16, BAKELITE[5])
        canvas.hline(0, y0 + 3, 16, BAKELITE[2])
    for x, y, w in ((2, 1, 5), (9, 2, 4), (4, 5, 3), (11, 6, 4), (1, 9, 4), (8, 10, 6), (3, 14, 5), (12, 13, 3)):
        canvas.hline(x, y, w, BAKELITE[3])
    for x, y in ((0, 0), (14, 0), (0, 14), (14, 14)):
        canvas.rivet(x, y, BRASS, base=3)
    canvas.save("block/electronic_workbench_top")


def workbench_side():
    """(0,0) 16×2 chant ; (0,2) 10×3 tiroir ; (10,2) 2×9 pied ; (0,6) 10×1 tablette ;
    (12,2) 4×4 bois de bout ; (0,11) 16×3 dosseret."""
    canvas = Canvas(fill=BAKELITE[3])
    canvas.hline(0, 0, 16, BAKELITE[5])
    canvas.hline(0, 1, 16, BAKELITE[2])
    canvas.bevel(0, 2, 10, 3, BAKELITE, base=3, up=2, down=2)
    canvas.hline(3, 3, 4, BRASS[4])
    canvas.px(6, 3, BRASS[2])
    canvas.vline(10, 2, 9, STEEL[4])
    canvas.vline(11, 2, 9, STEEL[2])
    canvas.hline(10, 10, 2, STEEL[1])
    canvas.hline(0, 6, 10, BAKELITE[4])
    canvas.rect(12, 2, 4, 4, BAKELITE[2])
    canvas.bevel(0, 11, 16, 3, BAKELITE, base=3, up=2, down=1)
    for x in (1, 13):
        canvas.rivet(x, 12, BRASS, base=3)
    canvas.save("block/electronic_workbench_side")


def workbench_parts():
    """Atlas des accessoires ; les coordonnées sont reprises par make_models.py."""
    canvas = Canvas(fill=STEEL[3])
    # Plaque d'essai 8×6 : rails rouge et noir, rangées de trous, rainure centrale.
    canvas.rect(0, 0, 8, 6, IVORY[3])
    canvas.hline(0, 0, 8, RED[3])
    canvas.hline(0, 5, 8, STEEL[2])
    for y in (1, 4):
        for x in range(0, 8, 2):
            canvas.px(x, y, IVORY[1])
    for y in (2, 3):
        for x in range(1, 8, 2):
            canvas.px(x, y, IVORY[1])
    canvas.hline(0, 6, 8, IVORY[2])
    # Circuit intégré DIP : (8,0) dessus 4×2, (8,2) flanc 4×1 avec ses pattes.
    canvas.rect(8, 0, 4, 2, STEEL[0])
    canvas.px(8, 0, IVORY[2])
    canvas.hline(9, 1, 2, STEEL[2])
    for x, tone in enumerate((STEEL[6], STEEL[0], STEEL[6], STEEL[0])):
        canvas.px(8 + x, 2, tone)
    # Bobine d'étain : (12,0) flasque 4×4, (12,4) fil enroulé 4×4.
    canvas.bevel(12, 0, 4, 4, STEEL, base=2, up=2, down=1)
    canvas.rect(13, 1, 2, 2, INK)
    for j, tone in enumerate((6, 4, 5, 3)):
        canvas.hline(12, 4 + j, 4, STEEL[tone])
    # Résistance couchée 3×1 (dessus puis flanc) et ses anneaux.
    for y, tones in ((7, (IVORY[3], RED[3], IVORY[2])), (8, (IVORY[1], RED[1], IVORY[1]))):
        for x, tone in enumerate(tones):
            canvas.px(x, y, tone)
    # DEL rouge : (3,7) dessus 2×2, (3,9) flanc 2×2.
    canvas.rect(3, 7, 2, 2, RED[3])
    canvas.px(3, 7, RED[5])
    canvas.hline(3, 9, 2, RED[4])
    canvas.hline(3, 10, 2, RED[2])
    # Condensateur électrolytique : (5,7) dessus 2×2, (5,9) flanc 2×2.
    canvas.rect(5, 7, 2, 2, STEEL[5])
    canvas.px(5, 7, STEEL[6])
    canvas.px(6, 8, STEEL[3])
    canvas.vline(5, 9, 2, STEEL[1])
    canvas.vline(6, 9, 2, STEEL[6])
    # Laiton (8,8) 4×4, acier (12,8) 4×4.
    canvas.bevel(8, 8, 4, 4, BRASS, base=3, up=2, down=2)
    canvas.bevel(12, 8, 4, 4, STEEL, base=4, up=2, down=2)
    # Manche du fer : (0,11) 5×2, bout 2×2 en (5,11).
    canvas.hline(0, 11, 5, RED[3])
    canvas.hline(0, 12, 5, RED[2])
    canvas.px(0, 11, RED[1])
    canvas.px(0, 12, RED[0])
    canvas.rect(5, 11, 2, 2, RED[2])
    canvas.px(5, 11, RED[4])
    # Verre allumé de la lampe (0,13) 4×3 ; abat-jour vert (8,12) 6×4.
    canvas.rect(0, 13, 4, 3, GLOW[3])
    canvas.rect(1, 14, 2, 1, GLOW[5])
    canvas.hline(8, 12, 6, PHOSPHOR[3])
    canvas.rect(8, 13, 6, 2, PHOSPHOR[2])
    canvas.hline(8, 15, 6, PHOSPHOR[1])
    canvas.px(9, 12, PHOSPHOR[4])
    canvas.save("block/electronic_workbench_parts")


# ------------------------------------------------------------------ établi logique
# Même meuble que l'établi électronique (mêmes textures de bois et de pieds) ;
# seuls la platine et les accessoires sont propres à cet établi.

def logic_board():
    """Platine d'essai logique : (0,0) dessus 14×12, (0,12) chant 14×1."""
    canvas = Canvas(fill=PHOSPHOR[2])
    canvas.bevel(0, 0, 14, 12, PHOSPHOR, base=2)
    for x, y, w in ((2, 3, 4), (8, 3, 4), (4, 8, 6)):     # pistes
        canvas.hline(x, y, w, PHOSPHOR[3])
    for x in (2, 6, 7, 11):
        canvas.vline(x, 8, 2, PHOSPHOR[1])
    for x, y in ((0, 0), (13, 0), (0, 11), (13, 11)):     # vis
        canvas.px(x, y, BRASS[4])
    canvas.hline(0, 12, 14, PHOSPHOR[1])
    canvas.save("block/logic_workbench_board")


def logic_parts():
    """Atlas des accessoires ; les coordonnées sont reprises par make_models.py."""
    canvas = Canvas(fill=STEEL[3])
    # Panneau 12×5 : porte ET noire sur ivoire.
    canvas.rect(0, 0, 12, 5, IVORY[3])
    canvas.ascii(["..XXXX....",
                  "XXX...X...",
                  "..X....XXX",
                  "XXX...X...",
                  "..XXXX...."], {"X": INK}, x0=1)
    # Circuit DIP : (0,5) dessus 5×3 avec son encoche, (0,8) flanc à pattes 5×1.
    canvas.rect(0, 5, 5, 3, STEEL[1])
    canvas.hline(0, 5, 5, STEEL[3])
    canvas.px(0, 6, IVORY[2])
    for x in range(5):
        canvas.px(x, 8, STEEL[0] if x % 2 else STEEL[6])
    # DEL allumée en (5,5), éteinte en (7,5) : dessus 2×2 puis flanc 2×1.
    canvas.rect(5, 5, 2, 2, RED[4])
    canvas.px(5, 5, RED[5])
    canvas.hline(5, 7, 2, RED[3])
    canvas.rect(7, 5, 2, 2, RED[1])
    canvas.px(7, 5, RED[2])
    canvas.hline(7, 7, 2, RED[0])
    # Interrupteur : (9,5) embase 2×3, (9,8) flanc 2×1 ; (11,5) levier ivoire 2×2.
    canvas.rect(9, 5, 2, 3, STEEL[1])
    canvas.hline(9, 8, 2, STEEL[0])
    canvas.rect(11, 5, 2, 2, IVORY[3])
    canvas.px(11, 5, IVORY[4])
    canvas.hline(11, 6, 2, IVORY[2])
    canvas.save("block/logic_workbench_parts")


# ------------------------------------------------------------------- banc de test

def test_bench_front():
    """Façade 16×16 ; la ligne v correspond à y = 16 − v (lignes 1 à 14 visibles)."""
    canvas = Canvas(fill=STEEL[5])
    canvas.bevel(0, 1, 16, 14, STEEL, base=5, up=1, down=2)
    # Logement du tube, caché en grande partie par la lunette.
    canvas.rect(2, 3, 9, 9, STEEL[1])
    # Repères gravés autour de la lunette.
    for x, y in ((2, 2), (10, 2), (2, 12), (10, 12)):
        canvas.px(x, y, STEEL[2])
    # Gravures sous les bornes.
    canvas.hline(2, 14, 5, STEEL[2])
    canvas.hline(12, 14, 3, STEEL[2])
    canvas.save("block/test_bench_front")


def test_bench_screen():
    """Tube 9×9 : réticule discret et sinusoïde verte."""
    canvas = Canvas(fill=PHOSPHOR[1])
    for k in range(0, 9, 2):                     # réticule en pointillés
        canvas.px(k, 4, PHOSPHOR[2])
        canvas.px(4, k, PHOSPHOR[2])
    trace = (4, 2, 1, 2, 4, 6, 7, 6, 4)          # ordonnée de la trace, colonne par colonne
    for x, y in enumerate(trace):
        previous = trace[max(x - 1, 0)]
        for j in range(min(y, previous) + 1, max(y, previous)):
            canvas.px(x, j, PHOSPHOR[3])
        canvas.px(x, y, PHOSPHOR[4] if y in (1, 7) else PHOSPHOR[3])
    canvas.save("block/test_bench_screen")


def test_bench_sheet_metal():
    """Flanc à ouïes d'aération, dos avec plaque signalétique, capot."""
    def panel():
        canvas = Canvas(fill=STEEL[3])
        canvas.bevel(0, 1, 16, 14, STEEL, base=3, up=2, down=2)
        for x, y in ((1, 2), (13, 2), (1, 12), (13, 12)):
            canvas.rivet(x, y, STEEL, base=4)
        return canvas

    canvas = panel()
    for y in (5, 7, 9, 11):
        canvas.hline(4, y, 8, STEEL[0])
        canvas.hline(4, y + 1, 8, STEEL[5])
    canvas.save("block/test_bench_side")

    canvas = panel()
    canvas.bevel(4, 3, 8, 4, BRASS, base=3, up=2, down=2)
    canvas.hline(5, 4, 6, BRASS[1])
    canvas.hline(5, 5, 4, BRASS[1])
    for y in (9, 11):
        for x in (3, 9):
            canvas.hline(x, y, 4, STEEL[0])
            canvas.hline(x, y + 1, 4, STEEL[5])
    canvas.save("block/test_bench_back")

    canvas = Canvas(fill=STEEL[3])
    canvas.bevel(0, 0, 16, 16, STEEL, base=3, up=2, down=2)
    canvas.bevel(1, 1, 14, 14, STEEL, base=4, up=1, down=1)
    for y in (3, 12):
        for x in (3, 9):
            canvas.hline(x, y, 4, STEEL[1])
    canvas.save("block/test_bench_top")


def test_bench_parts():
    """Lunette, boutons, bornes bananes, voyant, poignée et pieds."""
    canvas = Canvas(fill=BAKELITE[1])
    # (0,0) 5×5 : bakélite noire de la lunette.
    canvas.rect(0, 0, 5, 5, STEEL[1])
    canvas.hline(0, 0, 5, STEEL[2])
    # Bouton : (6,0) face 2×2 avec son index ivoire, (8,0) flanc 2×2.
    canvas.rect(6, 0, 2, 2, BAKELITE[2])
    canvas.px(6, 0, IVORY[4])
    canvas.px(7, 1, BAKELITE[0])
    canvas.rect(8, 0, 2, 2, BAKELITE[1])
    canvas.hline(8, 0, 2, BAKELITE[3])
    # Bananes rouge (10,0) et noire (12,0), 2×2 ; flancs en dessous.
    for x, face, side in ((10, (RED[4], RED[3], RED[3], RED[2]), RED[1]),
                          (12, (STEEL[3], STEEL[1], STEEL[1], INK), INK)):
        for i, tone in enumerate(face):
            canvas.px(x + i % 2, i // 2, tone)
        canvas.rect(x, 2, 2, 2, side)
    # Voyant ambre (14,0) 2×2.
    canvas.rect(14, 0, 2, 2, GLOW[2])
    canvas.px(14, 0, GLOW[4])
    canvas.px(15, 1, GLOW[1])
    # (0,6) 10×2 : poignée en bakélite ; (0,8) 2×2 : pied en caoutchouc.
    canvas.rect(0, 6, 10, 2, BAKELITE[3])
    canvas.hline(0, 6, 10, BAKELITE[5])
    canvas.rect(0, 8, 2, 2, INK)
    canvas.hline(0, 8, 2, STEEL[2])
    canvas.save("block/test_bench_parts")


# ------------------------------------------------------- phase 4 : carte (PCB)

def pcb_board():
    """Dessus du circuit imprimé, 16×16 : u = x, v = z (avant en haut de l'image)."""
    canvas = Canvas(fill=PHOSPHOR[2])
    canvas.bevel(0, 0, 16, 16, PHOSPHOR, base=2)
    # Pistes de cuivre : du connecteur central vers les bords et le bornier.
    for x, y, w in ((2, 7, 4), (10, 7, 4), (4, 5, 2), (10, 9, 2), (2, 14, 3), (11, 14, 3)):
        canvas.hline(x, y, w, COPPER[4])
    for x, y, h in ((7, 2, 4), (8, 10, 3), (5, 2, 3), (10, 9, 4), (1, 7, 6), (14, 7, 6), (5, 12, 2)):
        canvas.vline(x, y, h, COPPER[4])
    for x, y in ((6, 11), (9, 5), (13, 4), (2, 6), (13, 13), (6, 14)):     # traversées
        canvas.px(x, y, BRASS[5])
    # Empreintes dorées des contacts, au milieu de l'avant et des côtés.
    for k in (5, 7, 10):
        canvas.vline(k, 0, 2, BRASS[4])
        canvas.hline(0, k, 2, BRASS[4])
        canvas.hline(14, k, 2, BRASS[4])
    for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):                      # trous de fixation
        canvas.px(x, y, INK)
    canvas.save("block/pcb_board")


def pcb_parts():
    """Atlas des composants de la carte ; coordonnées reprises par make_models.py."""
    canvas = Canvas(fill=PHOSPHOR[1])
    # (0,0) 16×1 : chant du stratifié.
    canvas.hline(0, 0, 16, PHOSPHOR[1])
    for x in range(1, 16, 4):
        canvas.px(x, 0, PHOSPHOR[0])
    # Circuit DIP vertical : (0,1) dessus 3×6 ; (3,1) flanc long 6×2 ; (3,3) bout 3×2.
    canvas.rect(0, 1, 3, 6, STEEL[1])
    canvas.vline(0, 1, 6, STEEL[3])
    canvas.px(1, 1, IVORY[2])
    canvas.vline(1, 3, 3, STEEL[2])
    for x in range(6):
        canvas.px(3 + x, 1, STEEL[1])
        canvas.px(3 + x, 2, STEEL[6] if x % 2 == 0 else STEEL[0])
    canvas.rect(3, 3, 3, 2, STEEL[0])
    canvas.hline(3, 3, 3, STEEL[2])
    # Circuit DIP horizontal : (9,1) dessus 4×2.
    canvas.rect(9, 1, 4, 2, STEEL[1])
    canvas.hline(9, 1, 4, STEEL[3])
    canvas.px(9, 2, IVORY[2])
    # Condensateur : (0,7) dessus 2×2 ; (2,7) flanc 2×3.
    canvas.rect(0, 7, 2, 2, STEEL[5])
    canvas.px(0, 7, STEEL[6])
    canvas.px(1, 8, STEEL[3])
    canvas.vline(2, 7, 3, BLUEPRINT[3])
    canvas.vline(3, 7, 3, IVORY[2])
    # Bornier : (4,7) dessus rouge 4×3 ; (8,7) dessus noir 4×3 ; flancs en (4,10) et (8,10).
    for x, top, side, dark in ((4, RED[3], RED[2], RED[1]), (8, STEEL[2], STEEL[1], STEEL[0])):
        canvas.rect(x, 7, 4, 3, top)
        canvas.hline(x, 7, 4, RED[4] if x == 4 else STEEL[4])
        canvas.rect(x + 1, 8, 2, 1, STEEL[5])
        canvas.px(x + 1, 8, STEEL[6])
        canvas.rect(x, 10, 4, 2, side)
        canvas.rect(x + 1, 11, 2, 1, INK)
        canvas.px(x, 11, dark)
    # Connecteur central : (0,12) dessus 5×4 ; (5,12) flanc 5×3.
    canvas.rect(0, 12, 5, 4, STEEL[1])
    canvas.hline(0, 12, 5, STEEL[3])
    canvas.vline(0, 12, 4, STEEL[3])
    for x, y in ((1, 13), (3, 13), (1, 14), (3, 14)):
        canvas.px(x, y, INK)
    canvas.rect(5, 12, 5, 3, STEEL[0])
    canvas.hline(5, 12, 5, STEEL[2])
    # Or : (10,12) 3×3 (contacts et broches).
    canvas.rect(10, 12, 3, 3, BRASS[4])
    canvas.hline(10, 12, 3, BRASS[5])
    canvas.vline(10, 12, 3, BRASS[5])
    # Résistance CMS : (12,7) 3×2.
    canvas.rect(12, 7, 3, 2, STEEL[1])
    canvas.vline(12, 7, 2, STEEL[6])
    canvas.vline(14, 7, 2, STEEL[5])
    # Voyant : éteint en (12,9), allumé en (14,9), 2×2.
    canvas.rect(12, 9, 2, 2, PHOSPHOR[1])
    canvas.px(12, 9, PHOSPHOR[2])
    canvas.rect(14, 9, 2, 2, PHOSPHOR[3])
    canvas.px(14, 9, PHOSPHOR[4])
    canvas.px(15, 10, PHOSPHOR[4])
    canvas.save("block/pcb_parts")


# ---------------------------------------------------------- phase 4 : machines

def material(name, ramp, base, grain=()):
    """Matière unie 16×16 : arêtes haute et gauche claires (lues par toutes les faces)."""
    canvas = Canvas(fill=ramp[base])
    for x, y in grain:
        canvas.hline(x, y, 3, ramp[base - 1])
    canvas.hline(0, 0, 16, ramp[min(base + 1, len(ramp) - 1)])
    canvas.vline(0, 0, 16, ramp[min(base + 1, len(ramp) - 1)])
    canvas.save(f"block/{name}")


def machine_materials():
    grain = ((3, 2), (9, 3), (5, 6), (12, 8), (2, 10), (8, 12), (4, 14))
    material("machine_steel", STEEL, 5, grain)
    material("machine_iron", STEEL, 2, grain)
    material("machine_black", STEEL, 1)
    material("machine_brass", BRASS, 3, grain)
    material("machine_red", RED, 2, grain)
    material("machine_copper", COPPER, 3, grain)
    material("machine_lamp_off", PHOSPHOR, 1)
    for name, ramp in (("machine_lamp_on", PHOSPHOR[1:]), ("machine_heat", GLOW[:4]),
                       ("machine_uv_on", UV[1:]), ("machine_uv_off", [UV[0], GLASS[0], GLASS[1], GLASS[2]])):
        canvas = Canvas(fill=ramp[2])
        canvas.hline(0, 0, 16, ramp[3])
        canvas.vline(0, 0, 16, ramp[3])
        for x in range(2, 16, 4):
            canvas.px(x, 1, ramp[-1])
            canvas.px(x + 1, 0, ramp[-1])
        canvas.save(f"block/{name}")


def machine_casing():
    """Meuble commun aux quatre machines : flancs, façade, dessus et dos à prise."""
    # Flancs : lignes 2 à 9 pour le coffret arrière, 10 à 15 pour le socle.
    canvas = Canvas(fill=STEEL[3])
    canvas.bevel(0, 2, 16, 8, STEEL, base=3, up=2, down=1)
    for y in (4, 6):
        canvas.hline(5, y, 6, STEEL[1])
        canvas.hline(5, y + 1, 6, STEEL[5])
    canvas.bevel(0, 10, 16, 6, STEEL, base=3, up=2, down=2)
    for x in (1, 13):
        canvas.rivet(x, 12, STEEL, base=4)
    canvas.save("block/machine_side")

    # Façade (lignes 10 à 15) : ouïes au centre, logements du voyant et des boutons.
    canvas = Canvas(fill=STEEL[3])
    canvas.bevel(0, 10, 16, 6, STEEL, base=3, up=2, down=2)
    canvas.rect(1, 11, 4, 4, STEEL[1])
    canvas.rect(10, 11, 5, 4, STEEL[2])
    for x in (6, 8):
        canvas.vline(x, 11, 4, STEEL[0])
        canvas.vline(x + 1, 11, 4, STEEL[4])
    canvas.save("block/machine_front")

    canvas = Canvas(fill=STEEL[3])
    canvas.bevel(0, 0, 16, 16, STEEL, base=3, up=2, down=2)
    canvas.bevel(1, 1, 14, 14, STEEL, base=2, up=1, down=1)
    canvas.save("block/machine_top")

    # Dos : la même prise réseau que les convertisseurs, au centre de la face.
    canvas = Canvas(fill=STEEL[3])
    canvas.bevel(0, 2, 16, 14, STEEL, base=3, up=2, down=2)
    canvas.rect(2, 3, 12, 10, STEEL[2])
    for x, y in ((1, 13), (13, 13)):
        canvas.rivet(x, y, BRASS, base=3)
    _grid_port(canvas)
    canvas.save("block/machine_back")


def etching_surface():
    """Perchlorure de fer : liquide brun ambré, reflets et bulles (au repos, en marche)."""
    for name, bubbles in (("etching_station_liquid", ()),
                          ("etching_station_liquid_on", ((3, 3), (8, 2), (11, 5), (5, 6), (2, 7), (9, 7)))):
        canvas = Canvas(fill=COPPER[1])
        for x, y, w in ((2, 2, 4), (8, 4, 3), (3, 6, 3)):
            canvas.hline(x, y, w, COPPER[2])
        for x, y in bubbles:
            canvas.px(x, y, BRASS[5])
            canvas.px(x + 1, y, BRASS[3])
            canvas.px(x, y + 1, BRASS[3])
        canvas.save(f"block/{name}")

    # Paroi avant du bac (14×5) : hublot qui montre le niveau du liquide.
    canvas = Canvas(fill=STEEL[5])
    canvas.hline(0, 0, 16, STEEL[6])
    canvas.vline(0, 0, 16, STEEL[6])
    canvas.rect(3, 1, 8, 3, COPPER[1])
    canvas.hline(3, 1, 8, GLASS[2])
    canvas.hline(3, 2, 8, COPPER[2])
    canvas.px(4, 1, GLASS[4])
    canvas.save("block/etching_station_tank")


def cnc_board():
    """Carte bridée sur la table (10×8) : pistes et trous déjà percés."""
    canvas = Canvas(fill=PHOSPHOR[2])
    canvas.bevel(0, 0, 10, 8, PHOSPHOR, base=2)
    for x, y, w in ((1, 2, 5), (4, 5, 5)):
        canvas.hline(x, y, w, COPPER[4])
    canvas.vline(6, 2, 4, COPPER[4])
    for x, y in ((1, 2), (8, 2), (1, 5), (8, 5), (4, 2), (4, 5)):
        canvas.px(x, y, INK)
    canvas.save("block/cnc_drill_board")


def soldering_textures():
    """Tapis antistatique, façade de la station (6×6) et fil d'étain enroulé."""
    canvas = Canvas(fill=BLUEPRINT[2])
    canvas.bevel(0, 0, 16, 16, BLUEPRINT, base=2, up=1, down=1)
    for x, y in ((3, 4), (11, 3), (7, 8), (4, 11), (12, 10)):
        canvas.px(x, y, BLUEPRINT[3])
    canvas.save("block/soldering_station_mat")

    for name, digits, knob in (("soldering_station_panel", PHOSPHOR[1], STEEL[5]),
                               ("soldering_station_panel_on", PHOSPHOR[3], GLOW[3])):
        canvas = Canvas(fill=IVORY[2])
        canvas.bevel(0, 0, 6, 6, IVORY, base=2, up=1, down=1)
        canvas.rect(1, 1, 4, 2, PHOSPHOR[0])
        for x, y in ((2, 1), (2, 2), (4, 1), (4, 2)):
            canvas.px(x, y, digits)
        canvas.px(2, 4, STEEL[1])
        canvas.px(3, 4, knob)
        canvas.save(f"block/{name}")

    canvas = Canvas(fill=STEEL[5])
    for x, tone in enumerate((6, 4, 5, 3) * 4):
        canvas.vline(x, 0, 16, STEEL[tone])
    canvas.save("block/soldering_station_wire")


# ------------------------------------------------------ phase 4 : câbles de bus

# Profil d'une face, d'un bord à l'autre : symétrique, pour que les rotations du
# multipart raccordent toujours les conducteurs. « s » = gaine, chiffre = conducteur.
BUS_CABLES = {
    # nom : (largeur, rampe des conducteurs, profil)
    "signal_cable": (4, PHOSPHOR, "s33s"),
    "bus_cable_8": (6, BLUEPRINT, "s4114s"),
    "bus_cable_16": (8, GLOW, "s3s22s3s"),
    "bus_cable_32": (10, UV, "3s4s22s4s3"),
}


def bus_cables():
    for name, (width, ramp, profile) in BUS_CABLES.items():
        sheath = BAKELITE[1] if name == "signal_cable" else STEEL[1]
        tones = [sheath if c == "s" else ramp[int(c)] for c in profile]
        # (0,0) 16×largeur : la nappe vue de côté, couchée le long de u.
        canvas = Canvas(fill=sheath)
        for row, tone in enumerate(tones):
            canvas.hline(0, row, 16, tone)
        canvas.save(f"block/{name}")

        # Manchon (largeur + 1) en (0,0) avec son repère coloré.
        canvas = Canvas(fill=STEEL[2])
        size = width + 1
        canvas.rect(0, 0, size, size, STEEL[2])
        canvas.hline(0, 0, size, STEEL[4])
        canvas.vline(0, 0, size, STEEL[4])
        inner = max(size - 4, 1)
        start = (size - inner) // 2
        canvas.rect(start, start, inner, inner, ramp[2])
        canvas.hline(start, start, inner, ramp[3])
        canvas.save(f"block/{name}_joint")

        # Section du câble (largeur × largeur) en (0,0).
        canvas, y0 = Canvas(fill=sheath), 0
        if width == 4:
            canvas.rect(1, y0 + 1, 2, 2, COPPER[3])
            canvas.px(1, y0 + 1, COPPER[5])
        else:
            for j in range(1, width - 1, 2):
                for i in range(1, width - 1, 2):
                    canvas.px(i, y0 + j, ramp[3 if (i + j) % 4 == 2 else 2])
                    canvas.px(i + 1 if i + 1 < width - 1 else i, y0 + j, COPPER[4])
        canvas.save(f"block/{name}_end")


def main():
    pcb_board()
    pcb_parts()
    machine_materials()
    machine_casing()
    etching_surface()
    cnc_board()
    soldering_textures()
    bus_cables()
    workbench_top()
    workbench_side()
    workbench_parts()
    logic_board()
    logic_parts()
    test_bench_front()
    test_bench_screen()
    test_bench_sheet_metal()
    test_bench_parts()
    copper_cable()
    copper_cable_joint()
    lamp_base()
    lamp_socket()
    lamp_filament("lamp_filament", STEEL[2], COPPER[1], COPPER[1])
    lamp_filament("lamp_filament_lit", GLOW[1], GLOW[5], GLOW[5])
    lamp_glass("lamp_glass", GLASS, (70, 200, 130))
    lamp_glass("lamp_glass_lit", [GLOW[2], GLOW[2], GLOW[3], GLOW[4], GLOW[5]], (150, 220, 170))
    for name, ramp, accent, front, back, kind in (
            ("fe_to_grid_converter", BAKELITE, COPPER, "grid", "fe", "coil"),
            ("grid_to_fe_converter", STEEL, RED, "fe", "grid", "cell")):
        converter_plate(f"{name}_front", ramp, front)
        converter_plate(f"{name}_back", ramp, back)
        converter_side(f"{name}_side", ramp, accent)
        converter_parts(f"{name}_bed", ramp, kind)
    hand_crank_dynamo()


if __name__ == "__main__":
    main()
