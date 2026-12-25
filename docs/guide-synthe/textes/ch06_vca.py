"""Chapitre 6 : l'amplificateur commandé (VCA)."""
import math

from blocs import *
from schemas import MESURES, composants, courbe, figures, schema, si, variante, virgule


def gain_a(mesures, volts):
    return next(x['gain'] for x in mesures['points'] if abs(x['v'] - volts) < 1e-6)


def db(x):
    t = virgule(20 * math.log10(x), 2)
    return ('+' if x > 1 else '') + t + ' dB'


def lignes_r7():
    rangs = []
    for r in (1e4, 2.7e4, 4.7e4):
        g = gain_a(variante('vca', R7=r), 5)
        rangs.append((si(r, 'Ω') + (' (montage)' if r == 2.7e4 else ''), virgule(g), db(g),
                      f'{virgule(5 * g, 2)} V'))
    return rangs


def chapitre():
    m = MESURES['vca']
    return [
        h1(6, 'L’amplificateur commandé (VCA)'),
        p('Le <b>VCA</b> (<i>Voltage Controlled Amplifier</i>, amplificateur commandé en tension) règle le volume '
          'avec une tension. Il multiplie :'),
        calc('sortie = entrée × gain(commande)'),
        p('Un oscillateur sonne sans arrêt. Branchez une enveloppe (chapitre 7) sur la commande du VCA : le son '
          's’ouvre quand vous appuyez sur une touche et se referme quand vous la lâchez. Vous entendez alors des '
          'notes séparées.'),
        table(['En bref', 'Valeur'], [
            ('Entrées', 'audio (±5 V) ; commande (0 à 5 V)'),
            ('Sortie', 'audio'),
            ('Gain', f'0 à 0 V ; {virgule(gain_a(m, 5))} à 5 V, loi linéaire'),
            ('Puissance', si(m['puissance_w'], 'W', 2)),
        ]),

        h2('Le schéma'),
        figure(schema('vca'), 'En haut le chemin du son, en bas la commande.'),
        composants('vca'),

        h2('Comment ça marche'),
        p('Le cœur est un OTA (chapitre 5) : son gain est proportionnel au courant I<sub>ABC</sub> qu’on injecte '
          'dans sa broche de commande. Il faut donc fabriquer un courant proportionnel à la tension de commande, '
          'et qui soit vraiment nul à 0 V.'),

        h3('La tension devient un courant : U1, Q1, D1, R1, R2'),
        figure(schema('vca', fenetre=(0, 0.5, 37, 16.5), surligne=('U1', 'Q1', 'R2')),
               'La source de courant commandée et son miroir.'),
        p('U1 reçoit la commande sur son entrée +. Il pilote la base de Q1 à travers R1 pour que l’émetteur, relié '
          'à l’entrée −, soit à la même tension. R2 (10 kΩ) voit donc exactement la tension de commande :'),
        calc('I<sub>E</sub> = V<sub>commande</sub> / R2 &nbsp; ; &nbsp; à 5 V : 5 / 10 000 = 500 µA',
             'collecteur de Q1 : 500 × 100/101 = 495 µA (transistor de gain β = 100)'),
        p('La chute base-émetteur de Q1 (environ 0,6 V) disparaît : l’AOP la compense. À 0 V, il n’y a plus de '
          'courant. D1 protège Q1 : si U1 part en butée basse, elle empêche la base de descendre vers −12 V.'),

        h3('Le miroir de courant : Q2, Q3, R3'),
        p('Q1 <b>absorbe</b> un courant, or l’OTA doit en <b>recevoir</b> un. Le <b>miroir de courant</b> fait la '
          'conversion. Q2, un PNP dont la base est reliée au collecteur, conduit le courant de Q1. Q3 a la même '
          'tension base-émetteur, donc le même courant, qu’il envoie vers l’OTA.'),
        calc('I<sub>ABC</sub> = 495 µA / (1 + 2/β) = 495 / 1,02 = 485 µA à 5 V',
             '(les deux courants de base sont pris sur le courant de Q1)'),
        p('R3 (12 kΩ) limite ce courant à 1,9 mA dans le pire cas, par exemple si R2 est trop petite ; l’OTA n’en '
          'accepte pas plus de 2 mA.'),
        pourquoi('Pas une simple résistance vers la broche de commande',
                 'La broche IABC se trouve vers −10,7 V. Une résistance reliée à une commande de 0 à 5 V y ferait '
                 'encore passer du courant à 0 V : l’ampli ne se tairait jamais. Une source de courant, elle, '
                 's’éteint vraiment.'),

        h3('Le pont d’entrée et l’OTA : R4, R5, R6, U2'),
        figure(schema('vca', fenetre=(17, -13.5, 58, -2), surligne=('R4', 'R5', 'R7')),
               'Le chemin du son.'),
        p('Comme dans le filtre, un pont réduit le signal avant l’OTA : R4 = 56 kΩ et R5 = 220 Ω. R6 met la même '
          'résistance sur l’entrée −, pour équilibrer les deux entrées. Le 1 kΩ du jack s’ajoute à R4. Les entrées '
          'de l’OTA consomment aussi un courant : à 485 µA, on voit 26,7 kΩ entre elles. Par symétrie, cela revient '
          'à 13,3 kΩ en parallèle avec R5, et autant avec R6.'),
        calc('R5 chargée = 220 Ω // 13,3 kΩ = 216,4 Ω',
             'k = 216,4 / (56 000 + 1 000 + 216,4) = 1 / 264',
             '5 V à l’entrée donnent 18,9 mV sur l’OTA',
             'g<sub>m</sub> = I<sub>ABC</sub> / (2 V<sub>T</sub>) = 485 µA / 51,7 mV = 9,39 mS'),

        h3('Le courant redevient une tension : R7 et U3'),
        p('La sortie de l’OTA est un courant. R7 (27 kΩ), reliée à la masse, le change en tension. U3, monté en '
          'suiveur, fournit cette tension au jack sans charger R7. La résistance de sortie de l’OTA, 1,6 kV / '
          'I<sub>ABC</sub> = 3,3 MΩ, se place en parallèle avec R7.'),
        calc('R<sub>L</sub> = 27 kΩ // 3,3 MΩ = 26,8 kΩ',
             'gain = k × g<sub>m</sub> × R<sub>L</sub>',
             'gain = (1 / 264) × 9,39 mS × 26,8 kΩ = 0,951 à 5 V',
             f'mesure du banc : {virgule(gain_a(m, 5))} ({db(gain_a(m, 5))})'),

        h2('Ce que le banc mesure'),
        figures(courbe([('', [(x['v'], x['gain']) for x in m['points']])], 'Commande (V)', 'Gain',
                       titre='Gain du VCA', largeur=178, hauteur=52, points=True, x=(0, 5), y=(0, 1)),
                legende='Une droite : le gain est proportionnel à la tension de commande (loi linéaire).'),
        h3('La fuite à 0 V'),
        p('Commande à 0 V, un tout petit signal traverse encore : le gain vaut '
          f'{virgule(m["fuite"], 2)}, soit {virgule(20 * math.log10(m["fuite"]), 3)} dB. Il vient des fuites des '
          'jonctions et de la carte, environ 90 nA face à 485 µA. On ne l’entend pas.'),
        h3('Le saut de repos'),
        p('La sortie au repos, sans son, bouge un peu quand la commande change : de −0,06 à +0,35 mV, soit 0,4 mV '
          'd’écart. Un grand saut s’entendrait comme un « clac » à chaque note. Ici, il est inaudible.'),
        h3('La distorsion'),
        p(f'Le banc mesure {virgule(100 * m["distorsion"], 3)} % de distorsion, presque toute en harmonique 3. Elle '
          'vient de la courbe en tanh de la paire d’entrée de l’OTA. Pour un petit argument, tanh(x) ≈ x − x³/3. '
          'Avec un sinus d’amplitude X, le terme en x³ crée un harmonique 3 d’environ X²/12 fois le fondamental :'),
        calc('X = 18,9 mV / (2 × 25,85 mV) = 0,366',
             'h<sub>3</sub> / h<sub>1</sub> ≈ 0,366² / 12 = 1,1 %'),
        pourquoi('Ne pas diviser davantage à l’entrée',
                 'La distorsion varie comme le carré de la tension d’entrée de l’OTA : deux fois moins de signal '
                 'donne quatre fois moins de distorsion. Mais il faudrait alors une R7 plus grande pour retrouver le '
                 'même gain. Le montage garde environ 19 mV, avec 1 % de distorsion, qui s’entend peu.'),

        h2('Construire le VCA'),
        p('Sur une feuille vide en technologie Audio, cliquez sur « Montages d’exemple… », choisissez « VCA », puis '
          '«\u00a0Dessiner sur la feuille\u00a0». À la main, avancez dans cet ordre :'),
        *etapes('Placez les trois jacks : une entrée audio, une entrée <b>commande</b>, une sortie audio.',
                'Dessinez la source de courant : U1, R1, D1, Q1, R2.',
                'Ajoutez le miroir Q2, Q3 et la résistance R3 vers la broche de commande de l’OTA.',
                'Terminez par le son : R4, R5, R6, U2, R7, U3. Passez le plan au banc (chapitre 1).'),

        h2('La fiche de mesures'),
        image('fiche-vca', 'La fiche du VCA. Le gain y est en dB : la droite du graphique précédent devient une courbe.', 'ecran'),
        table(['Ligne', 'Ce qu’elle dit', 'Attendu'], [
            ('Loi', 'comment le gain suit la commande : linéaire ou exponentielle', 'linéaire'),
            ('Gain max.', 'le plus grand gain trouvé, à 1 kHz', '−0,4 dB'),
            ('Fuite', 'gain à 0 V', '−74,9 dB'),
            ('Distorsion', 'harmoniques ajoutés à un sinus de 5 V', '1,1 %'),
            ('Saut de repos', 'écart de la sortie au repos sur toute la commande', '406 µV'),
            ('Puissance', 'prise aux rails ±12 V', si(m['puissance_w'], 'W', 4)),
        ]),

        h2('Régler le gain : R7'),
        p('R7 fixe le gain à 5 V, sans rien changer d’autre : la distorsion et la loi restent les mêmes.'),
        table(['R7', 'Gain à 5 V', 'En dB', 'Sortie pour 5 V à l’entrée'], lignes_r7()),
        p('Gardez 27 kΩ pour une sortie au niveau de l’entrée. Avec 47 kΩ, le VCA amplifie : utile après le filtre '
          'résonant, qui sort plus faible.'),
        p('Sans cordon sur l’entrée commande, le bouton du module la règle de 0 à 5 V. Il sert alors de bouton de '
          'volume.'),

        h2('En cas de refus au banc'),
        p('Un VCA doit gagner au moins 20 dB entre ses réglages, à toutes les fréquences. S’il filtre au lieu '
          'd’amplifier, le banc le juge comme un filtre.'),
        pannes(
            ('La commande ne change rien (%1$s dB, %2$s octave) : vérifiez qu’elle agit sur un composant',
             'la commande n’atteint pas Q1', 'suivez JC, l’entrée + de U1, puis R1'),
            ('Commande trop faible : %1$s dB de gain (ampli : %2$s) ou %3$s octave de coupure (filtre : %4$s)',
             'l’OTA reçoit du courant même à 0 V', 'sa broche de commande ne doit être reliée qu’à Q3, à travers R3'),
            ('Rien ne sort (%1$s dB au plus) : vérifiez le chemin de l’entrée audio à la sortie',
             'chemin du son coupé, ou aucun courant vers l’OTA', 'vérifiez R4, U2, R7, U3, puis R2, Q1, Q3 et R3'),
            ('%3$s grille : %1$s, pour %2$s au plus. Limitez sa tension ou son courant',
             'D1 absente ou à l’envers : Q1 reçoit plus de 6 V en inverse', 'posez D1, anode à la masse'),
            ('Aucun module n’a ces jacks (entrées : %1$s ; sortie : %2$s). Changez le signal d’un jack',
             'signal d’un jack mal choisi', 'entrées audio et commande, sortie audio'),
        ),
        symptomes(
            ('Module accepté, mais gain max. vers +5 ou +11 dB',
             'retour de U1 coupé (+5 dB), ou base de Q2 non reliée à son collecteur (+11 dB)',
             'reliez l’entrée − de U1 à l’émetteur de Q1, et la base de Q2 à son collecteur'),
            ('Silence complet', 'pas de commande : aucun cordon et bouton à 0',
             'reliez une enveloppe, ou tournez le bouton de commande'),
            ('Silence avec une enveloppe reliée', 'la porte ne s’ouvre pas',
             'vérifiez le cordon de porte vers l’enveloppe (chapitre 7)'),
            ('Le son ne s’arrête jamais', 'bouton laissé au-dessus de 0, sans cordon', 'ramenez le bouton à 0 V'),
        ),
    ]
