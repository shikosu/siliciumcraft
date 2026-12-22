"""Planche de contrôle des items : chaque texture ×16, puis à la taille réelle.

Usage : python3 art/preview_items.py  →  art/previews/items.png
"""
from PIL import Image

from common import PREVIEWS_DIR, TEXTURES_DIR

ITEMS = ["copper_wire", "resistor", "battery", "multimeter"]
ZOOM = 16
MARGIN = 16
SLOT_COLOR = (139, 139, 139, 255)  # gris d'une case d'inventaire


def main():
    cell = 16 * ZOOM + MARGIN
    sheet = Image.new("RGBA", (cell * len(ITEMS) + MARGIN, cell + 16 * 3 + 2 * MARGIN), SLOT_COLOR)
    for index, name in enumerate(ITEMS):
        texture = Image.open(TEXTURES_DIR / "item" / f"{name}.png").convert("RGBA")
        assert texture.size == (16, 16), name
        x = MARGIN + index * cell
        for zoom, dx, y in ((ZOOM, 0, MARGIN), (3, 0, cell + MARGIN), (2, 60, cell + MARGIN), (1, 104, cell + MARGIN)):
            big = texture.resize((16 * zoom, 16 * zoom), Image.NEAREST)
            sheet.alpha_composite(big, (x + dx, y))
    sheet.convert("RGB").save(PREVIEWS_DIR / "items.png", optimize=True)


if __name__ == "__main__":
    main()
