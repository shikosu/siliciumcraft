"""Dessins SVG du guide (plans vus de dessus, listes de blocs, flux), calculés à partir des fichiers plans/*.json."""
import html
import json
from pathlib import Path

ICI = Path(__file__).resolve().parent
SC = 'siliciumcraft:'
VECTEURS = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}
OPPOSE = {'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}
# sens d'écoulement d'une machine de ligne : facing.getCounterClockWise()
FLUX = {'south': 'east', 'north': 'west', 'east': 'north', 'west': 'south'}

# id -> (code sur le plan, couleur, nom affiché en jeu)
BLOCS = {
    'combustion_generator': ('G', '#f4a259', 'Générateur à combustion'),
    'circuit_breaker': ('D', '#f7d86a', 'Disjoncteur'),
    'lead_battery': ('ACC', '#c7b8ea', 'Accumulateur au plomb'),
    'conveyor': ('', '#d5d9de', 'Convoyeur'),
    'conveyor_sorter': ('AIG', '#b9c4d0', 'Aiguillage'),
    'conveyor_motor': ('M', '#9fd0c7', 'Moteur de convoyeur'),
    'optical_sensor': ('CO', '#e7c6e0', 'Capteur optique'),
    'robotic_arm': ('BR', '#ffb44d', 'Bras robotisé'),
    'pcb': ('CI', '#8fd694', 'Carte électronique'),
    'supervision_station': ('SUP', '#9ec5fe', 'Poste de supervision'),
    'hoist_dock': ('ST', '#ffb3b3', 'Station du chariot'),
    'clean_room_filter': ('F', '#dbeafe', 'Unité de filtration'),
    'screen_printer': ('SER', '#bfe3ff', 'Sérigraphe'),
    'pick_and_place': ('PLA', '#c8f0c0', 'Placeuse'),
    'reflow_oven': ('FOUR', '#ffc9a8', 'Four à refusion'),
    'depaneler': ('DEP', '#ead9b5', 'Dépaneleuse'),
    'inserter': ('INS', '#d9ccff', 'Inséreuse'),
    'wave_solderer': ('VAGUE', '#ffd1dc', 'Machine à vague'),
    'etching_line': ('GRAV', '#c2eac9', 'Ligne de gravure'),
    'spindle_drill': ('PERC', '#e0d0c0', 'Perceuse multibroche'),
    'passives_line': ('PASSIFS', '#fde2a7', 'Ligne de composants passifs'),
    'discretes_line': ('TRANSISTORS', '#c9d8f5', 'Ligne de transistors'),
    'pod_loader': ('CHARG', '#cdeac0', 'Chargeur de lots'),
    'photo_cell': ('LITHO', '#ffe08a', 'Cellule de lithographie'),
    'process_cell': ('PROCÉDÉS', '#f5b7b1', 'Îlot de procédés'),
    'wafer_prober': ('TEST', '#d2b4de', 'Testeur de lots'),
    'laminating_press': ('PRE', '#e0d0c0', 'Presse à stratifier'),
    'etching_station': ('GR', '#c2eac9', 'Station de gravure'),
    'cnc_drill': ('PER', '#d9d0c3', 'Perceuse CNC'),
    'soldering_station': ('SOU', '#ffc9a8', 'Station de soudure'),
    'arc_furnace': ('ARC', '#ffc9a8', 'Four à arc'),
    'crystal_puller': ('CRI', '#bfe3ff', 'Tireuse Czochralski'),
    'wafer_saw': ('SCIE', '#ead9b5', 'Scie et polisseuse'),
    'contact_aligner': ('ALI', '#ffe08a', 'Aligneur par contact'),
    'process_station': ('PROC', '#f5b7b1', 'Station de procédé'),
    'chip_tester': ('TEST', '#d2b4de', 'Testeur de puces'),
    'audio_rack': ('RACK', '#b9c4d0', 'Rack de synthé'),
    'audio_speaker': ('HP', '#d8b07a', 'Haut-parleur'),
    'audio_keyboard': ('CLAV', '#ead9b5', 'Clavier'),
    'minecraft:lever': ('LEV', '#ffb3b3', 'Levier'),
    'minecraft:redstone_block': ('RS', '#e57373', 'Bloc de redstone'),
    'minecraft:stone': ('', '#cfcfcf', 'Pierre'),
    'minecraft:chest': ('C', '#d8b07a', 'Coffre'),
    'minecraft:hopper': ('E', '#a7acb3', 'Entonnoir'),
    'minecraft:glass': ('', '#e8f7fb', 'Verre'),
    'minecraft:smooth_stone': ('', '#cfcfcf', 'Pierre lisse'),
    'minecraft:iron_door': ('PORTE', '#bbbbbb', 'Porte en fer'),
}
CABLES = {
    'power_cable': ('#a8201a', 'Câble de puissance (6 mm²)', 'puissance'),
    'copper_cable': ('#e07a1f', 'Câble de cuivre (1,5 mm²)', 'puissance'),
    'network_cable': ('#1d5fbf', 'Câble réseau', 'reseau'),
    'signal_cable': ('#1e8c45', 'Câble de signal', 'signal'),
    'bus_cable_16': ('#1d5fbf', 'Câble de bus 16 bits', 'bus'),
    'ceiling_rail': ('#666666', 'Rail de plafond', 'rail'),
}
OBJETS = {
    'minecraft:coal': 'charbon', 'minecraft:quartz': 'quartz du Nether', 'minecraft:clay_ball': 'boule d’argile',
    'minecraft:copper_ingot': 'lingot de cuivre', 'minecraft:bone_meal': 'poudre d’os', 'minecraft:dried_kelp': 'algue séchée',
    'minecraft:chest': 'coffre',
}
CELLULES = {'etching_line': 3, 'spindle_drill': 2, 'screen_printer': 1, 'pick_and_place': 2, 'reflow_oven': 3,
            'inserter': 2, 'wave_solderer': 3, 'depaneler': 1, 'passives_line': 3, 'discretes_line': 3,
            'pod_loader': 2, 'photo_cell': 3, 'process_cell': 3, 'wafer_prober': 2}


def court(ident):
    return ident[len(SC):] if ident.startswith(SC) else ident


def charger(nom):
    return json.loads((ICI / 'plans' / f'{nom}.json').read_text(encoding='utf-8'))


def cases(plan, salle=False):
    """Liste (x, y, z, id court, bloc, numéro de case d'une machine) ; les blocs posés ensuite remplacent les premiers."""
    monde = {}
    for bloc in plan['blocks']:
        if bloc.get('room') and not salle:
            continue
        ident = court(bloc['id'])
        x, y, z = bloc['at']
        if 'to' in bloc:
            a, b = bloc['at'], bloc['to']
            for i in range(min(a[0], b[0]), max(a[0], b[0]) + 1):
                for j in range(min(a[1], b[1]), max(a[1], b[1]) + 1):
                    for k in range(min(a[2], b[2]), max(a[2], b[2]) + 1):
                        monde[(i, j, k)] = (ident, bloc, 0)
            continue
        n = CELLULES.get(ident, 1)
        for part in range(n):
            dx, dz = VECTEURS[FLUX[bloc['facing']]] if n > 1 else (0, 0)
            monde[(x + dx * part, y, z + dz * part)] = (ident, bloc, part)
    return monde


def liste_blocs(noms):
    """Quantités de blocs à fabriquer (une machine de plusieurs cases compte pour un)."""
    total = {}
    for nom in noms:
        for (_, _, _), (ident, bloc, part) in cases(charger(nom)).items():
            if part == 0:
                total[ident] = total.get(ident, 0) + 1
    rangs = []
    for ident, n in total.items():
        nom = CABLES[ident][1] if ident in CABLES else BLOCS[ident][2]
        rangs.append((nom, n, ident in CABLES))
    rangs.sort(key=lambda r: (r[2], r[0]))
    return rangs


def tableau_blocs(plan):
    rangs = liste_blocs([plan])
    moitie = (len(rangs) + 1) // 2
    lignes = []
    for i in range(moitie):
        cellules = ''
        for r in (rangs[i], rangs[i + moitie] if i + moitie < len(rangs) else None):
            cellules += f'<td>{html.escape(r[0])}</td><td class="n">{r[1]}</td>' if r else '<td></td><td></td>'
        lignes.append(f'<tr>{cellules}</tr>')
    return ('<table class="blocs"><tr><th>Bloc</th><th class="n">Qté</th><th>Bloc</th><th class="n">Qté</th></tr>'
            + ''.join(lignes) + '</table>')


def prises(ident, bloc, part):
    """Faces d'alimentation d'un bloc (directions horizontales)."""
    facing = bloc.get('facing')
    if ident in ('copper_cable', 'power_cable'):
        return {'north', 'south', 'east', 'west'}
    if ident == 'circuit_breaker':
        return {facing, OPPOSE[facing]}
    if ident in ('audio_speaker', 'audio_keyboard', 'bus_cable_16'):
        return set()
    if ident in ('pcb',):
        return {OPPOSE[facing]}
    if ident == 'clean_room_filter' or ident == 'optical_sensor' or ident.startswith('minecraft:') or ident in (
            'conveyor', 'conveyor_sorter', 'network_cable', 'signal_cable', 'ceiling_rail'):
        return set()
    if part != 0:
        return set()
    return {OPPOSE[facing]}


def relie(monde, p, direction, famille):
    dx, dz = VECTEURS[direction]
    q = (p[0] + dx, p[1], p[2] + dz)
    if q not in monde:
        return False
    ident, bloc, part = monde[q]
    if famille == 'puissance':
        return OPPOSE[direction] in prises(ident, bloc, part)
    if famille == 'rail':
        return ident in ('ceiling_rail', 'hoist_dock')
    if famille == 'reseau':
        return ident == 'network_cable' or ident == 'supervision_station' or ident == 'hoist_dock'
    if famille == 'bus':   # le rack prend le bus sur ses côtés, le dessus et le dessous, jamais devant ni derrière
        return ident in ('bus_cable_16', 'pcb') or ident == 'audio_rack' and OPPOSE[direction] not in (
            bloc['facing'], OPPOSE[bloc['facing']])
    return ident in ('signal_cable', 'pcb', 'robotic_arm')


def plan_svg(nom, y, salle=False, largeur_mm=178, hauteur_max_mm=120):
    """Une couche vue de dessus, nord en haut, une case = un bloc."""
    plan = charger(nom)
    monde = cases(plan, salle)
    xs = [p[0] for p in monde]
    zs = [p[2] for p in monde]
    x0, x1, z0, z1 = min(xs), max(xs), min(zs), max(zs)
    nx, nz = x1 - x0 + 1, z1 - z0 + 1
    marge = 7.0
    c = min((largeur_mm - marge - 9) / nx, (hauteur_max_mm - marge) / nz, 11.0)
    w, h = marge + nx * c + 9, marge + nz * c + 1
    o = [f'<svg class="plan" width="{w:.1f}mm" height="{h:.1f}mm" viewBox="0 0 {w:.1f} {h:.1f}">']
    fonte = max(1.9, min(3.0, c * 0.3))

    def texte(tx, ty, t, taille=fonte, gras=False, couleur='#111'):
        o.append(f'<text x="{tx:.2f}" y="{ty:.2f}" font-size="{taille:.2f}" text-anchor="middle" fill="{couleur}"'
                 f'{" font-weight=\"bold\"" if gras else ""}>{html.escape(t)}</text>')

    def coin(x, z):
        return marge + (x - x0) * c, marge + (z - z0) * c

    for i in range(nx):
        texte(marge + (i + 0.5) * c, marge - 1.6, str(x0 + i).replace('-', '−'), 2.3, couleur='#555')
    for k in range(nz):
        texte(marge / 2, marge + (k + 0.5) * c + 0.8, str(z0 + k).replace('-', '−'), 2.3, couleur='#555')
    for i in range(nx + 1):
        o.append(f'<line x1="{marge + i * c}" y1="{marge}" x2="{marge + i * c}" y2="{marge + nz * c}" stroke="#d0d0d0" stroke-width="0.15"/>')
    for k in range(nz + 1):
        o.append(f'<line x1="{marge}" y1="{marge + k * c}" x2="{marge + nx * c}" y2="{marge + k * c}" stroke="#d0d0d0" stroke-width="0.15"/>')
    # repères pâles : les machines des autres couches
    for (x, j, z), (ident, bloc, part) in monde.items():
        if j != y and (x, y, z) not in monde and ident not in CABLES and not bloc.get('room'):
            a, b = coin(x, z)
            o.append(f'<rect x="{a + 0.5}" y="{b + 0.5}" width="{c - 1}" height="{c - 1}" fill="none" stroke="#b5b5b5" stroke-width="0.25" stroke-dasharray="0.8,0.6"/>')
    # câbles d'abord
    for (x, j, z), (ident, bloc, part) in sorted(monde.items()):
        if j != y or ident not in CABLES:
            continue
        couleur, _, famille = CABLES[ident]
        a, b = coin(x, z)
        mx, mz = a + c / 2, b + c / 2
        epais = {'power_cable': c * 0.26, 'copper_cable': c * 0.16, 'network_cable': c * 0.13,
                 'signal_cable': c * 0.13, 'bus_cable_16': c * 0.2, 'ceiling_rail': c * 0.3}[ident]
        tirets = f' stroke-dasharray="{c * 0.22},{c * 0.1}"' if ident == 'network_cable' else ''
        for d, (dx, dz) in VECTEURS.items():
            if relie(monde, (x, j, z), d, famille):
                o.append(f'<line x1="{mx}" y1="{mz}" x2="{mx + dx * c / 2}" y2="{mz + dz * c / 2}" stroke="{couleur}" stroke-width="{epais}"{tirets}/>')
        o.append(f'<circle cx="{mx}" cy="{mz}" r="{max(epais * 0.75, c * 0.14)}" fill="{couleur}"/>')
        # liaison verticale : haut / bas
        marques = ''
        for dj, signe in ((1, '▲'), (-1, '▼')):
            v = monde.get((x, j + dj, z))
            if v and ((famille == 'puissance' and v[0] in ('copper_cable', 'power_cable', 'clean_room_filter'))
                      or (famille == 'reseau' and (v[0] == 'network_cable' or v[0] in CELLULES or v[0] == 'robotic_arm'))):
                marques += signe
        if marques:
            texte(a + c * 0.76, b + c * 0.3, marques, fonte * 0.85, couleur=couleur)
    # blocs
    for (x, j, z), (ident, bloc, part) in sorted(monde.items()):
        if j != y or ident in CABLES or part != 0:
            continue
        code, couleur, _ = BLOCS[ident]
        n = CELLULES.get(ident, 1)
        facing = bloc.get('facing')
        dernieres = [(x, z)]
        if n > 1:
            dx, dz = VECTEURS[FLUX[facing]]
            dernieres = [(x + dx * p, z + dz * p) for p in range(n)]
        a = min(coin(*p)[0] for p in dernieres)
        b = min(coin(*p)[1] for p in dernieres)
        larg = (max(coin(*p)[0] for p in dernieres) - a) + c
        haut = (max(coin(*p)[1] for p in dernieres) - b) + c
        bord = '#8aa9b5' if bloc.get('room') else '#222'
        o.append(f'<rect x="{a + 0.3}" y="{b + 0.3}" width="{larg - 0.6}" height="{haut - 0.6}" rx="0.8" fill="{couleur}" stroke="{bord}" stroke-width="{0.15 if bloc.get("room") else 0.3}"/>')
        if ident == 'combustion_generator':
            code = f'G{bloc["volts"]}'
        if ident == 'circuit_breaker':
            code = f'D{bloc["rating"]}'
        if ident == 'conveyor':
            fl = {'north': '↑', 'south': '↓', 'east': '→', 'west': '←'}[facing]
            texte(a + c / 2, b + c / 2 + c * 0.17, fl, c * 0.6, True)
            continue
        if not code:
            continue
        # façade : triangle noir sur le côté regardé
        if facing in VECTEURS and ident not in ('minecraft:hopper', 'minecraft:chest', 'minecraft:iron_door'):
            ex, ez = coin(x, z)
            mx, mz = ex + c / 2, ez + c / 2
            dx, dz = VECTEURS[facing]
            t = c * 0.16
            sx, sz = mx + dx * (c / 2 - 0.3), mz + dz * (c / 2 - 0.3)
            o.append(f'<polygon points="{sx},{sz} {sx - dx * t - dz * t},{sz - dz * t + dx * t} {sx - dx * t + dz * t},{sz - dz * t - dx * t}" fill="#111"/>')
        if ident == 'minecraft:hopper':
            fl = {'north': '↑', 'south': '↓', 'east': '→', 'west': '←', 'down': '⤓'}[facing]
            code = 'E' + fl
        if n > 1:
            nom_long = code + (' ' + ({'east': '→', 'west': '←', 'north': '↑', 'south': '↓'}[FLUX[facing]]))
            texte(a + larg / 2, b + haut / 2 + fonte * 0.35, nom_long, min(fonte * 1.05, larg / (len(nom_long) * 0.66)), True)
        else:
            texte(a + larg / 2, b + haut / 2 + fonte * 0.35, code, min(fonte, c / (max(len(code), 1) * 0.66)), True)
    # câbles audio : de bloc à bloc, à travers l'air
    for bout, autre in plan.get('liens', []):
        if y not in (bout[1], autre[1]):
            continue
        (a, b), (d, e) = coin(bout[0], bout[2]), coin(autre[0], autre[2])
        a, b, d, e = a + c / 2, b + c * .78, d + c / 2, e + c * .78
        creux = max(b, e) + c * .55
        o.append(f'<path d="M{a:.2f},{b:.2f} Q{(a + d) / 2:.2f},{creux:.2f} {d:.2f},{e:.2f}" fill="none" stroke="#7a3db8" '
                 f'stroke-width="{c * .09:.2f}" stroke-dasharray="{c * .2:.2f},{c * .1:.2f}"/>')
        for px, py in ((a, b), (d, e)):
            o.append(f'<circle cx="{px:.2f}" cy="{py:.2f}" r="{c * .09:.2f}" fill="#7a3db8"/>')
    # nord
    nx_ = marge + nx * c + 4.5
    o.append(f'<polygon points="{nx_},{marge} {nx_ - 2},{marge + 5} {nx_},{marge + 3.8} {nx_ + 2},{marge + 5}" fill="#111"/>')
    texte(nx_, marge + 9, 'N', 3.2, True)
    o.append('</svg>')
    return ''.join(o)


def couches(nom, salle=False):
    return sorted({p[1] for p in cases(charger(nom), salle)})


def legende(noms, salle=False):
    vus, volts, calibres, audio = [], set(), set(), False
    for nom in noms:
        audio |= bool(charger(nom).get('liens'))
        for bloc in charger(nom)['blocks']:
            volts |= {bloc['volts']} if 'volts' in bloc else set()
            calibres |= {bloc['rating']} if 'rating' in bloc else set()
        for p, (ident, bloc, part) in sorted(cases(charger(nom), salle).items()):
            if ident not in vus:
                vus.append(ident)
    morceaux = []
    for ident in vus:
        if ident in CABLES:
            couleur, texte, _ = CABLES[ident]
            morceaux.append(f'<span><i style="background:{couleur};height:1.2mm"></i>{html.escape(texte)}</span>')
        else:
            code, couleur, texte = BLOCS[ident]
            code = {'combustion_generator': ' / '.join(f'G{v}' for v in sorted(volts)),
                    'circuit_breaker': ' / '.join(f'D{v}' for v in sorted(calibres)), 'conveyor': '→'}.get(ident, code)
            morceaux.append(f'<span><i style="background:{couleur}"></i>{"<b>" + code + "</b> " if code else ""}{html.escape(texte)}</span>')
    if audio:
        morceaux.append('<span><i style="background:#7a3db8;height:.8mm"></i>Câble audio, tiré de bloc à bloc</span>')
    etages = any(len(couches(nom, salle)) > 1 for nom in noms)
    if etages:
        morceaux.append('<span><b>▲ ▼</b> le câble continue au-dessus / au-dessous</span>')
    morceaux.append('<span><b>◣</b> triangle noir : façade</span>')
    if etages:
        morceaux.append('<span><i class="pointille"></i>repère : bloc d’une autre couche</span>')
    return '<div class="legende">' + ''.join(morceaux) + '</div>'


def flux(rangs):
    """Schéma du flux de matière : chaque rangée est une chaîne « [boîte, texte de la flèche, boîte, …] »."""
    lignes = []
    for rang in rangs:
        ligne = ''
        for i, item in enumerate(rang):
            if i % 2 == 0:
                fort = item.startswith('*')
                ligne += f'<span class="boite{" machine" if fort else ""}">{html.escape(item.lstrip("*"))}</span>'
            else:
                ligne += f'<span class="fleche"><small>{html.escape(item)}</small><b>→</b></span>'
        lignes.append(f'<div class="rang">{ligne}</div>')
    return '<div class="flux">' + ''.join(lignes) + '</div>'
