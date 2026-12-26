"""Dessin des branchements : la façade du rack, ses modules et ses cordons, tirés de donnees/patchs.json."""
import html
import math

from schemas import lire, virgule

PATCHS = lire('patchs')
COURT = {'AUDIO': 'audio', 'PITCH': 'haut.', 'CONTROL': 'cde', 'GATE': 'porte'}
TITRES = {
    'relaxation': ('Oscillateur', 'oscillateur simple'), 'vco': ('VCO', '1 V/octave'), 'vcf': ('VCF', 'passe-bas'),
    'vcf_resonant': ('VCF', 'résonant'), 'vca': ('VCA', ''), 'adsr': ('ADSR', 'enveloppe ADSR'),
    'attack_release': ('AR', 'enveloppe AR'), 'ar-nappe': ('AR', 'R1 = 100 kΩ'),
    'ar-court': ('AR', '1 kΩ et 100 kΩ'), 'converter': ('CNA', 'convertisseur'),
    'lfo': ('LFO', '4,6 Hz'), 'lfo-doux': ('LFO', 'doux, 4,6 Hz'), 'vco-lent': ('VCO', 'lent, C1 = 1 µF'),
    'tambour': ('PERC', 'tambour'), 'grosse_caisse': ('PERC', 'grosse caisse'), 'lfo-rythme': ('LFO', '2,1 Hz'),
}
CORDONS = ['#d1495b', '#257de0', '#e0a100', '#1f8a5b', '#8e5bd0', '#e76f24', '#0097a7', '#666666']
SOURCES = {'KEYBOARD_PITCH': 0, 'KEYBOARD_GATE': 1, 'GATE_A': 2, 'GATE_B': 3}


