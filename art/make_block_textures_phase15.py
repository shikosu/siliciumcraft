"""Textures du rack de synthé et du haut-parleur (16×16).

Usage : python3 art/make_block_textures_phase15.py
Les zones dessinées ici sont reprises par make_models_phase15.py.
"""
from pixelart import BAKELITE, BRASS, INK, STEEL, Canvas


def rack_frame():
    """Tôle du cadre et fond du rack, visible dans les joints entre les emplacements."""
    canvas = Canvas(fill=STEEL[1])
    canvas.bevel(0, 0, 16, 16, STEEL, base=2)
    # Le fond, derrière les emplacements : presque noir.
    canvas.rect(1, 2, 14, 12, STEEL[0])
    for x in (0, 15):
        for y in (3, 8, 12):
            canvas.px(x, y, STEEL[5])          # trous de vis des montants
    return canvas


def rack_slot():
    """Emplacement vide, dans le coin haut gauche : 4×6 px, deux vis et un rail."""
    canvas = Canvas(fill=STEEL[1])
    canvas.rect(0, 0, 4, 6, STEEL[1])
    canvas.hline(0, 0, 4, STEEL[3])
    canvas.hline(0, 5, 4, STEEL[0])
    for y in (1, 4):
        canvas.px(1, y, STEEL[5])
        canvas.px(2, y, STEEL[3])
    canvas.hline(1, 2, 2, INK)
    canvas.hline(1, 3, 2, INK)
    return canvas


def speaker_side():
    """Ébénisterie : lames de bois sombre."""
    canvas = Canvas(fill=BAKELITE[3])
    for y in range(0, 16, 4):
        canvas.hline(0, y, 16, BAKELITE[4])
        canvas.hline(0, y + 3, 16, BAKELITE[1])
    canvas.vline(0, 0, 16, BAKELITE[4])
    canvas.vline(15, 0, 16, BAKELITE[1])
    return canvas


def speaker_front():
    """Façade : saladier en acier, suspension noire, membrane et cache-noyau, quatre vis."""
    canvas = speaker_side()
    centre = 7.5
    for y in range(16):
        for x in range(16):
            radius = ((x - centre) ** 2 + (y - centre) ** 2) ** 0.5
            lit = (x - centre) + (y - centre) < 0
            if radius <= 2.0:
                canvas.px(x, y, STEEL[5] if lit else STEEL[3])
            elif radius <= 4.6:
                canvas.px(x, y, STEEL[1] if lit else STEEL[2])
            elif radius <= 5.6:
                canvas.px(x, y, INK)
            elif radius <= 6.8:
                canvas.px(x, y, STEEL[4] if lit else STEEL[2])
    for x in (1, 14):
        for y in (1, 14):
            canvas.px(x, y, BRASS[4])
    return canvas


def main():
    for name, draw in (("audio_rack_frame", rack_frame), ("audio_rack_slot", rack_slot),
                       ("audio_speaker_side", speaker_side), ("audio_speaker_front", speaker_front)):
        draw().save(f"block/{name}")


if __name__ == "__main__":
    main()
