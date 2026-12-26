"""Composants de l'audio : condensateur polarisé, AOP audio, haut-parleur, jack, OTA et JFET (icônes 16×16 et modèles).

Usage : python3 art/make_item_textures_phase15.py
"""
from make_item_textures import to92
from make_item_textures_phase5 import icon
from make_item_textures_phase7 import LEGEND
from make_models import MOD, write
from pixelart import BLUEPRINT, IVORY, RED

# Gaine bleu nuit du condensateur : de l'ombre (5) au reflet (9).
AUDIO_LEGEND = {**LEGEND, **{str(5 + i): color for i, color in enumerate(BLUEPRINT)}}


def capacitor_polarized():
    """Électrolytique radial : dessus en aluminium, gaine bleu nuit, bande claire du côté −, deux pattes."""
    icon("capacitor_polarized", [
        "....kkkkkkk.....",
        "..kkaaaaaaakk...",
        "..ksstsssstsk...",
        "..k9887766iik...",
        "..k9877665iik...",
        "..k9877665kkk...",
        "..k9877665iik...",
        "..k9877665iik...",
        "..k9877665kkk...",
        "..k9877665iik...",
        "..k8766555jjk...",
        "...kkkkkkkkk....",
        "....as...as.....",
        "....as...as.....",
        "....as...at.....",
        "....at..........",
    ], AUDIO_LEGEND)


def op_amp_audio():
    """DIP8 vu de dessus, couché : encoche, repère de la broche 1 et liseré bleu à onde sonore."""
    icon("op_amp_audio", [
        "................",
        "................",
        "..as.as.as.as...",
        "..at.at.at.at...",
        ".kkkkkkkkkkkkkk.",
        ".kuuuuuuuuuuuvk.",
        ".kuvv99vvvvvvxk.",
        ".kkv9vv9vvvvvxk.",
        ".kkvvvvv9vv9vxk.",
        ".kuvvvvvv99vvxk.",
        ".kuvWvvvvvvvvxk.",
        ".kxxxxxxxxxxxxk.",
        ".kkkkkkkkkkkkkk.",
        "..as.as.as.as...",
        "..at.at.at.at...",
        "................",
    ], AUDIO_LEGEND)


def speaker():
    """Haut-parleur vu de face : saladier en acier vissé, suspension noire, membrane et cache-noyau."""
    icon("speaker", [
        "................",
        ".....kkkkkk.....",
        "...kkaaaaaakk...",
        "..kaakkkkkksak..",
        "..kakxxxxxxksk..",
        ".kakxvvvvvvxksk.",
        ".kakxvuttuvxksk.",
        ".kakxvtassvxktk.",
        ".kakxvtssuvxktk.",
        ".kakxvuuuuvxktk.",
        ".ksakxvvvvxktuk.",
        "..ksakxxxxktuk..",
        "..ksskkkkkktuk..",
        "...kkttttuukk...",
        ".....kkkkkk.....",
        "................",
    ], LEGEND)


def jack():
    """Embase 3,5 mm : canon fileté en laiton, écrou, corps noir et trois cosses."""
    icon("jack", [
        "................",
        ".....kkkkkk.....",
        ".....kYGGgk.....",
        ".....kGkkgk.....",
        ".....kYGGgk.....",
        "...kkkkkkkkkk...",
        "...kYYGGGGggk...",
        "...kkkkkkkkkk...",
        "..kuuuuuuuuuvk..",
        "..kuvvvvvvvvxk..",
        "..kuvvvvvvvvxk..",
        "..kxxxxxxxxxxk..",
        "..kkkkkkkkkkkk..",
        "...as..as..as...",
        "...as..as..as...",
        "...at......at...",
    ], LEGEND)


def ota():
    """Puce de l'OTA : triangle tronqué ivoire et deux cercles liés bleus, le symbole d'une source de courant."""
    icon("ota", [
        "................",
        "................",
        "..as.as.as.as...",
        "..at.at.at.at...",
        ".kkkkkkkkkkkkkk.",
        ".kuuuuuuuuuuuvk.",
        ".kuWvvvvvvvvvxk.",
        ".kkWWv99v99vvxk.",
        ".kkWW9vv9vv9vxk.",
        ".kuWWv99v99vvxk.",
        ".kuWvvvvvvvvvxk.",
        ".kxxxxxxxxxxxxk.",
        ".kkkkkkkkkkkkkk.",
        "..as.as.as.as...",
        "..at.at.at.at...",
        "................",
    ], AUDIO_LEGEND)


def jfet_n():
    """TO-92 : la flèche de grille entre dans le canal, bleu comme celui du MOSFET N."""
    to92("jfet_n", (["......bb..",
                     "..W...bbbb",
                     "..WWW.bb..",
                     "WWWWWWbb..",
                     "..WWW.bb..",
                     "..W...bbbb",
                     "......bb.."], {"W": IVORY[4], "b": BLUEPRINT[4]}))


def jfet_p():
    """TO-92 : la flèche de grille sort du canal, rouge comme celui du MOSFET P."""
    to92("jfet_p", (["......bb..",
                     "...W..bbbb",
                     ".WWW..bb..",
                     "WWWWWWbb..",
                     ".WWW..bb..",
                     "...W..bbbb",
                     "......bb.."], {"W": IVORY[4], "b": RED[4]}))


def main():
    for draw in (capacitor_polarized, op_amp_audio, speaker, jack, ota, jfet_n, jfet_p):
        draw()
        write(f"models/item/{draw.__name__}", {"parent": "minecraft:item/generated",
                                              "textures": {"layer0": f"{MOD}:item/{draw.__name__}"}})


if __name__ == "__main__":
    main()
