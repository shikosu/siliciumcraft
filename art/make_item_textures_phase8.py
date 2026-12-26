"""Icônes 16×16 des circuits intégrés analogiques : régulateur 7805 et AOP.

Usage : python3 art/make_item_textures_phase8.py
"""
from make_item_textures_phase5 import icon
from make_item_textures_phase7 import LEGEND


def regulator():
    """Boîtier TO-220 : semelle métallique percée, corps noir marqué et trois pattes."""
    icon("regulator", [
        "................",
        "...kkkkkkkkkk...",
        "...kaaaaaaask...",
        "...kaaakkaask...",
        "...kaaakkassk...",
        "...ksssssssuk...",
        "..kkkkkkkkkkkk..",
        "..kuuuuuuuuuvk..",
        "..kuvvvvvvvvxk..",
        "..kuvWWvvWWvxk..",
        "..kuvvvvvvvvxk..",
        "..kxxxxxxxxxxk..",
        "..kkkkkkkkkkkk..",
        "....as.as.as....",
        "....as.as.as....",
        "....as.as.as....",
    ], LEGEND)


def op_amp():
    """Petit boîtier à cinq pattes, marqué du triangle de l'amplificateur."""
    icon("op_amp", [
        "................",
        "....as....as....",
        "....as....as....",
        "....at....at....",
        "..kkkkkkkkkkkk..",
        "..kuuuuuuuuuvk..",
        "..kuvWvvvvvvxk..",
        "..kuvWWWvvvvxk..",
        "..kuvWWWWWvvxk..",
        "..kuvWWWvvvvxk..",
        "..kuvWvvvvvvxk..",
        "..kxxxxxxxxxxk..",
        "..kkkkkkkkkkkk..",
        "...as..as..as...",
        "...as..as..as...",
        "...at..at..at...",
    ], LEGEND)


def main():
    for draw in (regulator, op_amp):
        draw()


if __name__ == "__main__":
    main()
