"""Schémas électroniques, listes de composants et courbes du guide, tirés de donnees/*.json (écrits par outils/exporter.sh).

Rien n'est redessiné à la main : les symboles, les fils et les mesures sont ceux du mod.
"""
import html
import json
import math
from pathlib import Path

ICI = Path(__file__).resolve().parent
DONNEES = ICI / 'donnees'
FIL, TRAIT, REPERE, VALEUR = '#1d5fbf', '#111', '#7d1812', '#333'
COULEURS = ['#257de0', '#f47230', '#00b894']      # palette vérifiée (daltonisme) ; trois séries au plus par figure
NOMS = {
    'resistor': 'Résistance', 'capacitor': 'Condensateur', 'capacitor_polarized': 'Condensateur polarisé',
    'diode': 'Diode', 'npn': 'Transistor NPN', 'pnp': 'Transistor PNP', 'jfet_n': 'JFET canal N',
    'op_amp_audio': 'AOP audio', 'ota': 'OTA', 'jack': 'Jack', 'potentiometer': 'Potentiomètre',
}
ORDRE = list(NOMS)


def lire(nom):
    return json.loads((DONNEES / f'{nom}.json').read_text(encoding='utf-8'))


MONTAGES, MESURES, VARIANTES, VOIX = (lire(n) for n in ('montages', 'mesures', 'variantes', 'voix'))


def virgule(x, chiffres=3):
    """Nombre à la française, à tant de chiffres significatifs."""
    if x == 0:
        return '0'
    d = max(0, chiffres - 1 - math.floor(math.log10(abs(x))))
    t = f'{x:.{d}f}'
    entier, _, reste = t.partition('.')
    signe = '−' if entier.startswith('-') else ''
    entier = entier.lstrip('-')
    if len(entier) > 4:
        entier = f'{int(entier):,}'.replace(',', '\u202f')
    return signe + entier + (',' + reste if reste else '')


def si(x, unite, chiffres=3):
    for seuil, prefixe in ((1e6, 'M'), (1e3, 'k'), (1, ''), (1e-3, 'm'), (1e-6, 'µ'), (1e-9, 'n'), (1e-12, 'p')):
        if abs(x) >= seuil * 0.99999:
            t = virgule(x / seuil, chiffres)
            if ',' in t:
                t = t.rstrip('0').rstrip(',')
            return f'{t}\u00a0{prefixe}{unite}'
    return f'0\u00a0{unite}'


def _naturel(ref):
    lettres = ref.rstrip('0123456789')
    return lettres, int(ref[len(lettres):] or 0)


def valeur(part):
    v = part['values']
    if 'ohms' in v:
        return si(v['ohms'], 'Ω')
    if 'farads' in v:
        return si(v['farads'], 'F')
    return ''


# ---- Schéma -------------------------------------------------------------------------------------------------------

