"""Chapitre 11 : la percussion (tambour à un AOP, grosse caisse à accent et chute de note)."""
import math

from blocs import *
from facade import PATCHS, cordons, facade
from schemas import MESURES, composants, courbe, figures, schema, si, variante, virgule

TOM, CAISSE = MESURES['tambour'], MESURES['grosse_caisse']
COUP = TOM['coups'][0]
R1, R2, C = 2.2e6, 220.0, 47e-9

# Les six blocs de la grosse caisse sur son schéma : nom, couleur, place du nom, rectangles.
ZONES = [
    ('1 · Déclenchement', '#e8f1fb', -4, -9, [(-4.6, -10.4, 23.4, 5.7)]),
    ('2 · Accent', '#fdf0e0', 28, -3.4, [(23.4, -5.2, 46, 5.7), (16.6, 5.7, 46, 13.8)]),
    ('5 · Chute de la note', '#eaf6ec', 1, -37, [(-.4, -38.4, 63, -13), (63, -23.4, 67.8, -9.3)]),
    ('3 · Résonateur', '#fbe9ee', 71.2, -3.6, [(63, -28.2, 83, -23.4), (67.8, -23.4, 83, -9.3), (48.4, -9.3, 83, 7.4),
                                              (56.3, -28.2, 63, -23.4)]),
    ('4 · Entretien', '#f0eafa', 75.2, -44.5, [(63, -47.4, 83, -28.2)]),
    ('6 · Sortie', '#f2f2ea', 50, 14, [(46, 10, 83.5, 35.4)]),
]


T_CAISSE = [(65.3, -25.5, 'T')]
NOM_V = {0: '0 V', 1.25: '1,25 V', 2.5: '2,5 V', 5: '5 V'}


def coup(accent, hauteur=0, mesures=CAISSE):
    return next(c for c in mesures['coups'] if c['accent'] == accent and c['hauteur'] == hauteur)


def hz(x):
    return f'{virgule(x, 3)} Hz'


def v2(x):
    return f'{x:.2f} V'.replace('.', ',')


def s2(x):
    if x < .1:
        return f'{x * 1000:.0f} ms'
    return f'{x:.2f} s'.replace('.', ',')


def ms(points, fin):
    return [(t * 1000, v) for t, v in points if t * 1000 <= fin]


def suivi(ident, t0=0.0, t1=99.0):
    """La crête à la sortie du rack, mesurée toutes les 20 ms."""
    return [(t + .01, crete) for t, crete in PATCHS[ident]['contour'] if t0 <= t < t1]


def bloc(fenetre, legende, largeur=178, hauteur=80, caches=()):
    return figure(schema('grosse_caisse', fenetre=fenetre, zones=ZONES, largeur_mm=largeur, hauteur_max_mm=hauteur,
                         caches=caches, noeuds=T_CAISSE), legende)


