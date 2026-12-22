"""Planche de contrôle des items : chaque texture ×16, puis à la taille réelle.

Une planche par phase : art/previews/items.png et items_phase2.png.
Usage : python3 art/preview_items.py
"""
from PIL import Image

from common import PREVIEWS_DIR, TEXTURES_DIR

SHEETS = {
    "items": ["copper_wire", "resistor", "battery", "multimeter"],
    "items_phase2": ["schematic_plan", "invention_sheet"],
    "items_phase3": ["schematic_plan", "logic_plan", "invention_sheet"],
    "items_phase4": ["laminate", "copper_clad", "etched_board", "drilled_board"],
    "items_components": ["resistor", "battery", "capacitor", "inductor", "switch", "diode", "npn", "pnp", "nmos", "pmos"],
}
COLUMNS = 5
ZOOM = 16
MARGIN = 16
SLOT_COLOR = (139, 139, 139, 255)  # gris d'une case d'inventaire


def sheet_of(filename, items):
    cell = 16 * ZOOM + MARGIN
    columns, line = min(COLUMNS, len(items)), cell + 16 * 3 + MARGIN
    lines = -(-len(items) // columns)
    sheet = Image.new("RGBA", (cell * columns + MARGIN, line * lines + MARGIN), SLOT_COLOR)
    for index, name in enumerate(items):
        texture = Image.open(TEXTURES_DIR / "item" / f"{name}.png").convert("RGBA")
        assert texture.size == (16, 16), name
        x, top = MARGIN + index % columns * cell, index // columns * line
        for zoom, dx, y in ((ZOOM, 0, MARGIN), (3, 0, cell + MARGIN), (2, 60, cell + MARGIN), (1, 104, cell + MARGIN)):
            big = texture.resize((16 * zoom, 16 * zoom), Image.NEAREST)
            sheet.alpha_composite(big, (x + dx, top + y))
    sheet.convert("RGB").save(PREVIEWS_DIR / f"{filename}.png", optimize=True)


def main():
    for filename, items in SHEETS.items():
        sheet_of(filename, items)


if __name__ == "__main__":
    main()