def schema(ident, largeur_mm=180.0, hauteur_max_mm=120.0, fenetre=None, texte_mm=None, surligne=(),
           zones=(), caches=(), noeuds=()):
    """Le montage d'exemple tel que le mod le dessine.

    fenetre  : (x0, y0, x1, y1) en pas de grille pour ne montrer qu'une partie
    surligne : repères à mettre en évidence (« R3 »)
    zones    : [(nom, couleur, x, y du nom, [(x0, y0, x1, y1)…])…], les blocs du montage sur fond coloré
    caches   : [(x0, y0, x1, y1)…], parties de la fenêtre laissées blanches, car elles appartiennent à un autre bloc
    noeuds   : [(x, y, nom)…], points du circuit que le texte nomme
    """
    plan = MONTAGES[ident]
    x0, y0, x1, y1 = fenetre or plan['box']
    if not fenetre:
        x0, y0, x1, y1 = x0 - 1.5, y0 - 1.8, x1 + 1.5, y1 + 1.2
    pas = min(largeur_mm / (x1 - x0), hauteur_max_mm / (y1 - y0), 5.2)
    w, h = (x1 - x0) * pas, (y1 - y0) * pas
    t = texte_mm or max(1.75, min(2.7, pas * 0.75))
    X = lambda x: (x - x0) * pas
    Y = lambda y: (y - y0) * pas
    e = max(0.16, pas * 0.06)
    o = [f'<svg class="schema" width="{w:.1f}mm" height="{h:.1f}mm" viewBox="0 0 {w:.2f} {h:.2f}">']
    for nom, couleur, x, y, rects in zones:
        o.extend(f'<rect x="{X(a):.2f}" y="{Y(b):.2f}" width="{(c - a) * pas:.2f}" height="{(d - b) * pas:.2f}" '
                 f'fill="{couleur}" shape-rendering="crispEdges"/>' for a, b, c, d in rects)
        o.append(f'<text x="{X(x):.2f}" y="{Y(y):.2f}" font-size="{t * 1.35:.2f}" font-weight="bold" fill="#333">'
                 f'{html.escape(nom)}</text>')
    dedans = lambda b: b[2] >= x0 and b[0] <= x1 and b[3] >= y0 and b[1] <= y1
    for part in plan['parts']:
        if part['ref'] in surligne and dedans(part['box']):
            a, b, c, d = part['box']
            o.append(f'<rect x="{X(a) - .8:.2f}" y="{Y(b) - .8:.2f}" width="{(c - a) * pas + 1.6:.2f}" '
                     f'height="{(d - b) * pas + 1.6:.2f}" rx="1" fill="#ffe7b8"/>')
    for a, b, c, d in plan['wires']:
        o.append(f'<line x1="{X(a):.2f}" y1="{Y(b):.2f}" x2="{X(c):.2f}" y2="{Y(d):.2f}" stroke="{FIL}" '
                 f'stroke-width="{e:.2f}" stroke-linecap="round"/>')
    for a, b in plan['junctions']:
        o.append(f'<circle cx="{X(a):.2f}" cy="{Y(b):.2f}" r="{e * 1.9:.2f}" fill="{FIL}"/>')

    def texte(x, y, s, ancre='middle', couleur=REPERE, gras=True, taille=t):
        o.append(f'<text x="{x:.2f}" y="{y:.2f}" font-size="{taille:.2f}" text-anchor="{ancre}" fill="{couleur}" '
                 f'stroke="#fff" stroke-width="{taille * .22:.2f}" paint-order="stroke" stroke-linejoin="round"'
                 f'{" font-weight=\"bold\"" if gras else ""}>{html.escape(s)}</text>')

    for part in plan['parts']:
        if not dedans(part['box']):
            continue
        for s in part['strokes']:
            if 'line' in s:
                points = ' '.join(f'{X(a):.2f},{Y(b):.2f}' for a, b in s['line'])
                o.append(f'<polyline points="{points}" fill="none" stroke="{TRAIT}" stroke-width="{e * 1.15:.2f}" '
                         f'stroke-linejoin="round" stroke-linecap="round"/>')
            elif 'circle' in s:
                a, b, r = s['circle']
                o.append(f'<circle cx="{X(a):.2f}" cy="{Y(b):.2f}" r="{r * pas:.2f}" fill="none" stroke="{TRAIT}" '
                         f'stroke-width="{e * 1.15:.2f}"/>')
            else:
                a, b = s['at']
                rail = part['kind'] in ('supply', 'supply_negative', 'input')
                texte(X(a), Y(b) + t * .36, s['text'], couleur=TRAIT, gras=rail, taille=t * (.95 if rail else .9))
    for part in plan['parts']:
        kind = part['kind']
        if kind in ('ground', 'supply', 'supply_negative', 'input') or not dedans(part['box']):
            continue
        a, b, c, d = part['box']
        x, y = part['at']
        v = valeur(part)
        debout = part['orientation'] in ('R90', 'R270', 'M90', 'M270')
        if kind in ('op_amp_audio', 'ota'):
            texte(X(x) - t * .3, Y(y - 1.75), part['ref'], ancre='end')
        elif kind == 'jack':
            signal = ['audio', 'hauteur', 'commande', 'porte'][int(part['values'].get('jack_signal', 0))]
            sens = 'entrée' if part['values'].get('jack_input') else 'sortie'
            texte(X((a + c) / 2), Y(b) - t * 1.35, part['ref'])
            texte(X((a + c) / 2), Y(b) - t * .3, f'{sens} {signal}', couleur=VALEUR, gras=False, taille=t * .88)
        elif kind in ('npn', 'pnp', 'jfet_n'):
            miroir = part['orientation'].startswith('M')
            texte(X(a) - t * .2 if miroir else X(c) + t * .3, Y(y) + t * .36, part['ref'],
                  ancre='end' if miroir else 'start')
        elif debout:
            texte(X(c) + t * .35, Y(y) - (t * .15 if v else -t * .36), part['ref'], ancre='start')
            if v:
                texte(X(c) + t * .35, Y(y) + t * .95, v, ancre='start', couleur=VALEUR, gras=False)
        else:
            texte(X(x), Y(b) - t * .35, part['ref'])
            if v:
                texte(X(x), Y(d) + t * 1.0, v, couleur=VALEUR, gras=False)
    o.extend(f'<rect x="{X(a):.2f}" y="{Y(b):.2f}" width="{(c - a) * pas:.2f}" height="{(d - b) * pas:.2f}" fill="#fff"/>'
             for a, b, c, d in caches)
    for x, y, nom in noeuds:
        texte(X(x), Y(y), nom, couleur='#1d5fbf', taille=t * 1.25)
    o.append('</svg>')
    return ''.join(o)