def tambour():
    f, alpha = 1 / (2 * math.pi * C * math.sqrt(R1 * R2)), 1 / (R1 * C)
    tom = lambda **valeurs: variante('tambour', **valeurs)['coups'][0]
    notes = [('47 Ω', 'tom aigu', 47), ('100 Ω', 'tom moyen', 100), ('<b>220 Ω</b>', 'tom grave', 220),
             ('470 Ω', '', 470), ('1 kΩ', '', 1000), ('2,2 kΩ', 'grosse caisse simple', 2200)]
    clave = variante('claves', C1=4.7e-9, C2=4.7e-9, C3=4.7e-9, R2=82)['coups'][0]
    return [
        h2('Un tambour en dix pièces'),
        table(['En bref', ''], [
            ('Entrée', 'porte'), ('Sortie', f'audio, ±{virgule(COUP["crete"], 3)} V'),
            ('Son', f'une note de {hz(COUP["finale"])} qui s’éteint : −20 dB en {s2(COUP["duree"])}'),
            ('Pièces', '1 AOP audio, 1 diode, 3 résistances, 3 condensateurs, 2 jacks'),
            ('Puissance', si(TOM['puissance_w'], 'W', 3))], 'etroit'),
        figure(schema('tambour', largeur_mm=165, noeuds=[(17.2, -.8, 'T')]), 'Le tambour. À gauche, ce qui frappe : C3, R3, D1. À droite, ce qui '
                                                  'sonne : C1, C2, R1, R2 et U1.'),
        composants('tambour'),

        h3('Ce qui sonne : le T ponté'),
        p('C1, C2 et R2 forment un <b>T</b> ; R1 passe par-dessus, comme un pont. Appelons T le point commun de C1, C2 et '
          'R2. L’AOP garde son entrée « − » à 0 V (masse virtuelle). Le courant de C1 n’a donc qu’un chemin, R1, ce qui '
          'relie la tension de T à la sortie. La loi des nœuds en T donne ensuite, sans signal d’entrée :'),
        calc('d²v/dt² + 2α · dv/dt + ω0² · v = 0          v : tension de sortie',
             'α = 1 / (R1·C)          ω0 = 1 / (C·√(R1·R2))          avec C1 = C2 = C'),
        p('C’est l’équation d’un pendule qui frotte un peu : une fois lancé, il se balance à sa propre fréquence, et son '
          'amplitude baisse comme e<sup>−αt</sup>. Le son d’une peau frappée a cette forme.'),
        calc(f'note        f = 1 / (2π × 47 nF × √(2,2 MΩ × 220 Ω)) = {virgule(f, 4)} Hz   banc : {virgule(COUP["finale"], 4)} Hz',
             f'frottement  α = 1 / (2,2 MΩ × 47 nF) = {virgule(alpha, 3)} /s                        banc : {virgule(COUP["amortissement"], 3)} /s',
             f'durée       −20 dB : e^(−α·t) = 1/10, donc t = ln 10 / α = {virgule(math.log(10) / alpha, 3)} s        banc : {virgule(COUP["duree"], 3)} s',
             f'finesse     Q = ½·√(R1/R2) = {virgule(.5 * math.sqrt(R1 / R2), 3)}'),
        p('Le rapport R1/R2 fixe le <b>nombre d’oscillations</b> avant −20 dB : 0,73 × Q, soit 37 environ ici. Pour un son qui '
          'résonne, il le faut grand : ici 10 000.'),
        h3('Ce qui frappe : C3, R3 et D1'),
        p('Il faut un coup, pas une poussée. C3 et R3 forment un <b>dérivateur</b> : ils ne laissent passer que le '
          'changement de la porte. Au front montant, 5 V arrivent d’un coup à travers C3. À cet instant, la masse '
          'virtuelle tient T près de 0 V, et R1 est trop grande pour laisser passer grand-chose : toute la charge de C3 traverse '
          'C2 et fait sauter la sortie.'),
        calc('charge = C3 × (5 V − 0,6 V)          0,6 V : la diode D1',
             'premier sommet ≈ 4,4 V × C3 / C2 = 4,4 V          '
             f'banc : {virgule(COUP["crete"], 3)} V'),
        p('Ensuite, C3 finit de se charger à travers R3 : la pointe retombe avec une constante de temps de 0,5 ms, bien avant la fin de '
          'la première période (6,5 ms). D1 se bloque : '
          'le résonateur sonne seul. Quand la porte retombe, la pointe est négative. D1 l’arrête : relâcher la touche ne '
          'frappe pas une seconde fois.'),
        figures(courbe([('', ms(COUP['courbe'], 400))], 'temps (ms)', 'sortie (V)', 'Un coup de tambour, mesuré au banc',
                       largeur=178, hauteur=46, x=(0, 400), y=(-5, 5), reperes=[(COUP['duree'] * 1000, '−20 dB : reste 1/10')])),
        pourquoi('Un condensateur à l’entrée',
                 'La porte dure aussi longtemps que votre appui. Reliée directement au T, elle le pousserait deux fois, '
                 'en montant et en descendant. Le banc exige d’ailleurs un son qui s’éteint <b>pendant que la porte reste '
                 'ouverte</b> : c’est ce qui sépare une percussion d’une note tenue.'),
        h3('Accorder le tambour'),
        table(['R2'] + [n for n, _, _ in notes],
              [['Note'] + [hz(tom(R2=r)['finale']) for _, _, r in notes],
               ['Durée (−20 dB)'] + [s2(tom(R2=r)['duree']) for _, _, r in notes],
               ['Usage'] + [u or '·' for _, u, _ in notes]]),
        p('<b>R2 change la note sans toucher à la durée</b> : elle n’est pas dans la formule de α. Pour un bouton de '
          'façade, remplacez-la par 47 Ω en série avec un potentiomètre de 2,2 kΩ, curseur <code>W</code> relié à la broche 1 : la note va '
          'du grave (0 %) à l’aigu (100 %).'),
        table(['Changez', 'Note', 'Durée', 'Crête', 'Règle'], [
            ('R1 = 470 kΩ', hz(tom(R1=4.7e5)['finale']), s2(tom(R1=4.7e5)['duree']), v2(tom(R1=4.7e5)['crete']),
             'durée ∝ R1, note ∝ 1/√R1'),
            ('R1 = 4,7 MΩ', hz(tom(R1=4.7e6)['finale']), s2(tom(R1=4.7e6)['duree']), v2(tom(R1=4.7e6)['crete']), 'idem'),
            ('C3 = 22 nF', hz(tom(C3=2.2e-8)['finale']), s2(tom(C3=2.2e-8)['duree']), v2(tom(C3=2.2e-8)['crete']),
             'force du coup ∝ C3'),
            ('C3 = 10 nF', hz(tom(C3=1e-8)['finale']), s2(tom(C3=1e-8)['duree']), v2(tom(C3=1e-8)['crete']), 'idem'),
            ('<b>Claves</b> : C1 = C2 = C3 = 4,7 nF, R2 = 82 Ω', hz(clave['finale']), s2(clave['duree']), v2(clave['crete']),
             'C dix fois plus petit : dix fois plus court'),
        ]),
        h3('La fiche du tambour'),
        image('fiche-tambour', 'La fiche en jeu. À droite, la note semble trembler : regardez l’échelle, elle ne couvre que '
              '0,2 Hz.', 'ecran'),
    ]


