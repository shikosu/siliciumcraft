"""Constantes partagées, sans dépendance à Pillow.

Le Python embarqué dans Blender n'a pas Pillow : tout ce dont les scripts
Blender ont besoin (chemins, découpage de la texture de la dynamo) est donc ici.
"""
from pathlib import Path

ART_DIR = Path(__file__).resolve().parent
ASSETS_DIR = ART_DIR.parent / "src/main/resources/assets/siliciumcraft"
TEXTURES_DIR = ASSETS_DIR / "textures"
PREVIEWS_DIR = ART_DIR / "previews"

# Zones (x, y, largeur, hauteur) de la texture 32×32 : dessinées par
# make_block_textures.py, plaquées par make_obj.py.
DYNAMO_REGIONS = {
    "base_top": (0, 0, 14, 13),
    "base_side": (0, 13, 14, 2),
    "box_back": (14, 0, 8, 10),
    "box_plain": (22, 0, 8, 10),
    "box_side": (30, 0, 2, 10),
    "box_top": (14, 10, 8, 2),
    "coil_outer": (0, 16, 4, 7),
    "coil_face": (4, 16, 4, 4),
    "stator_outer": (8, 16, 3, 6),
    "stator_face": (11, 16, 3, 2),
    "stator_inner": (11, 18, 3, 6),
    "rotor_side": (14, 16, 2, 7),
    "rotor_face": (16, 12, 6, 6),
    "pillar_face": (22, 10, 8, 8),
    "pillar_side": (30, 10, 2, 8),
    "bearing_face": (16, 18, 4, 4),
    "bearing_side": (20, 18, 2, 2),
    "hub_face": (22, 18, 4, 4),
    "hub_side": (20, 20, 2, 2),
    "arm_face": (0, 24, 8, 2),
    "arm_edge": (0, 26, 8, 1),
    "handle_side": (8, 24, 1, 3),
    "handle_face": (10, 24, 2, 2),
    "cradle_face": (12, 24, 10, 2),
    "cradle_side": (22, 24, 6, 2),
}
