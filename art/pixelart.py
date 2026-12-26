"""Palette commune et petits outils de dessin en pixel art (Pillow).

Toutes les textures du mod passent par ce module : une couleur utilisée deux
fois porte le même nom, donc retoucher la palette retouche tout le mod.
Convention d'éclairage : la lumière vient d'en haut à gauche, donc les arêtes
haute et gauche prennent un ton clair, les arêtes basse et droite un ton sombre.
"""
from PIL import Image

from common import TEXTURES_DIR

# Une rampe par matière, du ton le plus sombre (0) au plus clair.
COPPER = ["#40190f", "#6e2f1a", "#9c4a28", "#c8693a", "#e58f58", "#f9bd8a"]
STEEL = ["#14161b", "#22262d", "#323841", "#454d58", "#5e6875", "#838e9b", "#b3bcc6"]
BRASS = ["#402a0c", "#6d4a14", "#9a6e1f", "#c6962f", "#e5bd52", "#fbe394"]
BAKELITE = ["#180b08", "#2b140e", "#422016", "#5b2f20", "#78432e", "#9b6146"]
IVORY = ["#6f6248", "#a3946f", "#d2c59c", "#efe6c4", "#fffbe6"]
RED = ["#3b0709", "#701014", "#a81d1f", "#dd3a31", "#ff7a5c", "#ffc2a0"]
GLOW = ["#8a3a08", "#d3700f", "#ffa928", "#ffd75e", "#fff2ae", "#fffdf0"]
GLASS = ["#54707e", "#7f9fae", "#a9c6d2", "#d3e8ef", "#ffffff"]
INK = "#0e0d10"
# Phase 2 : vert des écrans cathodiques et bleu des plans d'architecte.
PHOSPHOR = ["#06170f", "#0c3121", "#17603a", "#35c46a", "#b4ffc4"]
BLUEPRINT = ["#0e1f4a", "#183878", "#2450a0", "#3568bc", "#6f9ada"]
# Phase 4 : violet des tubes UV (insolation et bac de gravure).
UV = ["#241046", "#46208a", "#7138cf", "#a46bff", "#d6bcff", "#f6efff"]


def rgba(color, alpha=255):
    """Convertit '#rrggbb' en quadruplet RGBA."""
    return tuple(int(color[i:i + 2], 16) for i in (1, 3, 5)) + (alpha,)


class Canvas:
    """Image RGBA avec des primitives alignées sur la grille de pixels."""

    def __init__(self, width=16, height=16, fill=None):
        self.w, self.h = width, height
        self.img = Image.new("RGBA", (width, height), rgba(fill) if fill else (0, 0, 0, 0))

    def px(self, x, y, color, alpha=255):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.img.putpixel((x, y), rgba(color, alpha))

    def rect(self, x, y, w, h, color, alpha=255):
        for j in range(y, y + h):
            for i in range(x, x + w):
                self.px(i, j, color, alpha)

    def hline(self, x, y, w, color, alpha=255):
        self.rect(x, y, w, 1, color, alpha)

    def vline(self, x, y, h, color, alpha=255):
        self.rect(x, y, 1, h, color, alpha)

    def bevel(self, x, y, w, h, ramp, base=3, up=1, down=1):
        """Plaque biseautée : arêtes haut/gauche claires, bas/droite sombres."""
        self.rect(x, y, w, h, ramp[base])
        self.hline(x, y + h - 1, w, ramp[base - down])
        self.vline(x + w - 1, y, h, ramp[base - down])
        self.hline(x, y, w - 1, ramp[base + up])
        self.vline(x, y, h - 1, ramp[base + up])

    def rivet(self, x, y, ramp, base=3):
        """Tête de rivet 2×2 : reflet en haut à gauche, ombre en bas à droite."""
        self.px(x, y, ramp[base + 2])
        self.px(x + 1, y, ramp[base])
        self.px(x, y + 1, ramp[base])
        self.px(x + 1, y + 1, ramp[base - 2])

    def ascii(self, rows, legend, x0=0, y0=0):
        """Dessine une grille de caractères ; '.' et ' ' laissent transparent."""
        for j, row in enumerate(rows):
            for i, char in enumerate(row):
                if char not in ". ":
                    color = legend[char]
                    if isinstance(color, tuple):
                        self.px(x0 + i, y0 + j, *color)
                    else:
                        self.px(x0 + i, y0 + j, color)

    def save(self, name):
        path = TEXTURES_DIR / f"{name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        self.img.save(path, optimize=True)
