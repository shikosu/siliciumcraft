"""Modèles de la phase 13 (industrie, livraison 5) : ligne de composants passifs,
ligne de transistors et leurs modèles d'items.

Usage : python3 art/make_models_phase13.py
Mêmes conventions et même bâti de ligne que make_models_phase10.py : couloir
y 12..15, z 3..13 laissé libre ; vu de face, les x élevés (l'entrée) sont à gauche.
"""
import make_models_phase10 as line
from make_models import lamp_box, solid
from make_models_phase5 import cylinder
from make_models_phase10 import (back_wall, base, face_plate, glass_front, glass_roof, glow, portals,
                                 top_connector, top_frame, transport)

# Comme en phases 11 et 12, les tables de phase10 ne sont complétées qu'en mémoire.
line.TEXTURES.update({k: k for k in (
    "passive_sand", "passive_brown", "passive_powder", "passive_pane", "discrete_magenta", "discrete_quartz", "discrete_silicon")})
line.TEXTURES.update({f"{name}{s}": f"{name}{s}" for s in ("", "_on") for name in (
    "passive_tape", "passive_print", "passive_fire", "passive_reel", "passive_paper",
    "discrete_furnace", "discrete_disc", "discrete_frame", "discrete_reel", "discrete_paper")})
line.PARTS.update({"passives_line": 3, "discretes_line": 3})


def anim(name, lit):
    return f"{name}_on" if lit else name


def ends_of(part):
    return ("east",) if part == 0 else ("west",) if part == 2 else ()


# ---------------------------------------------------------------- bâti commun

def niche_base(x0, x1, y0=1.5, y1=9, back="iron"):
    """Meuble bas creusé en façade sur x0..x1, y0..y1, jusqu'à z = 4 ; `back` : matière du fond."""
    boxes = [((0, 1, 4), (16, 11, 15)), ((0, 1, 1), (16, y0, 4)), ((0, y1, 1), (16, 11, 4))]
    if x0 > 0:
        boxes.append(((0, y0, 1), (x0, y1, 4)))
    if x1 < 16:
        boxes.append(((x1, y0, 1), (16, y1, 4)))
    result = base(tuple(boxes))
    # Fond uni, pour détacher les organes posés devant.
    result.append(solid((x0, y0, 3.75), (x1, y1, 4), back, skip=("south", "east", "west", "up", "down")))
    return result


def band(ends, body, edge):
    """Large bandeau à deux liserés en façade, repris sur les longerons hauts."""
    skip = [e for e in ("east", "west") if e not in ends]
    result = [solid((0, y0, 0.75), (16, y1, 1), material, skip=("south", *skip))
              for y0, y1, material in ((9, 9.5, edge), (9.5, 11, body), (11, 11.5, edge))]
    result += top_frame(material=body)
    result.append(solid((0, 15, 0.75), (16, 15.5, 1), edge, skip=("south", *skip)))
    return result


def shell(part, body, edge):
    """Courroie, ouvertures des bouts, fond du capot et bandeau."""
    ends = ends_of(part)
    return band(ends, body, edge) + transport() + portals(ends) + back_wall(ends)


def open_tunnel(part):
    """Capot vitré (et connecteur de signal sur la case d'entrée)."""
    ends = ends_of(part)
    return glass_front(ends) + glass_roof(ends) + (top_connector() if part == 0 else [])


def side_controls(lit):
    """Voyant et arrêt, l'un sur l'autre, sur la joue d'entrée."""
    return [lamp_box((13.75, 6, 0.5), (15.25, 7.5, 1), lit, skip=("south",)),
            solid((13.75, 3.5, 0.5), (15.25, 5, 1), "red", skip=("south",))]


def strip(lo, hi, texture, lit):
    """Ruban vu de face : la texture sur la face nord, les chants clairs."""
    result = solid(lo, hi, "white", skip=("south",))
    result["faces"]["north"] = line.region("north", lo, hi, 0, 0, f"#{anim(texture, lit)}")
    result.update(glow(False))
    return result


