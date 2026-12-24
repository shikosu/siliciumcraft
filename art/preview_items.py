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
    "items_phase5": ["raw_silicon", "silicon_ingot", "refined_silicon_ingot", "wafer", "silicon_scrap",
                     "photoresist", "process_gas", "mask_blank", "mask_set", "quartz_crystal",
                     "dip_package", "qfp_package", "chip"],
    "items_clean_suit": ["clean_suit_helmet", "clean_suit_chestplate", "clean_suit_leggings", "clean_suit_boots"],
    "items_phase6": ["cpu_card", "ram_card", "rom_card", "io_card", "power_card", "program_tape", "macro_plan",
                     "logic_plan"],
    "items_phase7": ["relay", "transformer", "vacuum_diode", "triode", "tube_grid",
                     "zener", "led", "potentiometer", "capacitor_hv", "buzzer",
                     "diode", "capacitor", "regulator", "op_amp"],
    "items_phase9": ["teach_pendant"],
    "items_phase10": ["laminate_panel", "copper_clad_panel", "etched_panel", "drilled_panel", "pasted_panel",
                      "populated_panel", "assembled_panel", "stencil", "solder_paste", "empty_reel",
                      "component_reel", "chip_qfp", "chip", "dip_package", "qfp_package"],
    "items_phase11": ["assembled_panel", "inserted_panel", "wave_soldered_panel", "solder_bar", "populated_panel"],
    "items_phase15": ["capacitor_polarized", "op_amp_audio", "speaker", "jack", "ota", "jfet_n", "jfet_p",
                      "capacitor", "capacitor_hv", "op_amp", "buzzer", "nmos", "pmos", "npn"],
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


def armor_sheet():
    """Les deux calques d'armure agrandis, pour vérifier le dépliage."""
    zoom = 10
    sheet = Image.new("RGBA", (64 * zoom + 2 * MARGIN, 2 * 32 * zoom + 3 * MARGIN), SLOT_COLOR)
    for i in (1, 2):
        layer = Image.open(TEXTURES_DIR / "models/armor" / f"clean_suit_layer_{i}.png").convert("RGBA")
        sheet.alpha_composite(layer.resize((64 * zoom, 32 * zoom), Image.NEAREST),
                              (MARGIN, MARGIN + (i - 1) * (32 * zoom + MARGIN)))
    sheet.convert("RGB").save(PREVIEWS_DIR / "clean_suit_layers.png", optimize=True)


def main():
    for filename, items in SHEETS.items():
        sheet_of(filename, items)
    armor_sheet()


if __name__ == "__main__":
    main()
