"""Introduction : le synthé, la chaîne du son, le plan du guide, la lecture des dessins."""
from blocs import *
from dessins import flux
from schemas import MONTAGES, virgule

DO_HZ = 261.63   # note à 0 V (décision D129)


def symbole(ident, sorte):
    """Un seul symbole du mod, sans ses voisins ni ses fils."""
    part = next(c for c in MONTAGES[ident]['parts'] if c['kind'] == sorte)
    a, b, c, d = part['box']
    x0, y0, l, h, pas = a - .4, b - .4, c - a + .8, d - b + .8, 3.0
    X, Y = lambda x: (x - x0) * pas, lambda y: (y - y0) * pas
    o = [f'<svg width="{l * pas:.1f}mm" height="{h * pas:.1f}mm" viewBox="0 0 {l * pas:.2f} {h * pas:.2f}">']
    for s in part['strokes']:
        if 'line' in s:
            points = ' '.join(f'{X(i):.2f},{Y(j):.2f}' for i, j in s['line'])
            o.append(f'<polyline points="{points}" fill="none" stroke="#111" stroke-width=".3" stroke-linecap="round"/>')
        elif 'circle' in s:
            i, j, r = s['circle']
            o.append(f'<circle cx="{X(i):.2f}" cy="{Y(j):.2f}" r="{r * pas:.2f}" fill="none" stroke="#111" stroke-width=".3"/>')
        else:
            i, j = s['at']
            o.append(f'<text x="{X(i):.2f}" y="{Y(j) + .8:.2f}" font-size="2.3" text-anchor="middle" fill="#111">{s["text"]}</text>')
    return ''.join(o) + '</svg>'


def symboles():
    cas = [('relaxation', 'resistor', 'Résistance'), ('relaxation', 'capacitor', 'Condensateur'),
           ('adsr', 'capacitor_polarized', 'Condensateur polarisé'), ('relaxation', 'op_amp_audio', 'AOP audio'),
           ('vca', 'ota', 'OTA'), ('vca', 'diode', 'Diode'), ('vca', 'npn', 'Transistor NPN'),
           ('vca', 'pnp', 'Transistor PNP'), ('vcf_jfet', 'jfet_n', 'JFET canal N'), ('relaxation', 'jack', 'Jack'),
           ('relaxation', 'supply', 'VCC = +12 V'), ('relaxation', 'supply_negative', 'VEE = −12 V'),
           ('relaxation', 'ground', 'Masse (0 V)'), ('grosse_caisse', 'potentiometer', 'Potentiomètre')]
    cellules = [f'<td style="width:14.28%;text-align:center;background:#fff;vertical-align:bottom">{symbole(i, k)}<br>{nom}</td>'
                for i, k, nom in cas]
    cellules += ['<td style="background:#fff"></td>'] * (-len(cellules) % 7)
    return '<table>' + ''.join('<tr>' + ''.join(cellules[i:i + 7]) + '</tr>' for i in range(0, len(cellules), 7)) + '</table>'


def tensions():
    notes = [(-24, 'Do1'), (-12, 'Do2'), (0, 'Do3'), (1, 'Do#3'), (2, 'Ré3'), (4, 'Mi3'), (7, 'Sol3'), (9, 'La3'),
             (12, 'Do4'), (24, 'Do5')]
    rangs = []
    for demi, nom in notes:
        v = demi / 12
        volts = '0 V' if demi == 0 else ('+' if demi > 0 else '−') + f'{abs(v):.4f}'.rstrip('0').rstrip('.').replace('.', ',') + ' V'
        rangs.append((volts, nom, f'{demi:+d}'.replace('-', '−') if demi else '0',
                      virgule(DO_HZ * 2 ** v, 4) + ' Hz'))
    milieu = len(rangs) // 2   # deux moitiés côte à côte
    return table(['Hauteur', 'Note', 'Demi-tons', 'Fréquence'] * 2, [a + b for a, b in zip(rangs[:milieu], rangs[milieu:])])


