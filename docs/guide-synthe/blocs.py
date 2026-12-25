"""Briques HTML du guide : chaque brique est un bloc que la mise en page ne coupe jamais."""
import html

import dessins
from schemas import si, virgule   # noqa: F401 (utilisés par les textes)

MESSAGES = []   # messages du jeu cités dans les tableaux de panne, contrôlés par construire_guide.py


def h1(n, t):
    return f'<h1 data-toc="1">{n}. {t}</h1>' if n != '' else f'<h1 data-toc="1">{t}</h1>'


def h2(t):
    return f'<h2 class="colle">{t}</h2>'


def h3(t):
    return f'<h3 class="colle">{t}</h3>'


def p(t):
    return f'<p>{t}</p>'


def ul(*l):
    return '<ul>' + ''.join(f'<li>{x}</li>' for x in l) + '</ul>'


def etapes(*l):
    """Une liste numérotée dont chaque étape peut passer à la page suivante, jamais se couper."""
    return [f'<ol start="{i}"><li>{x}</li></ol>' for i, x in enumerate(l, 1)]


def table(entetes, rangs, classe=''):
    return (f'<table class="{classe}"><tr>' + ''.join(f'<th>{e}</th>' for e in entetes) + '</tr>'
            + ''.join('<tr>' + ''.join(f'<td>{c}</td>' for c in r) + '</tr>' for r in rangs) + '</table>')


def pannes(*rangs):
    """(message exact du jeu avec ses %1$s ou %s, cause, remède)"""
    rangs = [(m.replace('’', "'"), c, r) for m, c, r in rangs]   # le jeu écrit l'apostrophe droite
    MESSAGES.extend(r[0] for r in rangs)
    import re
    joli = lambda m: re.sub(r'%(\d\$)?s', '…', m)
    return table(['Message affiché', 'Cause', 'Remède'],
                 [(f'<span class="msg">{joli(m)}</span>', c, r) for m, c, r in rangs], 'pannes')


def symptomes(*rangs):
    """Comme pannes(), pour ce qu'on entend ou voit sans message."""
    return table(['Ce qu’on constate', 'Cause', 'Remède'],
                 [(f'<span class="msg">{m}</span>', c, r) for m, c, r in rangs], 'pannes')


def calc(*lignes):
    return '<div class="calc">' + '<br>'.join(lignes) + '</div>'


def pourquoi(titre, *paras):
    return f'<div class="pourquoi"><b>Pourquoi ? {titre}</b>' + ''.join(f'<p>{x}</p>' for x in paras) + '</div>'


def attention(t):
    return f'<div class="attention">{t}</div>'


def astuce(t):
    return f'<div class="astuce">{t}</div>'


def image(nom, texte, classe=''):
    return f'<figure class="{classe}"><img src="IMAGES/{nom}.jpg"><figcaption>{texte}</figcaption></figure>'


def images(*paires, classe=''):
    return f'<div class="duo {classe}">' + ''.join(image(n, t) for n, t in paires) + '</div>'


def figure(svg, texte=''):
    return f'<figure class="dessin">{svg}' + (f'<figcaption>{texte}</figcaption>' if texte else '') + '</figure>'


def plans(nom, titres, hauteur=105):
    """Les couches d'un plan de construction ; hauteur en mm, ou une valeur par couche."""
    blocs = []
    for y in dessins.couches(nom):
        if y in titres:
            haut = hauteur.get(y, 80) if isinstance(hauteur, dict) else hauteur
            blocs.append(f'<div class="couche"><h3>{titres[y]}</h3>{dessins.plan_svg(nom, y, hauteur_max_mm=haut)}</div>')
    return blocs + [dessins.legende([nom])]