def facade(ident, largeur_mm=178.0):
    """Le rack de 8 emplacements, vu de face, avec les cordons du branchement."""
    patch = PATCHS[ident]
    deux = any(int(s) > 4 for s in patch['modules'])
    pw, sw, gap, ch = 17.0, 15.0, 1.6, 35.0
    cw = (largeur_mm - pw - sw - 5 * gap - 2) / 4
    rangs = 2 if deux else 1
    w, h = largeur_mm, rangs * ch + (rangs - 1) * gap + 2
    bas = 5.0   # place des cordons qui pendent sous le rack
    etiquettes = []
    o = [f'<svg class="facade" width="{w}mm" height="{h + bas}mm" viewBox="0 0 {w} {h + bas}">',
         f'<rect x=".2" y=".2" width="{w - .4}" height="{h - .4}" rx="1.5" fill="#3a3f46"/>']
    prises = {}

    def T(x, y, s, f=2.3, c='#111', gras=False, ancre='middle'):
        o.append(f'<text x="{x:.2f}" y="{y:.2f}" font-size="{f}" text-anchor="{ancre}" fill="{c}"'
                 f'{" font-weight=\"bold\"" if gras else ""}>{html.escape(s)}</text>')

    def prise(x, y, sortie):
        o.append(f'<circle cx="{x:.2f}" cy="{y:.2f}" r="1.9" fill="{"#1c1f24" if sortie else "#fff"}" stroke="#111" stroke-width=".5"/>')
        o.append(f'<circle cx="{x:.2f}" cy="{y:.2f}" r=".8" fill="{"#fff" if sortie else "#1c1f24"}"/>')

    # panneau d'entrée
    o.append(f'<rect x="1" y="1" width="{pw}" height="{h - 2}" rx="1" fill="#cfd4da"/>')
    T(1 + pw / 2, 4, 'ENTR.', 2.3, gras=True)
    pas = min(8.4, (h - 9) / 4)
    for nom, i in SOURCES.items():
        y = 8.2 + i * pas
        prise(1 + pw - 3.6, y, True)
        prises[('sortie', nom)] = (1 + pw - 3.6, y)
        T(1 + pw - 6.6, y + .8, ['CLAV. haut.', 'CLAV. porte', 'BUS A', 'BUS B'][i], 1.75, ancre='end')
    # modules
    for s in range(4 * rangs):
        x = 1 + pw + gap + (s % 4) * (cw + gap)
        y = 1 + (s // 4) * (ch + gap)
        m = patch['modules'].get(str(s + 1))
        o.append(f'<rect x="{x:.2f}" y="{y}" width="{cw:.2f}" height="{ch}" rx="1" fill="{"#e9ecef" if m else "#555b63"}"/>')
        if not m:
            T(x + cw / 2, y + ch / 2, f'{s + 1} · libre', 2.3, '#aab')
            continue
        titre, sous = TITRES[m['nom']]
        T(x + cw / 2, y + 4, f'{s + 1} · {titre}', 2.9, gras=True)
        T(x + cw / 2, y + 7.2, sous, 2.2, '#444')
        entrees = m['entrees']
        for i, e in enumerate(entrees):
            jx = x + cw * (i + 1) / (len(entrees) + 1)
            jy = y + 20.5
            prises[('entree', str(s + 1), e)] = (jx, jy)
            prise(jx, jy, False)
            etiquettes.append((jx, jy + 4.2, COURT[e]))
            reglage = next((v for slot, sig, v in patch['boutons'] if slot == str(s + 1) and sig == e), None)
            branchee = any(c[1] == str(s + 1) and c[2] == e for c in patch['cordons'])
            if reglage is not None and not branchee:
                o.append(f'<circle cx="{jx:.2f}" cy="{jy - 6.6:.2f}" r="2.5" fill="#2e3238" stroke="#111" stroke-width=".3"/>')
                a = math.radians(-135 + 270 * ((reglage + 5) / 10 if e == 'PITCH' else reglage / 5))
                o.append(f'<line x1="{jx:.2f}" y1="{jy - 6.6:.2f}" x2="{jx + 2.2 * math.sin(a):.2f}" y2="{jy - 6.6 - 2.2 * math.cos(a):.2f}" stroke="#fff" stroke-width=".6"/>')
                signe = '+' if reglage > 0 and e == 'PITCH' else ''
                T(jx + 3.4, jy - 5.8, f'{signe}{virgule(reglage, 1)} V', 2.3, '#7d1812', True, 'start')
        jx, jy = x + cw / 2, y + 29
        prise(jx, jy, True)
        etiquettes.append((jx, jy + 4.1, COURT[m['sortie']]))
        prises[('sortie', str(s + 1))] = (jx, jy)
    # panneau de sortie
    sx = w - sw - 1
    o.append(f'<rect x="{sx}" y="1" width="{sw}" height="{h - 2}" rx="1" fill="#cfd4da"/>')
    T(sx + sw / 2, 4, 'SORTIE', 2.3, gras=True)
    so = (sx + sw / 2, h / 2)
    prise(*so, False)
    etiquettes.append((sx + sw / 2, h / 2 + 4.3, 'audio'))
    # cordons
    trajets = [(prises[('sortie', a)], prises[('entree', b, sig)]) for a, b, sig in patch['cordons']]
    if patch['sortie'] > 0:
        trajets.append((prises[('sortie', str(patch['sortie']))], so))
    for i, ((x1, y1), (x2, y2)) in enumerate(trajets):
        creux = 4 + .07 * abs(x2 - x1)
        a, b = x1 + (x2 - x1) * .25, x1 + (x2 - x1) * .75
        c = d = max(y1, y2) + creux
        if abs(x2 - x1) < 2:   # deux prises l'une sous l'autre : le cordon passe à côté
            a, b, c, d = x1 + 13, x2 + 13, y1 + (y2 - y1) * .2, y1 + (y2 - y1) * .8
        d = f'M{x1:.2f},{y1:.2f} C{a:.2f},{c:.2f} {b:.2f},{d:.2f} {x2:.2f},{y2:.2f}'
        o.append(f'<path d="{d}" fill="none" stroke="#fff" stroke-width="1.7" stroke-opacity=".7"/>')
        o.append(f'<path d="{d}" fill="none" stroke="{CORDONS[i % len(CORDONS)]}" stroke-width="1" stroke-linecap="round"/>')
        for (x, y) in ((x1, y1), (x2, y2)):
            o.append(f'<circle cx="{x:.2f}" cy="{y:.2f}" r="1.05" fill="{CORDONS[i % len(CORDONS)]}" stroke="#111" stroke-width=".2"/>')
    for x, y, t in etiquettes:   # par-dessus les cordons, avec un halo
        o.append(f'<text x="{x:.2f}" y="{y:.2f}" font-size="2.1" text-anchor="middle" fill="#111" stroke="#e9ecef" '
                 f'stroke-width="1" stroke-linejoin="round" paint-order="stroke">{t}</text>')
    o.append('</svg>')
    return ''.join(o)


def cordons(ident):
    """Les mêmes branchements en liste de textes : « VCO (1) audio → VCF (2) audio »."""
    patch = PATCHS[ident]
    nom = lambda s: {'KEYBOARD_PITCH': 'ENTR. clavier, hauteur', 'KEYBOARD_GATE': 'ENTR. clavier, porte',
                     'GATE_A': 'ENTR. porte A', 'GATE_B': 'ENTR. porte B'}.get(s) or f'{TITRES[patch["modules"][s]["nom"]][0]} ({s})'
    longs = {'AUDIO': 'audio', 'PITCH': 'hauteur', 'CONTROL': 'commande', 'GATE': 'porte'}
    lignes = [f'{nom(a)} → {nom(b)}, entrée <b>{longs[sig]}</b>' for a, b, sig in patch['cordons']]
    if patch['sortie'] > 0:
        lignes.append(f'{nom(str(patch["sortie"]))} → prise <b>SORTIE</b>')
    return lignes