# ---- Composants ------------------------------------------------------------------------------------------------------

def composants(ident):
    """Tableau des composants d'un montage : nombre, type, repères et valeurs."""
    plan = MONTAGES[ident]
    rangs = []
    for kind in ORDRE:
        n = plan['bom'].get(kind)
        if not n:
            continue
        parts = [p for p in plan['parts'] if p['kind'] == kind]
        par_valeur = {}
        for p in parts:
            par_valeur.setdefault(valeur(p), []).append(p['ref'])
        for refs in par_valeur.values():
            refs.sort(key=_naturel)
        if list(par_valeur) == ['']:
            detail = ', '.join(par_valeur[''])
        else:
            detail = ' · '.join(f'<b>{v}</b> : {", ".join(refs)}' for v, refs in par_valeur.items())
        rangs.append(f'<tr><td class="n">{n}</td><td>{NOMS[kind]}</td><td>{detail}</td></tr>')
    return ('<table class="composants"><tr><th class="n">Qté</th><th>Composant</th><th>Repères et valeurs</th></tr>'
            + ''.join(rangs) + '</table>')


def total(idents):
    """Somme des composants de plusieurs montages : {type: nombre}."""
    somme = {}
    for i in idents:
        for kind, n in MONTAGES[i]['bom'].items():
            somme[kind] = somme.get(kind, 0) + n
    return {k: somme[k] for k in ORDRE if k in somme}


# ---- Courbes ---------------------------------------------------------------------------------------------------------

_CADRES = []


def _graduations(a, b, log):
    if log:
        n0, n1 = math.ceil(math.log10(a) - 1e-9), math.floor(math.log10(b) + 1e-9)
        return [10.0 ** n for n in range(n0, n1 + 1)]
    brut = (b - a) / 5
    base = 10 ** math.floor(math.log10(brut))
    pas = min((m * base for m in (1, 2, 2.5, 5, 10) if m * base >= brut * .999))
    k = math.ceil(a / pas - 1e-9)
    out = []
    while k * pas <= b + pas * 1e-6:
        out.append(k * pas)
        k += 1
    return out


