"""Icônes 16×16 de la phase 7 : relais, transformateur, tubes à vide et leur
grille, zener, DEL, potentiomètre, condensateur haute tension et buzzer.

Usage : python3 art/make_item_textures_phase7.py
"""
from make_item_textures_phase5 import icon
from pixelart import BAKELITE, BRASS, COPPER, GLASS, GLOW, INK, IVORY, RED, STEEL

# Légende commune : une lettre = une couleur dans toutes les icônes de la phase.
LEGEND = {
    "k": INK, "a": STEEL[6], "s": STEEL[5], "t": STEEL[4], "u": STEEL[3], "v": STEEL[2], "x": STEEL[1],
    "0": COPPER[0], "1": COPPER[1], "2": COPPER[2], "3": COPPER[3], "4": COPPER[4], "5": COPPER[5],
    "g": BRASS[2], "G": BRASS[3], "Y": BRASS[5],
    "b": BAKELITE[1], "B": BAKELITE[3], "n": BAKELITE[4], "N": BAKELITE[5],
    "r": RED[1], "R": RED[2], "o": RED[3], "O": RED[4], "P": RED[5],
    "W": IVORY[4], "I": IVORY[3], "i": IVORY[2], "j": IVORY[1],
    "c": GLASS[0], "d": GLASS[1], "e": GLASS[2], "E": GLASS[3], "H": GLASS[4],
    "f": GLOW[2], "F": GLOW[4],
}


def relay():
    """Relais à nu : bobine debout, palette articulée, contact et cosses."""
    icon("relay", [
        "................",
        "..kkkkkkkkkkk...",
        "..kaaaaaaaaaGk..",
        "..kuuuuuuuuuYk..",
        "..kakkkkkk.kkk..",
        "..kak5432k..GG..",
        "..kak1010k..YY..",
        "..kak5432kkkkkk.",
        "..kak1010k.kGGk.",
        "..kak5432k.kgk..",
        "..kak1010k.kgk..",
        ".kkakkkkkkkkgkk.",
        ".kNNNNNNNNNNNNk.",
        ".kBBBBBBBBBBBBk.",
        ".kkkkkkkkkkkkkk.",
        "...as...as..as..",
    ], LEGEND)


def transformer():
    """Tôles empilées en E-I autour de deux enroulements, sur une équerre."""
    icon("transformer", [
        "................",
        "..kkkkkkkkkkkk..",
        "..kaaaaaaaaaak..",
        "..ktvtvtvtvtvk..",
        "..ktvkkkkkktvk..",
        ".kkkk455443kkkk.",
        ".k55k010101k33k.",
        ".k11k455443k00k.",
        ".k55k010101k33k.",
        ".k11k455443k00k.",
        ".kkkk010101kkkk.",
        "..ktvkkkkkktvk..",
        "..ktvtvtvtvtvk..",
        ".kkkkkkkkkkkkkk.",
        "kaaxaaaaaaaaxaak",
        "kkkkkkkkkkkkkkkk",
    ], LEGEND)


def vacuum_diode():
    """Ampoule étroite : une seule plaque, le filament, culot noir à deux broches."""
    icon("vacuum_diode", [
        ".......kk.......",
        "......kHEk......",
        ".....kHeeek.....",
        "....kHeeeeek....",
        "....kEkkkkdk....",
        "....kEkssuk.....",
        "....kEksuxk.....",
        "....kEksuxk.....",
        "....kEkkkkkk....",
        "....kEeefeek....",
        "....kEefefek....",
        "....kkkkkkkk....",
        "....kuuuuuxk....",
        "....kvvvvxxk....",
        ".....kkkkkk.....",
        "......a..a......",
    ], {**LEGEND})


def triode():
    """Ampoule ventrue à téton : grille dorée bien visible, culot brun, trois broches."""
    icon("triode", [
        "......kkkk......",
        "....kkHEEekk....",
        "...kHEeeeeeek...",
        "..kHeeeeeeeeek..",
        ".kHekkkkkkkkeek.",
        ".kEekssssssukdk.",
        ".kEeeeeeeeeeedk.",
        ".kEYgYgYgYgYgdk.",
        ".kEeeeeeeeeeedk.",
        "..kEekkffkkedk..",
        "...kEeeffeedk...",
        "..kkkkkkkkkkkk..",
        "..kNnnnnnnBBbk..",
        "..kBBBBBBBbbbk..",
        "...kkkkkkkkkk...",
        "....as.as.as....",
    ], LEGEND)


