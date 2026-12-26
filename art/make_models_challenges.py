"""Modèle du banc de défis : un pupitre, un tableau d'affichage et une coupe.

Usage : python3 art/make_models_challenges.py
Mêmes conventions que make_models.py : façade au nord ; vu de face, les x élevés sont à gauche.
Le socle, le pupitre et le tableau suivent la forme de block/ChallengeBenchBlock.
"""
from make_models import FACING_ROTATION, MOD, block_model, patch, solid, tex, write

NAME = "challenge_bench"
SIDES = ("north", "south", "east", "west")


def elements():
    result = [
        # Socle et pupitre en bois d'établi.
        patch((0, 0, 0), (16, 2, 16), "#side", (0, 0), cull=(*SIDES, "down"),
              per={"up": (0, 0, "#top"), "down": (0, 0, "#top")}),
        patch((1, 2, 5), (15, 8, 15), "#top", (1, 5), skip=("down",)),
        # Tiroir en saillie ; sa poignée est peinte.
        patch((3, 3, 4.5), (13, 7, 5), "#side", (0, 2), skip=("south",)),
        # Tableau d'affichage, sa face avant dessinée.
        patch((1, 8, 11), (15, 16, 14), "#steel", skip=("down",), cull=("up",), per={"north": (0, 0, "#board")}),
        # Le plan présenté, sous une règle en laiton.
        patch((6, 8, 5.5), (14, 8.25, 10.5), "#plan", skip=("down",)),
        solid((5.5, 8, 10.5), (14.5, 8.5, 11), "brass", skip=("down", "south")),
    ]
    # Coupe, à droite vu de face : socle noir, pied, bol et deux anses.
    result += [
        solid((2, 8, 6.5), (5, 9, 9.5), "black"),
        solid((3, 9, 7.5), (4, 10, 8.5), "brass", skip=("down", "up")),
        solid((2.25, 10, 6.75), (4.75, 12.5, 9.25), "brass", skip=()),
        solid((1.75, 10.75, 7.75), (2.25, 12, 8.25), "brass", skip=("east",)),
        solid((4.75, 10.75, 7.75), (5.25, 12, 8.25), "brass", skip=("west",)),
        # Creux du bol.
        solid((2.75, 12.5, 7.25), (4.25, 12.55, 8.75), "black"),
    ]
    return result


def main():
    block_model(NAME, textures={
        "particle": tex("electronic_workbench_top"), "top": tex("electronic_workbench_top"),
        "side": tex("electronic_workbench_side"), "board": tex(f"{NAME}_board"), "plan": tex(f"{NAME}_plan"),
        **{material: tex(f"machine_{material}") for material in ("steel", "black", "brass")}},
        elements=elements())
    write(f"blockstates/{NAME}", {"variants": {
        f"facing={facing}": {"model": tex(NAME), **({"y": turn} if turn else {})}
        for facing, turn in FACING_ROTATION.items()}})
    write(f"models/item/{NAME}", {"parent": f"{MOD}:block/{NAME}"})


if __name__ == "__main__":
    main()