def chapitre():
    return [
        h1('', 'Introduction'),
        p('Un <b>synthétiseur modulaire</b> est un instrument en pièces détachées. Chaque <b>module</b> est un circuit '
          'qui fait une seule chose : produire un son, le filtrer, régler son volume, ou fabriquer une tension qui '
          'commande un autre module. Vous reliez les modules avec des <b>cordons</b>. Changez les cordons : vous '
          'changez l’instrument.'),
        p('Dans SiliciumCraft, vous ne trouvez pas de module tout fait. Vous dessinez son circuit, le banc de test le '
          'mesure, vous fabriquez sa carte, puis vous le glissez dans le rack. Ses défauts restent : une note un peu '
          'fausse ou un son un peu déformé s’entendent. Cette branche est facultative : aucune autre partie du mod '
          'n’en dépend.'),
        h2('La chaîne du son'),
        flux([['Clavier', 'hauteur', '*VCO', 'audio', '*VCF', 'audio', '*VCA', 'audio', 'Haut-parleur'],
              ['Clavier', 'porte', '*Enveloppe', 'commande', 'entrée commande du VCA']]),
        p('La <b>source</b> (le VCO) produit un signal qui se répète. Le <b>filtre</b> (VCF) retire une partie de ses '
          'harmoniques. L’<b>amplificateur commandé</b> (VCA) règle son volume. Le <b>clavier</b> donne deux tensions : '
          'la <b>hauteur</b> (quelle note) et la <b>porte</b> (touche enfoncée ou non). L’<b>enveloppe</b> transforme '
          'la porte, qui saute d’un coup, en une tension qui monte et descend doucement.'),
        table(['Module', 'Nom complet', 'Ce qu’il change à l’oreille'], [
            ('VCO', 'oscillateur commandé en tension', 'la <b>hauteur</b> : la note jouée'),
            ('VCF', 'filtre commandé en tension', 'le <b>timbre</b> : sourd ou brillant'),
            ('VCA', 'amplificateur commandé en tension', 'le <b>volume</b>'),
            ('Enveloppe (AR, ADSR)', 'attaque, déclin, maintien, relâchement', 'le <b>contour</b> de la note dans le temps'),
            ('Convertisseur (CNA)', 'convertisseur numérique-analogique', 'rien seul : il change un nombre en hauteur, pour le séquenceur'),
            ('Percussion', 'résonateur frappé par la porte', 'tout à la fois : un <b>coup</b> de tambour, sans VCO ni enveloppe'),
        ]),
        h2('L’ordre des chapitres'),
        p('Lisez-les dans l’ordre. Chaque module utilise des AOP audio, qui sont des puces : il faut l’<b>ère 4</b> '
          '(circuits intégrés) pour fabriquer le premier. Vous pouvez dessiner et écouter un circuit bien avant.'),
        table(['N°', 'Chapitre', 'Ère', 'À la fin, vous savez'], [
            ('1', 'Du schéma au module', '3 et 4', 'dessiner, tester, fabriquer, monter au rack'),
            ('2', 'Les pièces', '0 à 4', 'fabriquer chaque pièce et compter vos besoins'),
            ('3', 'Premier son', '4', 'entendre un oscillateur que vous avez construit'),
            ('4', 'L’oscillateur 1 V/octave (VCO)', '4', 'jouer juste sur plusieurs octaves'),
            ('5', 'Le filtre (VCF)', '4', 'façonner le timbre, avec ou sans résonance'),
            ('6', 'L’amplificateur commandé (VCA)', '4', 'régler le volume par une tension'),
            ('7', 'Les enveloppes', '4', 'donner une attaque et une fin à la note'),
            ('8', 'La voix complète', '4', 'jouer au clavier'),
            ('9', 'Convertisseur et séquenceur', '4', 'faire jouer la machine seule'),
            ('10', 'Façonner le son', '4', 'obtenir d’autres sons avec les mêmes modules'),
            ('11', 'La percussion', '4', 'fabriquer un tambour et une grosse caisse, et les faire jouer en rythme'),
            ('12', 'En cas de panne et aide-mémoire', '—', 'retrouver une cause et une valeur'),
        ]),
        h2('Ce qui a été vérifié'),
        ul('Les schémas, les valeurs et les mesures sont <b>exportés du code du mod</b>, pas recopiés à la main. Les deux percussions du '
           'chapitre 11 ne sont pas dans le jeu : dessinées pour ce guide, elles sont mesurées par le banc du mod.',
           'Les mesures de chaque module viennent du <b>vrai banc de test</b>. Les fréquences au rack sont calculées par '
           'le <b>moteur de son du jeu</b> ; aucun son n’a été écouté à l’oreille.',
           'Les trois plans du monde ont été <b>construits en jeu</b> à partir des mêmes fichiers que leurs dessins, blocs '
           'posés par programme. La tension, la puissance et l’état du rack y ont été relevés.',
           'Les recettes et les gestes sont tirés du code. Le parcours en survie n’a <b>pas été rejoué</b>.'),
        h2('Lire les schémas'),
        p('Les schémas reprennent le dessin de l’éditeur du jeu, avec d’autres couleurs. Ici, les <b>fils sont bleus</b> ; '
          'dans le jeu, leur couleur suit la tension. Les <b>repères sont rouges</b> (R3, C1, U1), avec la valeur à côté. '
          'Un <b>point</b> marque une connexion. Deux fils qui se croisent <b>sans point ne sont pas reliés</b>.'),
        symboles(),
        h2('Lire les plans du monde'),
        ul('Un plan est <b>vu de dessus</b>, <b>nord en haut</b>. Une case vaut un bloc. Tous les blocs sont posés au sol.',
           'Les chiffres du haut vont vers l’est (x), ceux de gauche vers le sud (z).',
           'Le <b>triangle noir</b> marque la façade : le côté qui vous regarde quand vous posez le bloc.'),
        h2('Les quatre signaux'),
        p('Tous les signaux sont des <b>tensions</b> mesurées par rapport à la masse. Quatre normes disent ce qu’elles '
          'signifient. Chaque prise d’un module en déclare une, mais le rack accepte tous les branchements.'),
        table(['Signal', 'Plage', 'Sens', 'Exemple'], [
            ('<b>Audio</b>', '±5 V (10 V crête à crête)', 'le son lui-même', 'sortie d’un VCO vers l’entrée d’un VCF'),
            ('<b>Hauteur</b>', '1 V par octave, 0 V = do 261,63 Hz', 'quelle note jouer', 'clavier vers VCO'),
            ('<b>Commande</b>', '0 à 5 V', 'combien : volume, coupure, force d’un coup', 'enveloppe vers VCA'),
            ('<b>Porte</b>', '0 V ou 5 V ; vraie au-dessus de 2,5 V', 'la touche est enfoncée', 'clavier vers enveloppe'),
        ]),
        p('Une <b>octave</b> double la fréquence. La loi de hauteur est donc une exponentielle, avec f<sub>0</sub> = '
          '261,63 Hz, le do du milieu du piano, noté <b>Do3</b> sur le rack :'),
        calc('f = f0 × 2^V                 V : tension de hauteur, en volts',
             '1 demi-ton = 1/12 d’octave = 1/12 V = 83,3 mV'),
        tensions(),
    ]