def zener():
    """Boîtier noir en biais de la diode orangée : symbole zener à barre coudée."""
    icon("zener", [
        "................",
        "................",
        "................",
        "..kkkkkkkkkkkk..",
        "..kuuuuuuuuuuk..",
        "..kvvvvvvWWWvk..",
        "..kvWvvvvWvvvk..",
        "aaaxWWvvvWvvxaaa",
        "uuuxWWWWWWvvxuuu",
        "..kxWWxxxWxxxk..",
        "..kxWxxxxWxxxk..",
        "..kxxxxWWWxxxk..",
        "..kxxxxxxxxxxk..",
        "..kkkkkkkkkkkk..",
        "................",
        "................",
    ], LEGEND)


def led():
    """DEL rouge 5 mm : dôme, collerette à méplat et pattes inégales."""
    icon("led", [
        "................",
        "......rrrr......",
        ".....rOOOor.....",
        "....rOPPOoRr....",
        "....rOPOOoRr....",
        "....rOPOooRr....",
        "....rOOoooRr....",
        "....rOoooRRr....",
        "....rooRRRRr....",
        "...rrrrrrrrr....",
        "...rOoooRRRr....",
        "...rrrrrrrrr....",
        ".....as..as.....",
        ".....as..as.....",
        ".....as.........",
        ".....as.........",
    ], LEGEND)


def potentiometer():
    """Potentiomètre : bouton moleté à repère, canon, boîtier rond et trois cosses."""
    icon("potentiometer", [
        ".....kkkkkk.....",
        "....kNnWWnBk....",
        "....knBWWBbk....",
        "....knBBBBbk....",
        "....kbbbbbbk....",
        "......kaak......",
        "....kkkaakkk....",
        "..kkaaaaaatukk..",
        ".kassssssstttuk.",
        ".kassssssstttuk.",
        ".kattttttttuuvk.",
        "..kkuuuuuuvvkk..",
        "....kkkkkkkk....",
        "...GY..GY..GY...",
        "...Gg..Gg..Gg...",
        "...gg..gg..gg...",
    ], LEGEND)


def capacitor_hv():
    """Condensateur à huile : gros bidon métallique, deux traversées en porcelaine
    et plaque jaune à éclair."""
    icon("capacitor_hv", [
        "...Gg......Gg...",
        "..kWik....kWik..",
        ".kWWiik..kWWiik.",
        "..kWik....kWik..",
        ".kWWiik..kWWiik.",
        "kkkkkkkkkkkkkkkk",
        "kaaaaaaaaaaaaatk",
        "kassssFFFFsssuvk",
        "kassssFFkFsssuvk",
        "kassFFFkFFFFsuvk",
        "kassFFkkkkFFsuvk",
        "kassFFFFkFFFsuvk",
        "kasssFFkFFsssuvk",
        "kassssFFFFsssuvk",
        "kuuuuuuuuuuuuvvk",
        "kkkkkkkkkkkkkkkk",
    ], {**LEGEND, "F": GLOW[3]})


def buzzer():
    """Pastille sonore noire vue de trois quarts, évent central et deux broches."""
    icon("buzzer", [
        "................",
        "............jj..",
        ".....kkkkk....j.",
        "...kkuuuuukk.j.j",
        "..kuuuvvvuuuk..j",
        ".kuuvvkkkvvuuk.j",
        ".kuuvkkkkkvuuk..",
        ".kuuvvkkkvvuuk..",
        ".kvuuuvvvuuuvk..",
        ".kxvvuuuuuvvxk..",
        ".kxxxvvvvvxxxk..",
        ".kxxxxxxxxxxxk..",
        "..kkxxxxxxxkk...",
        "....kkkkkkk.....",
        ".....as.as......",
        ".....as.as......",
    ], {**LEGEND, "j": IVORY[4]})


def tube_grid():
    """Grille nue : spirale de fil fin enroulée sur deux montants."""
    icon("tube_grid", [
        "....at....at....",
        "....at....at....",
        "...GYYYYYYYYg...",
        "..g.at....at.G..",
        "...gggggggggg...",
        "....at....at....",
        "...GYYYYYYYYg...",
        "..g.at....at.G..",
        "...gggggggggg...",
        "....at....at....",
        "...GYYYYYYYYg...",
        "..g.at....at.G..",
        "...gggggggggg...",
        "....at....at....",
        "....at....at....",
        "....kk....kk....",
    ], LEGEND)


def main():
    for draw in (relay, transformer, vacuum_diode, triode, zener, led, potentiometer, capacitor_hv, buzzer,
                 tube_grid):
        draw()


if __name__ == "__main__":
    main()