def winder(x, texture, lit):
    """Bobine 7×7 (coin bas gauche en (x, 1,75)) : noyau, flasque découpée, moyeu."""
    cx = x + 3.5
    result = cylinder("z", cx, 5.25, 2, 3.75, 4, "black", skip=("south",))
    result.append(face_plate("north", (x, 1.75, 1.5), (x + 7, 8.75, 1.5), anim(texture, lit), False))
    result.append(solid((cx - 0.75, 4.5, 1), (cx + 0.75, 6, 1.5), "brass", skip=("south",)))
    return result


def pane(x0, x1, y0=1.5, y1=9):
    """Vitre devant une niche, dans un cadre d'acier."""
    result = [face_plate("north", (x0, y0, 0.6), (x1, y1, 0.6), "passive_pane", False)]
    for x in (x0 - 0.5, x1):
        result.append(solid((x, y0, 0.5), (x + 0.5, y1, 1), "steel", skip=("south", "up", "down")))
    result.append(solid((x0 - 0.5, y0 - 0.5, 0.5), (x1 + 0.5, y0, 1), "steel", skip=("south",)))
    return result


# ------------------------------------------------------- composants passifs

def casting(lit):
    """Case 0 : coulage de la bande (trémie de poudre, racle, bande sur rouleaux)."""
    result = niche_base(1, 13, 2)
    # Trémie vitrée et son bec.
    result.append(solid((7.75, 6.25, 1.25), (12.75, 9, 3.75), "steel", skip=("up", "south")))
    result.append(face_plate("north", (8.25, 6.75, 1.2), (12.25, 8.75, 1.2), "passive_powder", False))
    result.append(solid((9, 5.5, 1.5), (11.5, 6.25, 3.5), "iron", skip=("up",)))
    result.append(solid((9.75, 5, 1.75), (10.75, 5.5, 3), "passive_powder", skip=("up", "down")))
    # Racle et sa vis de réglage.
    result.append(solid((6.5, 5, 1), (7.25, 7.5, 3.75), "black", skip=()))
    result.append(solid((6.625, 7.5, 2), (7.125, 8.5, 2.5), "brass"))
    # Bande crème sur trois rouleaux.
    lo, hi = (1, 3.5, 1.25), (13, 5, 3.5)
    ribbon = solid(lo, hi, anim("passive_tape", lit), skip=("south", "down"))
    result.append(ribbon)
    for x in (1.5, 6, 11):
        result.append(solid((x, 2, 1.5), (x + 1.5, 3.5, 3.75), "steel", skip=("south", "up", "down")))
        result.append(solid((x + 0.5, 2.5, 1.25), (x + 1, 3, 1.5), "brass", skip=("south",)))
    return result + side_controls(lit) + open_tunnel(0)


def firing(lit):
    """Case 1 : impression des électrodes en façade et four de cuisson fermé."""
    liner = "reflow_liner_on" if lit else "reflow_liner"
    result = base()
    # Poste d'impression (à gauche vue de face) : cadre, masque et porte-racle.
    result.append(face_plate("north", (9.5, 3, 0.7), (14.5, 7, 0.7), anim("passive_print", lit), lit))
    for y in (2.5, 7):
        result.append(solid((9, y, 0.5), (15, y + 0.5, 1), "steel", skip=("south",)))
    for x in (9, 14.5):
        result.append(solid((x, 3, 0.5), (x + 0.5, 7, 1), "steel", skip=("south", "up", "down")))
    result.append(solid((10, 8, 0.25), (14, 8.75, 1), "black", skip=("south",)))
    # Porte du four : hublot rougeoyant et ailettes de refroidissement.
    result.append(face_plate("north", (3.5, 3, 0.7), (7.5, 7, 0.7), anim("passive_fire", lit), lit))
    for y in (2.5, 7):
        result.append(solid((3, y, 0.25), (8, y + 0.5, 1), "black", skip=("south",)))
    for x in (3, 7.5):
        result.append(solid((x, 3, 0.25), (x + 0.5, 7, 1), "black", skip=("south", "up", "down")))
    for x in (0.5, 1.75):
        result.append(solid((x, 2, 0), (x + 0.5, 8.5, 1), "iron", skip=("south",)))
    # Tunnel fermé : fond chauffant, allège, linteau et long hublot orangé.
    result.append(solid((0, 13, 13), (16, 15, 14), liner, skip=(), **glow(lit)))
    result.append(face_plate("north", (0, 12, 12.95), (16, 13, 12.95), liner, lit))
    result.append(solid((0, 11, 1), (16, 12, 2), "line_panel", skip=("down",)))
    result.append(solid((0, 14.5, 1), (16, 15, 3), "line_panel", skip=()))
    for x in (0, 7, 14.5):
        result.append(solid((x, 12, 1), (x + 1.5, 14.5, 2), "line_panel", skip=("down", "up")))
    result += [face_plate(d, (1.5, 12, 1.25), (14.5, 14.5, 1.25), "line_glass", False) for d in ("north", "south")]
    # Toit plein : deux cheminées et des ailettes entre elles.
    result.append(solid((0, 15, 3), (16, 15.5, 13), "iron", skip=()))
    for x in (1.5, 11.5):
        result.append(solid((x, 15.5, 5.5), (x + 3, 15.75, 10.5), "steel", skip=("down",)))
        result.append(solid((x + 0.5, 15.75, 6), (x + 2.5, 16, 10), "black", skip=("down",)))
    for x in (6.25, 7.75, 9.25):
        result.append(solid((x, 15.5, 4), (x + 0.5, 16, 12), "steel", skip=("down",)))
    return result