def grosse_caisse():
    rv1 = lambda x: coup(5, 0, variante('grosse_caisse-RV1', position=x)) if x != .5 else coup(5)
    rv2 = lambda x: coup(5, 0, variante('grosse_caisse-RV2', position=x))
    rv7 = lambda x, a: coup(a, 0, variante('grosse_caisse-RV7', position=x)) if x != 1 else coup(a)
    par = lambda a, b: a * b / (a + b)
    c, r1 = 15e-9, 1e6
    note = lambda bas: 1 / (2 * math.pi * c * math.sqrt(bas * r1))
    bas = par(60e3, 470e3)
    g = par(47e3, 500e3) / 47e3
    perte, rendu = 1 / (r1 * c), g / (2 * 470e3 * c)
    limite = 1 / (1 / (2 * 470e3 / r1 * 47e3) - 1 / 47e3)   # RV2 où U3 rend toute la perte, en ohms
    rv5 = {q['hauteur']: q for q in variante('grosse_caisse-RV5', position=0)['coups'] if q['accent'] == 5}
    pt = lambda x: virgule(x * 1000, 3)
    # Les nombres que le texte arrondit à la main.
    assert round(note(bas), 1) == 46.0 and round(note(par(bas, 11e3))) == 111 and round(limite / 1e3) == 736
    return [
        h2('La grosse caisse'),
        p('Le tambour donne toujours le même coup. Une vraie grosse caisse frappe plus ou moins fort, et sa note <b>descend</b> '
          'pendant les premiers instants : c’est le « boum ». Ce montage fait les deux. Il est grand : construisez d’abord le '
          'tambour.'),
        table(['En bref', ''], [
            ('Entrées', 'porte (J2), commande (J3, l’<b>accent</b>), hauteur (J4) ; J3 et J4 peuvent rester sans cordon'),
            ('Sortie', f'audio (J1), ±{virgule(coup(5)["crete"], 3)} V à l’accent maximal'),
            ('Son', f'note de {hz(coup(5)["notes"][1][1])} qui descend à {hz(coup(5)["finale"])}, −20 dB en {s2(coup(5)["duree"])}'),
            ('Pièces', '58 : 25 résistances, 7 condensateurs, 9 diodes, 5 transistors, 4 AOP audio, 4 potentiomètres, 4 jacks'),
            ('Puissance', si(CAISSE['puissance_w'], 'W', 3)),
        ]),
        attention('Ni le tambour ni la grosse caisse ne sont dans les <b>Montages d’exemple</b> du jeu : dessinez-les à la main, '
                  'd’après les schémas de ce chapitre.'),
        p('Réglez les quatre jacks comme ceci. Un seul <b>Sens</b> ou <b>Signal</b> faux, et le banc ne reconnaît plus le '
          'module. Un seul cas lui échappe : J3 et J4 <b>échangés</b>. Il accepte le module, mais l’accent et la hauteur '
          'commandent alors l’un à la place de l’autre.'),
        table(['Jack', 'Sens', 'Signal', 'Rôle'], [
            ('J2', 'Entrée', 'Porte, 0 ou 5 V', 'le coup part quand elle s’ouvre'),
            ('J3', 'Entrée', 'Commande, 0 à 5 V', 'la force du coup'),
            ('J4', 'Entrée', 'Hauteur, 1 V/octave', 'retient la note en haut'),
            ('J1', 'Sortie', 'Audio, ±5 V', 'le son'),
        ], 'etroit'),
        p('Les potentiomètres se câblent en résistance variable, sauf RV5. Placez RV1, RV2 et RV5 à 50 %, et RV7 à 100 %. '
          'Les broches 1 et 2 sont les deux bouts, <code>W</code> le curseur : à 0 %, il touche la broche 1.'),
        table(['Bouton', 'Valeur', 'Curseur W relié à', 'Règle'], [
            ('RV1', '100 kΩ', 'broche 2 : 0 Ω à 0 %', 'l’accord'),
            ('RV2', '1 MΩ', 'broche 1 : 1 MΩ à 0 %', 'la durée'),
            ('RV5', '100 kΩ', 'la base de Q3 ; broche 1 côté J4, broche 2 à la masse', 'l’effet de l’entrée hauteur'),
            ('RV7', '100 kΩ', 'broche 2 : 0 Ω à 0 %', 'la saturation'),
        ]),
        figure(schema('grosse_caisse', hauteur_max_mm=228, zones=ZONES, noeuds=T_CAISSE), 'La grosse caisse entière. Chaque couleur est un bloc, '
               'expliqué plus loin avec son numéro.'),
        composants('grosse_caisse'),

        h3('1. Le déclenchement'),
        bloc((-4.6, -10.4, 46, 13.8), 'Les blocs 1 et 2 : de la porte à une impulsion courte, dont l’accent règle la hauteur.'),
        p('C3 et R7 forment un dérivateur, comme dans le tambour. U2 compare sa pointe à une tension fixe, donnée par R5 et R6. '
          'Tant que la pointe la dépasse, U2 sort son maximum, 10,7 V.'),
        calc('tension fixe = 12 V × 33 / (100 + 33) = 2,98 V',
             'pointe = 4,83 V × e^(−t/τ)          4,83 V : 5 V, moins la chute dans le 1 kΩ du jack',
             'τ = C3 × (R7 + 1 kΩ) = 10 nF × 40 kΩ = 0,4 ms',
             'impulsion : 0,4 ms × ln(4,83 / 2,98) = 0,19 ms          solveur du mod : 0,20 ms'),
        p('L’impulsion a donc toujours la même durée, que la touche soit tenue ou non. D1 efface la pointe négative quand la '
          'porte retombe.'),
        h3('2. L’accent'),
        p('D9 laisse passer l’impulsion et bloque les −10,7 V que U2 sort le reste du temps. Le PNP Q4 sert de <b>plafond</b> : '
          'son émetteur ne peut pas dépasser la tension de J3 de plus d’une jonction, 0,6 V environ. L’impulsion, prise entre R15 '
          'et R18, s’arrête donc plus ou moins haut. Q1, en suiveur, la recopie avec du courant, 0,6 V plus bas.'),
        calc('à 0 V, base de Q1 = (10,1/100 k + 0,6/22 k) / (1/100 k + 1/100 k + 1/22 k) = 1,96 V',
             '10,1 V : les 10,7 V de U2, moins D9          sortie de Q1 ≈ 1,96 − 0,6 ≈ 1,4 V, solveur : 1,3 V'),
        table(['Accent (J3)', 'Impulsion en sortie de Q1', 'Crête du coup', 'Note finale', 'Durée (−20 dB)'],
              [(NOM_V[a], pic, v2(coup(a)['crete']), hz(coup(a)['finale']),
                s2(coup(a)['duree'])) for a, pic in ((0, '1,3 V'), (1.25, '2,2 V'), (2.5, '3,0 V'), (5, '3,8 V'))]),
        p('La deuxième colonne vient du solveur du mod, avec une sonde sur l’émetteur de Q1 ; les autres, du banc.'),
        p('À 0 V, il reste un coup très faible, douze fois plus petit que le plus fort : une « note fantôme » de batteur. '
          'Au-dessus de 4 V environ, le plafond passe au-dessus de l’impulsion : l’accent ne change presque plus rien.'),

        h3('3. Le résonateur'),
        bloc((48, -47.4, 83.6, 7.6), 'Les blocs 3 et 4 : le T ponté autour de U1, et U3 qui lui rend ses pertes. Q5 et R14 '
             'appartiennent au bloc 5.', 120, 145, caches=[(48, -47.4, 56, -9.4)]),
        p('C’est le T ponté du tambour, avec C1 = C2 = 15 nF et R1 = 1 MΩ. L’impulsion arrive par l’entrée « + », divisée par R3 '
          'et R4 : × 14/114. Entre le point T et la masse, on trouve RV1 + R2, en parallèle avec R10. Appelons l’ensemble '
          'R<sub>bas</sub>.'),
        calc(f'R_bas = (50 k + 10 k) ∥ 470 k = {virgule(bas / 1e3, 3)} kΩ',
             f'f = 1 / (2π·C·√(R_bas·R1)) = {virgule(note(bas), 3)} Hz          banc : {virgule(coup(5)["finale"], 4)} Hz'),
        h3('4. L’entretien'),
        p('Seul, ce T perd vite son énergie : α = 1 / (R1·C) = 66,7 /s. On n’entendrait qu’un « toc » de 35 ms. U3 y remédie. C’est '
          'un amplificateur inverseur, de gain g = (R9 ∥ RV2) / R8. Il renvoie une part de la sortie vers T, par R10, dans le sens '
          'qui <b>aide</b> le balancement. Le calcul donne :'),
        calc('α = 1 / (R1·C) − g / (2·R10·C)',
             f'RV2 à 50 % : g = (47 k ∥ 500 k) / 47 k = {virgule(g, 3)}',
             f'α = {virgule(perte, 3)} − {virgule(rendu, 3)} = {virgule(perte - rendu, 3)} /s          banc : {virgule(coup(0)["amortissement"], 3)} /s, à l’accent 0'),
        p('Le résultat est la petite différence de deux grands nombres : 1 % de plus sur g le change d’un tiers. C’est pourquoi '
          'le bouton RV2 est si sensible.'),
        p(f'À l’accent 5 V, le banc lit {virgule(coup(5)["amortissement"], 3)} /s à la sortie. Le T n’a pas changé : ce sont D5 et '
          'D6 (bloc 6) qui écrasent le début du coup, et le son semble baisser moins vite. Sans ces deux diodes, le banc lit '
          '1,91 /s.'),
        attention(f'Au-delà de {virgule(limite / 1e3, 3)} kΩ sur RV2, soit sous 26 % de sa course, U3 rend <b>plus</b> que la perte. '
                  'Le module se met à siffler tout seul, et le banc le refuse.'),

        h3('5. La chute de la note'),
        bloc((-1, -38.4, 67.7, -9.5), 'Le bloc 5. C4 se charge d’un coup, puis se vide lentement.',
             caches=[(-4, -11.6, 40, -8)]),
        p('L’impulsion charge C4 à travers D2, jusqu’à 3,2 V à l’accent maximal (solveur du mod). Q2 la recopie et fait conduire Q5. Q5 relie alors '
          'R11 et R24, 11 kΩ en tout, entre le point T et la masse. R<sub>bas</sub> tombe, et la note monte.'),
        calc(f'R_bas = {virgule(bas / 1e3, 3)} k ∥ 11 k = {virgule(par(bas, 11e3) / 1e3, 3)} kΩ          f = {virgule(note(par(bas, 11e3)), 3)} Hz',
             'C4 se vide par R13, R25 et Q3 : τ = 220 nF × 110 kΩ = 24 ms'),
        p('Au bout de 25 ms environ, Q5 conduit de moins en moins : la note redescend, et rejoint 46 Hz vers 150 ms. Un coup '
          'faible charge moins C4 : la note tombe plus tôt.'),
        figures(courbe([('', ms(coup(5)['courbe'], 150))], 'temps (ms)', 'sortie (V)', 'Le coup, accent 5 V', x=(0, 150), y=(-3, 3)),
                courbe([(f'accent {NOM_V[a]}', ms(coup(a)['notes'], 150)) for a in (5, 2.5, 1.25)], 'temps (ms)', 'note (Hz)',
                       'La note descend', x=(0, 150), y=(0, 200)),
                legende='Mesuré au banc. La première période est comptée depuis le coup : elle est incomplète, d’où 187 Hz. La vraie note de '
                        'départ est la suivante, 112 Hz.'),
        p('Une tension positive sur J4 relève la base de Q3, qui retient C4 plus haut : Q5 conduit plus longtemps et la note '
          'reste en haut. RV5 dose cet effet : entier à 0 %, nul à 100 %.'),
        table(['Hauteur (J4), RV5 à 0 %, accent 5 V', '0 V', '1,25 V', '2,5 V', '5 V'],
              [['Note finale'] + [hz(rv5[h]['finale']) for h in (0, 1.25, 2.5, 5)]]),
        p('<b>Ce n’est pas du 1 V/octave</b> : l’entrée choisit entre « la note tombe » et « la note reste ». N’y reliez pas le '
          'clavier pour jouer une mélodie. Pour accorder la caisse, tournez RV1.'),
        h3('6. La sortie'),
        bloc((46, 9.2, 83.6, 35.4), 'Le bloc 6 : un passe-bas, puis un ampli dont les diodes arrondissent les crêtes.', 110, 85),
        p('R23 et C6 retirent le claquement de l’impulsion : passe-bas à 1 / (2π × 50 kΩ × 15 nF) = 212 Hz. U4 amplifie ensuite, '
          'avec un gain de 1 + RV7/R21, soit 4,0 à 100 %. Le courant y est si faible que D5 ou D6 conduit dès 0,45 V '
          'environ aux bornes de RV7. La sortie vaut alors l’entrée plus 0,45 V : le gain redescend vers 1.'),
        table(['RV7', '0 %', '50 %', '100 %'],
              [['Crête, accent 0'] + [v2(rv7(x, 0)['crete']) for x in (0, .5, 1)],
               ['Crête, accent 2,5 V'] + [v2(rv7(x, 2.5)['crete']) for x in (0, .5, 1)]], 'etroit'),
        p(f'Les petits coups sont donc multipliés par 4, les grands beaucoup moins : le son est plus dense, et ses crêtes '
          'arrondies ajoutent des harmoniques. Sur un petit haut-parleur, ce sont elles qu’on entend.'),
        table(['Autres pièces', 'Rôle'], [
            ('R22, R17', 'ramènent à 0 V la porte sans cordon et la base de Q1 entre deux coups'),
            ('R12, R20, R16', 'limitent le courant des bases de Q4, Q3 et Q5'),
            ('C5, D3, R14', 'envoient au point T un peu du front de C4 : une attaque plus nette'),
            ('C7', 'adoucit U4 dans l’aigu, à partir de 480 Hz environ quand RV7 est à 100 %'),
            ('R19', 'protège la sortie contre un court-circuit'),
        ]),
        pourquoi('Trois diodes discrètes',
                 '<b>D8 est indispensable.</b> À la mise sous tension, le point T plonge vers −10 V et entraîne la base de Q5. D8 '
                 'l’arrête vers −0,7 V. Sans elle, la jonction base-émetteur de Q5 passe à l’envers, au-delà des 6 V qu’elle supporte : '
                 'le banc grille Q5 et refuse le module. <b>D4 et D7 sont une précaution</b> : si J3 ou J4 devient négatif, '
                 'avec un VCO lent par exemple, elles prennent une part du courant à la place de Q4 et Q3. Le banc accepte le module '
                 'sans elles.'),

        h2('Construire la grosse caisse'),
        p('Cinquante-huit pièces d’un coup, c’est la panne assurée. Avancez bloc par bloc, et écoutez à chaque étape. Le générateur '
          'd’essai d’un jack neuf est un sinus de 440 Hz : il frapperait 440 fois par seconde. Utilisez plutôt une <b>Source '
          'impulsionnelle</b> de la palette. C’est un instrument de l’éditeur : le banc et la carte l’ignorent, et elle ne coûte '
          'aucune pièce.'),
        *etapes(
            '<b>Le résonateur (3), sans U3.</b> Posez U1, C1, C2, R1, RV1, R2, R3 et R4. Mettez une source impulsionnelle entre '
            'l’entrée de R3 et la masse : <b>Niveau haut</b> 40 V, <b>Largeur d’impulsion</b> 0,2 ms (<code>200u</code>), <b>Période</b> 2 s, '
            '<b>Retard</b> 1 s. Ces 40 V remplacent les blocs qui manquent encore ; R3 et R4 les divisent par 8. Posez une sonde (<b>P</b>) sur la sortie de '
            'U1, puis <b>Écouter</b> : un « toc » sec, qui dure moins de 50 ms.',
            '<b>L’entretien (4).</b> Ajoutez U3, R8, R9, RV2 et R10. Le même coup donne maintenant une note de 46 Hz qui dure plus '
            'd’une seconde. Si elle ne s’éteint jamais, montez RV2.',
            '<b>La sortie (6).</b> Ajoutez R23, C6, U4, R21, RV7, C7, D5, D6, R19 et J1. D5 et D6 sont tête-bêche.',
            '<b>Le déclenchement et l’accent (1 et 2).</b> Déplacez la source sur la pointe de J2 : niveau haut 5 V, largeur 0,1 s, '
            'période 2 s. Sur J2, mettez <b>Amplitude</b> à 0 ; sur J3, <b>Amplitude</b> à 0 et <b>Tension continue</b> à 5 V. Le coup '
            's’entend, mais il est encore faible : 0,5 V.',
            '<b>Vérifiez l’impulsion.</b> À 0,5 ms par division, l’oscilloscope passe au ralenti. Le temps de la mesure, mettez donc la source à '
            '5 ms de période, 2 ms de largeur et 0 de retard. Une sonde à l’émetteur de Q1 montre une impulsion de 0,2 ms et de 4,5 V. Remettez '
            'ensuite 2 s, 0,1 s et 1 s.',
            '<b>La chute de la note (5).</b> Ajoutez le reste, puis J4 avec <b>Amplitude</b> à 0. Le coup est cinq fois plus fort et sa note tombe. C4 prend '
            'du courant : l’impulsion de Q1 baisse à 3,8 V, c’est normal.',
            'Enregistrez, puis passez au banc. Il lui faut une dizaine de secondes : il mesure douze coups.'),
        astuce('L’écoute commence par un « poc » : c’est la mise sous tension du circuit. Le retard d’une seconde le sépare du premier vrai coup. Il n’est pas dans la fiche du banc : '
               'le banc attend que la carte se pose avant de frapper.'),
        h3('La fiche de mesures'),
        image('fiche-grosse-caisse', 'La fiche de la grosse caisse. À droite, la note pour trois tensions de hauteur, de 0 V (bleu) à 5 V '
              '(rouge).', 'ecran'),
        table(['Ligne', 'Ce qu’elle veut dire', 'Tambour', 'Grosse caisse'], [
            ('Note', 'fréquence à la fin du coup le plus fort', hz(COUP['finale']), hz(coup(5)['finale'])),
            ('Note de départ', 'fréquence de sa première période, comptée depuis le coup', hz(COUP['depart']), hz(coup(5)['depart'])),
            ('Durée', 'temps pour perdre 20 dB : il reste un dixième de la crête', s2(COUP['duree']), s2(coup(5)['duree'])),
            ('Amplitude', 'crête du coup le plus fort', '±' + v2(COUP['crete']), '±' + v2(coup(5)['crete'])),
            ('Accent', 'crête à 0 V et à 5 V de commande', 'aucune', f'{v2(coup(0)["crete"])} … {v2(coup(5)["crete"])}'),
            ('Entrée hauteur', 'note finale aux deux bouts de l’entrée', 'aucune', f'{hz(coup(5)["finale"])} … {hz(coup(5, 5)["finale"])}'),
            ('Composante cont.', 'tension au repos, proche de 0 V', f'{pt(TOM["repos"])} mV', f'{pt(CAISSE["repos"])} mV'),
        ]),
        h3('Les quatre boutons'),
        p('Mesuré au banc, un bouton tourné à la fois, accent de 5 V.'),
        table(['RV1, l’accord'] + [f'{round(x * 100)} %' for x in (0, .25, .5, .75, 1)],
              [['Note finale'] + [hz(rv1(x)['finale']) for x in (0, .25, .5, .75, 1)]]),
        table(['RV2, la durée', '0 %', '30 %', '40 %', '45 %', '50 %', '60 %', '75 %', '100 %'],
              [['−20 dB', 'refusé : siffle', 'refusé : trop long'] + [s2((rv2(x) if x != .5 else coup(5))['duree'])
                                                                    for x in (.4, .45, .5, .6, .75, 1)]]),
        p(f'RV7 agit aussi sur la durée : {s2(rv7(0, 5)["duree"])} à 0 %, {s2(rv7(.5, 5)["duree"])} à 50 %, {s2(rv7(1, 5)["duree"])} à 100 %.'),
        p('Pour un « boum » long, restez entre 40 et 50 % ; pour un coup sec, montez vers 75 %. Dans le rack, tourner un bouton '
          'relance le banc : comptez une dizaine de secondes avant d’entendre le nouveau son. L’ancien joue en attendant.'),
    ]