def courbe(series, titre_x, titre_y, titre='', largeur=86, hauteur=50, log_x=False, log_y=False, x=None, y=None,
           points=False, reperes=(), format_x=None, format_y=None):
    """Figure en lignes. series : [(nom, [(x, y)…])…], trois au plus ; nom vide s'il n'y en a qu'une.

    x, y    : bornes (a, b) imposées
    reperes : [(x, texte)…], traits verticaux pointillés
    """
    if len(series) > 3:
        raise ValueError('trois courbes au plus par figure')
    _CADRES.append(titre)
    cadre = f'cadre{len(_CADRES)}'   # un nom par figure : deux cadres du même nom se couperaient l'un l'autre
    tous = [p for _, s in series for p in s]
    ax, bx = x or (min(p[0] for p in tous), max(p[0] for p in tous))
    ay, by = y or (min(p[1] for p in tous), max(p[1] for p in tous))
    if not y and not log_y:
        marge = (by - ay) * .08 or 1
        ay, by = ay - marge, by + marge
    g, d, haut, bas = 11.5, 3, (4.5 if titre else 2) + (4 if len(series) > 1 else 0), 9
    w, h = largeur - g - d, hauteur - haut - bas
    fx = (lambda v: (math.log10(v) - math.log10(ax)) / (math.log10(bx) - math.log10(ax))) if log_x else (lambda v: (v - ax) / (bx - ax))
    fy = (lambda v: (math.log10(v) - math.log10(ay)) / (math.log10(by) - math.log10(ay))) if log_y else (lambda v: (v - ay) / (by - ay))
    X = lambda v: g + w * fx(v)
    Y = lambda v: haut + h * (1 - fy(v))
    o = [f'<svg class="courbe" width="{largeur}mm" height="{hauteur}mm" viewBox="0 0 {largeur} {hauteur}">']
    T = lambda tx, ty, s, a='middle', c='#444', f=2.35, extra='': o.append(
        f'<text x="{tx:.2f}" y="{ty:.2f}" font-size="{f}" text-anchor="{a}" fill="{c}"{extra}>{html.escape(s)}</text>')
    nombre = lambda v: virgule(v, 3).rstrip('0').rstrip(',') if ',' in virgule(v, 3) else virgule(v, 3)
    court = lambda v: (nombre(v / 1000) + 'k') if log_x and v >= 1000 else nombre(v)
    if titre:
        T(g, 3, titre, 'start', '#111', 2.7, ' font-weight="bold"')
    for v in _graduations(ay, by, log_y):
        o.append(f'<line x1="{g}" x2="{g + w}" y1="{Y(v):.2f}" y2="{Y(v):.2f}" stroke="#e1e0d9" stroke-width=".18"/>')
        T(g - 1, Y(v) + .8, (format_y or nombre)(v), 'end')
    for v in _graduations(ax, bx, log_x):
        o.append(f'<line x1="{X(v):.2f}" x2="{X(v):.2f}" y1="{haut + h}" y2="{haut + h + .8}" stroke="#888" stroke-width=".2"/>')
        T(X(v), haut + h + 3.3, (format_x or court)(v))
    o.append(f'<line x1="{g}" x2="{g + w}" y1="{haut + h}" y2="{haut + h}" stroke="#888" stroke-width=".25"/>')
    T(g + w / 2, hauteur - 1.2, titre_x)
    T(2.6, haut + h / 2, titre_y, extra=f' transform="rotate(-90 2.6 {haut + h / 2:.2f})"')
    for v, s in reperes:
        o.append(f'<line x1="{X(v):.2f}" x2="{X(v):.2f}" y1="{haut}" y2="{haut + h}" stroke="#777" stroke-width=".22" stroke-dasharray="1,.8"/>')
        droite = fx(v) > .7
        T(X(v) + (-.8 if droite else .8), haut + 2.4, s, 'end' if droite else 'start', '#333')
    o.append(f'<clipPath id="{cadre}"><rect x="{g}" y="{haut - .3}" width="{w}" height="{h + .6}"/></clipPath>')
    for i, (nom, s) in enumerate(series):
        trace = ' '.join(f'{X(a):.2f},{Y(max(b, ay * .5) if log_y else b):.2f}' for a, b in s)
        o.append(f'<polyline points="{trace}" fill="none" stroke="{COULEURS[i]}" stroke-width=".5" '
                 f'stroke-linejoin="round" clip-path="url(#{cadre})"/>')
        if points:
            o.extend(f'<circle cx="{X(a):.2f}" cy="{Y(b):.2f}" r=".85" fill="{COULEURS[i]}" stroke="#fff" stroke-width=".3"/>'
                     for a, b in s if ax <= a <= bx)
    if len(series) > 1:
        lx, ly = g, haut - 1.5
        for i, (nom, _) in enumerate(series):
            o.append(f'<line x1="{lx}" x2="{lx + 4}" y1="{ly - .8}" y2="{ly - .8}" stroke="{COULEURS[i]}" stroke-width=".7"/>')
            T(lx + 5, ly, nom, 'start', '#222')
            lx += 8 + len(nom) * 1.32
    o.append('</svg>')
    return ''.join(o)


def figures(*svg, legende=''):
    """Une ou deux courbes côte à côte, avec une légende."""
    return ('<figure class="courbes"><div class="duo">' + ''.join(svg) + '</div>'
            + (f'<figcaption>{legende}</figcaption>' if legende else '') + '</figure>')


def reponse_hz(i):
    return 20.0 * (2.0e4 / 20.0) ** (i / 30.0)


def reponse(ident, commande):
    """[(Hz, dB)…] d'un filtre à cette commande, en volts."""
    p = next(p for p in MESURES[ident]['points'] if abs(p['v'] - commande) < 1e-6)
    return [(reponse_hz(i), 20 * math.log10(max(g, 1e-6))) for i, g in enumerate(p['gains'])]


def periode(ident, periodes=2):
    """Forme d'onde mesurée d'un oscillateur : [(ms, V)…] sur quelques périodes."""
    m = MESURES[ident]
    note = min(m['notes'], key=lambda n: abs(n['v']))
    onde = m['onde']
    n = len(onde)
    return [((k + .5) / n / note['hz'] * 1000, onde[k % n]) for k in range(n * periodes)]


def variante(montage, **valeurs):
    """Mesures du banc pour une variante, par exemple variante('relaxation', R3=2.2e4)."""
    for v in VARIANTES:
        if v['montage'] == montage and all(k in v['valeurs'] and math.isclose(v['valeurs'][k], x, rel_tol=1e-6)
                                           for k, x in valeurs.items()) and len(valeurs) == len(v['valeurs']):
            return v['mesures']
    raise KeyError(f'{montage} {valeurs}')