def reeling(lit):
    """Case 2 : mise en bobine derrière une vitre."""
    result = niche_base(1, 15, back="white")
    result += winder(1, "passive_reel", lit)
    # Bande de papier qui vient de l'entrée et s'enroule.
    result.append(strip((8, 5.75, 1.25), (15, 8.75, 1.45), "passive_paper", lit))
    result.append(solid((13.25, 4.75, 1.25), (14.75, 5.75, 3.75), "brass", skip=("south",)))
    # Petite bobine de film de couverture.
    result += cylinder("z", 11, 3.5, 1.75, 3.75, 4, "passive_sand", skip=("south",))
    result.append(solid((10.5, 3, 1.25), (11.5, 4, 1.75), "black", skip=("south",)))
    return result + pane(1, 15) + open_tunnel(2)


def passives_line(lit, part):
    body = (casting, firing, reeling)[part](lit)
    return body + shell(part, "passive_sand", "passive_brown")


# -------------------------------------------------------------- transistors

def diffusion(lit):
    """Case 0 : tube de diffusion en quartz, nacelle de tranches."""
    result = niche_base(1, 13, 2)
    result.append(face_plate("north", (2, 3, 3.6), (12, 8, 3.6), anim("discrete_furnace", lit), lit))
    # Nacelle et tranches debout.
    result.append(solid((3.5, 3.5, 1.75), (10.5, 4.25, 3), "iron"))
    for x in (4.5, 7, 9.5):
        result.append(solid((x - 0.5, 4.25, 2), (x + 0.5, 6.75, 2.75), "discrete_silicon", skip=("down",)))
    result.append(face_plate("north", (2, 3, 1), (12, 8, 1), "discrete_quartz", False))
    for y in (2.75, 7.5):
        result.append(solid((2, y, 0.75), (12, y + 0.75, 2), "line_light", skip=()))
    # Brides d'acier, berceaux et arrivée de gaz.
    for x in (1, 12):
        result.append(solid((x, 2.5, 0.5), (x + 1, 8.5, 3.75), "steel", skip=("south",)))
    for x in (3, 10):
        result.append(solid((x, 2, 1), (x + 1, 3, 3.75), "black", skip=("south", "down")))
    result.append(solid((12.25, 8.5, 1.5), (12.75, 9, 2), "brass", skip=("down", "up")))
    result.append(solid((6.5, 8, 1.25), (7.5, 9, 2.25), "brass", skip=("up",)))
    return result + side_controls(lit) + open_tunnel(0)