def jouer():
    return [
        h2('Jouer la percussion'),
        p('Le rack rejoue les coups mesurés au banc. Entre deux accents mesurés, il mélange les deux coups voisins.'),
        ul('Un coup part quand la porte <b>passe</b> au-dessus de 2,5 V. Tenir la porte n’y change rien.',
           'L’accent et la hauteur sont lus <b>à cet instant</b>, et ne comptent plus jusqu’au coup suivant.',
           'Un nouveau coup efface le précédent en 5 ms.',
           'Sans cordon, la hauteur et la commande ont leur bouton. Celui de la commande est l’accent : <b>à 0 V, le coup est '
           'presque inaudible</b>. La porte a son poussoir : maintenez-y le clic pour essayer un coup sans clavier.'),
        h3('Au clavier'),
        figure(facade('tambour'), 'Le tambour au clavier : deux cordons.'),
        ul(*cordons('tambour')),
        p('Toutes les touches donnent le même son. Lâchez une touche avant d’appuyer sur la suivante : si la première est encore '
          'tenue, la porte reste ouverte et rien ne frappe.'),
        h3('Une boîte à rythmes en trois modules'),
        p('Un <b>oscillateur simple</b> très lent donne les coups : son carré sert de porte. Un <b>VCO lent</b> (chapitre 10) donne '
          'l’accent : son triangle fait un temps fort tous les quatre coups environ.'),
        figure(facade('boite-a-rythmes'), 'La boîte à rythmes. Le bouton de hauteur du VCO est à −1 V. Les quatre boutons de la '
               'grosse caisse ne sont pas dessinés.'),
        ul(*cordons('boite-a-rythmes')),
        calc('oscillateur simple, R3 = 100 kΩ et C1 = 2,2 µF : T = 2·R3·C1·ln 3 = 0,483 s, soit 124 coups/minute',
             f'VCO lent à −1 V : {virgule(next(n["hz"] for n in variante("vco-lent", C1=1e-6)["notes"] if n["v"] == -1), 3)} Hz, '
             'soit un tour en 1,95 s : quatre coups, à très peu près'),
        figures(courbe([('', suivi('boite-a-rythmes'))], 'temps (s)', 'crête (V)', 'Boîte à rythmes, à la sortie du rack', largeur=178,
                       hauteur=44, y=(0, 3), x=(0, 4)),
                legende='Un coup fort, puis trois coups très faibles : le triangle est alors près de 0 V ou négatif.'),
        image('rack-percussion', 'La même façade en jeu. Les quatre boutons du circuit sont en haut du module.'),
        p('Les deux oscillateurs ne sont pas synchronisés : le temps fort glisse lentement d’un coup à l’autre. Pour qu’il tienne plus '
          'longtemps, ajustez le bouton de hauteur du VCO, <kbd>Maj</kbd> enfoncée.'),
        h3('Avec le séquenceur'),
        p('Le séquenceur du chapitre 9 porte déjà une horloge, sur le conducteur 8 du bus. Un rack n’a qu’une prise SORTIE et le mod n’a '
          'pas de mélangeur : la percussion va donc dans un <b>second rack</b>, avec son haut-parleur. Vous entendez '
          'alors la mélodie et la caisse ensemble. Posez-le <b>sur</b> le câble de bus du plan, en (4 ; 0) : il lit le bus par-dessous. '
          'Derrière lui, ajoutez un câble de cuivre sur celui de (4 ; −1). Cet emplacement est déduit du code ; il n’a pas été construit en '
          'jeu.'),
        figure(facade('caisse-sequencee'), 'Le second rack : la porte A frappe, l’accent est réglé au bouton, à 5 V.'),
        ul(*cordons('caisse-sequencee')),
        figures(courbe([('', suivi('caisse-sequencee', 0, 2))], 'temps (s)', 'crête (V)', 'Un coup à chaque pas', largeur=178, hauteur=42,
                       y=(0, 3), x=(0, 2)),
                legende='Un pas dure 0,25 s, bien moins que le coup : chacun efface la fin du précédent.'),
        p('Pour un rythme moins serré, changez le sélecteur de la porte A. Les bascules du compteur sont sur les conducteurs 4 (Q0), 2 '
          '(Q1), 3 (Q2) et 5 (Q3). Chacune passe à 1 <b>une seule fois</b> par tour de huit pas : la caisse frappe alors toutes les '
          'deux secondes, au pas 2, 3, 4 ou 5. Il faut RUN à 1 : à l’arrêt, seul le conducteur 8 bat. Ces réglages sont '
          'déduits du chapitre 9 ; ils n’ont pas été joués.'),
        h2('Ce que le rack ne reproduit pas'),
        ul('<b>Deux coups rapprochés.</b> Sur la vraie carte, le second s’ajoute au reste du premier, plus fort ou plus faible selon '
           'l’instant. <b>Écouter</b> le montre dans l’éditeur. Au rack, chaque coup repart de zéro, toujours pareil.',
           '<b>Le front descendant.</b> Le banc garde la porte ouverte. Un circuit qui sonnerait aussi quand la porte se ferme ne '
           'le ferait pas au rack.',
           '<b>La fin du son.</b> Le banc écoute 1 s au plus. Il prolonge ensuite la dernière période en l’affaiblissant.',
           '<b>Une hauteur qui bouge pendant le coup</b> : elle est ignorée.'),
        h2('En cas de refus au banc'),
        pannes(
            ('Le son ne s’éteint pas tant que la porte est ouverte : il en reste %1$s sur %2$s. Déclenchez-le à travers un condensateur, '
             'ou amortissez la résonance',
             'Après 1 s, le son baisse de moins de 3 dB par seconde. RV2 trop bas (grosse caisse), ou un oscillateur commandé par la '
             'porte.', 'Montez RV2 à 40 % ou plus.'),
            ('Le module oscille tout seul alors qu’il devrait se taire : réduisez sa réaction',
             'U3 rend plus que la perte : RV2 sous 26 %, ou une erreur sur R8, R9 ou R10.', 'Montez RV2, vérifiez R8, R9 et R10.'),
            ('Le coup le plus fort n’atteint que %1$s crête : il en faut %2$s. Amplifiez la sortie',
             'Le coup reste sous 100 mV : C3 trop petit ou mal relié, D1 ou D9 à l’envers.',
             'Suivez l’impulsion à la sonde, bloc par bloc.'),
            ('Aucun module n’a ces jacks (entrées : %1$s ; sortie : %2$s). Changez le signal d’un jack',
             'La porte manque, ou la sortie n’est pas <b>audio</b>. Avec une sortie <b>commande</b>, le banc cherche une enveloppe.',
             'Reprenez le tableau des quatre jacks.'),
            ('Deux entrées pour le même signal (%1$s) : changez ou retirez un des jacks %2$s',
             'J3 et J4 ont le même Signal.', 'J3 : Commande. J4 : Hauteur.'),
        ),
        symptomes(
            ('Accepté, mais rien ne s’entend au rack', 'accent à 0 V : aucun cordon sur la commande et bouton en bas', 'montez le bouton '
             'de commande vers 5 V'),
            ('Un seul coup, puis plus rien', 'la porte ne se referme jamais', 'il faut un front montant par coup : relâchez la touche, ou prenez '
             'un signal carré'),
            ('La note ne descend pas', 'D2 à l’envers, Q5 ou Q2 mal reliés, ou hauteur positive (sauf si RV5 est à 100 %)', 'bouton de hauteur à 0 V, '
             'puis vérifiez le bloc 5'),
            ('Un « toc » au lieu d’un « boum »', 'RV2 à 100 %, ou U3 non relié', 'RV2 à 50 %, vérifiez R10'),
        ),
    ]


def chapitre():
    return [
        h1(11, 'La percussion'),
        p('Un tambour n’a pas besoin d’enveloppe : on le frappe, il sonne, il s’éteint seul. Le module <b>percussion</b> fait de même. '
          'Une porte lui donne le coup, et il sort directement un son. Il remplace à lui seul un VCO, un VCF, un VCA et une '
          'enveloppe.'),
        p('Le banc le reconnaît à ses jacks : une entrée <b>porte</b>, une sortie <b>audio</b>. Il accepte en plus une <b>commande</b>, '
          'qui règle la force du coup, et une <b>hauteur</b>. Ce chapitre construit deux modules : un tambour très simple, puis une '
          'grosse caisse complète.'),
        *tambour(), *grosse_caisse(), *jouer(),
    ]