def bonding(lit):
    """Case 1 : tranche quadrillée sous la scie, puis soudure des fils d'or."""
    result = niche_base(1, 15, back="white")
    # Plateau, tranche (à gauche vue de face) et lame.
    result += cylinder("z", 11, 5.25, 2, 3.75, 6, "steel", skip=("south",))
    result.append(face_plate("north", (7.5, 1.75, 1.5), (14.5, 8.75, 1.5), anim("discrete_disc", lit), False))
    result.append(solid((12.5, 7.25, 0.75), (14.75, 9, 1.25), "black", skip=()))
    result.append(solid((13.25, 6.5, 0.875), (14, 7.25, 1.125), "brass", skip=("up",)))
    # Grille de connexion.
    result.append(strip((1, 1.75, 1.25), (6.75, 3.75, 2.5), "discrete_frame", lit))
    # Bras : colonne, fléau, tête et capillaire.
    result.append(solid((1.25, 3.75, 2.5), (2.5, 7.25, 3.75), "iron", skip=("down", "up", "south")))
    result.append(solid((1.25, 7.25, 1.25), (5.75, 8.5, 3.75), "steel", skip=("south",)))
    result.append(solid((4.5, 6.25, 1), (5.75, 7.25, 2.25), "black", skip=("up",)))
    result.append(solid((4.875, 3.75, 1.25), (5.375, 6.25, 1.75), "brass", skip=("up",)))
    # Boucle de fil d'or vers la puce voisine.
    result.append(solid((2.25, 3.75, 1.25), (3.75, 4.25, 2), "discrete_silicon", skip=("down", "south")))
    for lo, hi in (((2.75, 4.25), (3.25, 5)), ((3.25, 5), (4, 5.5)), ((4, 4.5), (4.875, 5))):
        result.append(solid((*lo, 1.25), (*hi, 1.5), "brass", skip=("south",)))
    # Caméra de centrage sur sa traverse, au-dessus du tunnel.
    result.append(solid((7, 15, 3), (9, 15.5, 13), "iron", skip=()))
    result.append(solid((6, 15.25, 6), (10, 15.875, 10), "black", skip=("down",)))
    result.append(solid((7, 15.875, 7), (9, 16, 9), "discrete_magenta", skip=("down",)))
    return result + open_tunnel(1)


def molding(lit):
    """Case 2 : presse à mouler les boîtiers noirs, puis mise en bobine."""
    liner = "reflow_liner_on" if lit else "reflow_liner"
    result = niche_base(1, 15, back="white")
    result += winder(1, "discrete_reel", lit)
    result.append(strip((8, 4.75, 1.25), (11, 8.75, 1.45), "discrete_paper", lit))
    # Presse (à gauche vue de face) : deux plateaux chauffants, moule noir, colonnes et vérin.
    result.append(solid((11, 1.5, 1.25), (15, 3, 3.75), "steel", skip=("south", "down")))
    result.append(solid((11.25, 3, 1.25), (14.5, 3.5, 3.5), liner, skip=("south", "down"), **glow(lit)))
    result.append(solid((11.75, 3.5, 1.5), (14.25, 4.75, 3.5), "black", skip=("south", "down")))
    result.append(solid((11.25, 5.5, 1.25), (14.5, 6, 3.5), liner, skip=("south", "up"), **glow(lit)))
    result.append(solid((11, 6, 1.25), (15, 7.5, 3.75), "steel", skip=("south",)))
    for x in (11, 14.5):
        result.append(solid((x, 3, 2), (x + 0.25, 6, 2.5), "brass", skip=("up", "down")))
    result.append(solid((12.25, 7.5, 1.75), (13.75, 9, 3.25), "iron", skip=("up", "down")))
    # Toit : trémie de résine noire sur la case de sortie.
    result.append(solid((8, 15, 3), (15, 15.5, 13), "iron", skip=()))
    result.append(solid((9, 15.5, 5), (14, 15.875, 11), "steel", skip=("down",)))
    result.append(solid((10, 15.875, 6), (13, 16, 10), "black", skip=("down",)))
    return result + pane(1, 15) + open_tunnel(2)


def discretes_line(lit, part):
    body = (diffusion, bonding, molding)[part](lit)
    return body + shell(part, "discrete_magenta", "white")


# ------------------------------------------------------------------- écriture

def main():
    line.line_blocks({"passives_line": passives_line, "discretes_line": discretes_line})


if __name__ == "__main__":
    main()
