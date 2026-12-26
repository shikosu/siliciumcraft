"""Chapitre 3 : le premier son, avec l'oscillateur simple."""
import math

import dessins
from blocs import *
from schemas import MESURES, composants, courbe, figures, periode, schema, si, variante, virgule
from facade import cordons, facade


def tension_c1(periode_ms, v_sat, n=512):
    """Tension de C1 calculée (modèle idéal) : des arcs d'exponentielle entre −Vsat/2 et +Vsat/2."""
    tau = periode_ms / 2 / math.log(3)
    points = []
    for k in range(n + 1):
        t = 2 * periode_ms * k / n
        u = t % periode_ms
        signe = 1 if u < periode_ms / 2 else -1
        u %= periode_ms / 2
        points.append((t, signe * (v_sat - 1.5 * v_sat * math.exp(-u / tau))))
    return points


def rang(valeur, unite, mesures, theorie):
    hz = mesures['notes'][0]['hz']
    return [si(valeur, unite), f'{virgule(theorie)} Hz', f'{virgule(hz)} Hz']


def formule(r3, c1):
    return 1 / (2 * r3 * c1 * math.log(3))


def chapitre():
    note = MESURES['relaxation']['notes'][0]
    onde = periode('relaxation')
    periode_ms = 1000 / note['hz']
    mesuree = courbe([('sortie au jack (mesurée)', onde), ('tension de C1 (calculée)', tension_c1(periode_ms, 10.54))],
                     'temps (ms)', 'tension (V)', largeur=178, hauteur=50, y=(-6.5, 6.5))

    lignes = []
    for r, c in zip((4.7e3, 1e4, 2.2e4, 4.7e4, 1e5, None), (1e-8, 2.2e-8, 4.7e-8, 1e-7, 1e-6, 1e-5)):
        gauche = rang(r, 'Ω', variante('relaxation', R3=r), formule(r, 1e-7)) if r else ['', '', '']
        droite = rang(c, 'F', variante('relaxation', C1=c) if c != 1e-7 else MESURES['relaxation'], formule(1e4, c))
        lignes.append(gauche + droite)

    pot = [[curseur, si(4700 + 1e5 * (1 - x), 'Ω'),
            f'{virgule(variante("relaxation-talon", R3=4700 + 1e5 * (1 - x))["notes"][0]["hz"])} Hz']
           for x, curseur in ((0, '0'), (0.5, '0,5'), (0.75, '0,75'), (1, '1'))]
    ultrason = variante('relaxation-pot-R3', piste=1e5, position=1)['notes'][0]

    return [
        h1(3, 'Premier son'),
        p('Vous allez construire votre premier module et l’entendre dans le monde : l’<b>oscillateur simple</b>. '
          'Un oscillateur est un circuit qui produit seul un signal répétitif. Celui-ci tient en huit composants : '
          'un <b>AOP audio (type TL072)</b>, cinq résistances, un condensateur et un jack. Il donne un signal carré '
          f'de {virgule(note["hz"])} Hz, un son net et un peu nasillard, un peu au-dessus du la (440 Hz). Il n’a pas d’entrée '
          f'et prend {virgule(MESURES["relaxation"]["puissance_w"], 2)} W sur les rails ±12 V.'),
        image('premier-son', 'L’installation terminée : alimentation, rack et haut-parleur.', 'ecran'),
        h2('Le schéma'),
        figure(schema('relaxation', largeur_mm=140, hauteur_max_mm=78), 'Le montage d’exemple « Oscillateur simple », tel que le mod le dessine.'),
        composants('relaxation'),
        p('VCC vaut +12 V et VEE vaut −12 V : la technologie <b>Audio</b> fournit les deux (chapitre 1). '
          'La sortie de l’AOP ne peut pas atteindre ces tensions : ici, elle s’arrête à environ 1,5 V des rails. '
          'Cette limite est la <b>saturation</b>, notée ±Vsat, soit environ ±10,5 V.'),

        h2('Comment ça marche'),
        h3('R1 et R2 : un comparateur à hystérésis'),
        p('La sortie de U1 revient sur l’entrée + par le pont R1-R2. C’est une <b>réaction positive</b> : la sortie '
          'ne peut rester qu’à +Vsat ou à −Vsat. L’AOP sert donc de comparateur. La tension de l’entrée + est le '
          '<b>seuil</b> ; elle suit la sortie :'),
        calc('V+ = Vs × R2 / (R1 + R2) = Vs × 100 / 200 = Vs / 2',
             'sortie à +Vsat  →  seuil = +Vsat / 2 ≈ +5,3 V',
             'sortie à −Vsat  →  seuil = −Vsat / 2 ≈ −5,3 V'),
        p('Il y a deux seuils différents selon l’état de la sortie : c’est l’<b>hystérésis</b>. La sortie bascule '
          'quand l’entrée − dépasse le seuil du moment.'),
        h3('R3 et C1 : le temps'),
        p('L’entrée − lit la tension de C1, que R3 charge depuis la sortie. Suivez un cycle :'),
        ul('La sortie est à +Vsat. C1 se charge vers +Vsat à travers R3.',
           'Quand la tension de C1 atteint +Vsat/2, l’entrée − dépasse l’entrée + : la sortie passe à −Vsat.',
           'Le seuil devient −Vsat/2. C1 se décharge vers −Vsat, atteint ce seuil, et la sortie repasse à +Vsat.'),
        figures(mesuree, legende='Deux périodes. Sortie : mesure du banc. Tension de C1 : calcul avec un AOP parfait '
                                 'et Vsat = 10,54 V. La pointe de C1 et le front de la sortie coïncident.'),
        h3('La période'),
        p('Une résistance qui charge un condensateur vers une tension finale <i>E</i>, depuis une tension de départ '
          '<i>V</i><sub>0</sub>, suit cette loi :'),
        calc('vC(t) = E − (E − V0) · e^(−t / RC)'),
        p('Pendant la demi-période haute : E = +Vsat, V<sub>0</sub> = −Vsat/2, et la charge s’arrête à +Vsat/2.'),
        calc('Vsat/2 = Vsat − (Vsat + Vsat/2) · e^(−t / R3·C1)',
             '(3/2)·Vsat · e^(−t / R3·C1) = (1/2)·Vsat',
             'e^(−t / R3·C1) = 1/3     →     t = R3·C1 · ln 3',
             'T = 2 · t = 2 · R3 · C1 · ln 3'),
        p('Vsat disparaît du résultat : la note ne dépend pas de la tension d’alimentation, tant que la saturation '
          'est la même des deux côtés. Avec les valeurs du montage :'),
        calc('R3 · C1 = 10 kΩ × 100 nF = 1 ms',
             f'T = 2 × 1 ms × 1,0986 = 2,197 ms      f = 1/T = {virgule(formule(1e4, 1e-7))} Hz',
             f'mesure du banc : {virgule(note["hz"], 4)} Hz   (écart −0,2 %)'),
        p('L’écart vient de l’AOP réel. Sa résistance de sortie (125 Ω) et son temps de bascule (environ 1 µs) allongent '
          'la période, surtout si R3 est petite ou la note haute. Avec une grande R3, l’écart change de signe : l’AOP '
          'bascule une vingtaine de millivolts avant le seuil.'),
        h3('R4 et R5 : ramener la sortie à ±5 V'),
        p('La sortie de l’AOP vaut environ ±10,5 V. Un signal audio du rack vaut ±5 V. Le pont R4-R5 divise donc '
          'par deux. Le module suivant charge ce pont avec 100 kΩ, la résistance d’une entrée de jack :'),
        calc('R5 ∥ 100 kΩ = 10 × 100 / 110 = 9,09 kΩ',
             'Vjack = Vs × 9,09 / (10 + 9,09) = Vs × 0,476',
             f'10,54 V × 0,476 = 5,02 V     (crête mesurée : {virgule(note["crete"])} V)'),
        p('Vu du module suivant, la <b>résistance de source</b> vaut R4 ∥ R5, soit 5 kΩ. Elle est petite devant '
          '100 kΩ : le signal perd 5 % seulement. R4 protège aussi l’AOP : même si la sortie du jack est reliée à la '
          'masse, le courant reste proche de 1 mA.'),

        h2('Dessiner le circuit'),
        p('Les gestes de l’éditeur (poser, tourner, tirer un fil, saisir une valeur) sont au chapitre 1. Ouvrez '
          'un <b>Établi électronique</b>, choisissez la technologie <b>Audio</b>. Deux chemins s’offrent à vous.'),
        p('<b>Le plus court</b> : sur la feuille vide, cliquez « Montages d’exemple… », choisissez '
          '« Oscillateur simple », puis « Dessiner sur la feuille ». Le montage arrive avec une sonde sur sa sortie.'),
        p('<b>À la main</b>, pour comprendre. Le simulateur tourne en direct :'),
        *etapes(
            'Posez U1, un symbole <b>VCC</b> au-dessus, un symbole <b>VEE</b> au-dessous.',
            'Posez R1 (100 kΩ) de la sortie vers l’entrée +, puis R2 (100 kΩ) de l’entrée + vers la <b>Masse</b>.',
            'Posez R3 (10 kΩ) de la sortie vers l’entrée −, puis C1 (100 nF) de l’entrée − vers la masse.',
            'Posez une sonde (touche <b>P</b>) sur la sortie de U1 et une autre sur C1. L’oscilloscope doit montrer '
            'un carré d’environ ±10,5 V et des arcs entre −5,3 et +5,3 V. Réglez l’affichage avec les boutons − '
            'et + et « auto ».',
            'Ajoutez R4 (10 kΩ) depuis la sortie, puis R5 (10 kΩ) vers la masse. Au point entre les deux, posez un '
            '<b>Jack</b> réglé sur « Sortie » et « Audio, ±5 V », son autre broche à la masse.',
            'Cliquez « Écouter » : le jeu calcule environ 3 s de son et les joue. Enregistrez avec <b>Ctrl+S</b>.'),

        h2('Passer au banc et lire la fiche'),
        p('Passez le plan au <b>Banc de test</b>, avec les composants dans votre inventaire (ils ne sont pas '
          'consommés). Le module accepté donne une <b>Fiche d’invention</b> et ouvre ses mesures. Un clic droit, '
          'fiche en main, les rouvre.'),
        images(('editeur-oscillateur', 'L’éditeur : la sonde 1 lit la sortie, un carré de ±5 V.'),
               ('fiche-oscillateur', 'La fiche de mesures.'), classe='ecrans'),
        table(['Ligne', 'Ce qu’elle veut dire', 'Attendu'], [
            ('Note', 'fréquence du signal', f'{virgule(note["hz"], 4)} Hz'),
            ('Plage', 'nombre d’octaves que la hauteur peut parcourir ; sans entrée de hauteur, la note est fixe',
             'fixe'),
            ('Amplitude', 'tension de crête, de part et d’autre de la moyenne', f'±{virgule(note["crete"])} V'),
            ('Composante cont.', 'valeur moyenne du signal ; près de 0 V, le carré est bien centré',
             f'{virgule(note["moyenne"] * 1000, 2)} mV'),
            ('Puissance', 'ce que le module prend aux rails ±12 V',
             f'{virgule(MESURES["relaxation"]["puissance_w"], 2)} W'),
        ]),
        p('Fabriquez ensuite la carte électronique de ce schéma, puis le <b>Module de rack</b> : dans la grille de '
          'fabrication, réunissez la carte assemblée, la fiche du même schéma et une façade (lingot de fer ou '
          'd’aluminium). La fiche reste dans la grille. Le détail est au chapitre 1 ; les pièces, au chapitre 2.'),

        h2('Construire dans le monde'),
        p('Il vous faut le module, et les blocs ci-dessous, du charbon et un <b>Câble audio</b>.'),
        dessins.tableau_blocs('premier-son'),
        p('Le plan est vu de dessus, le nord en haut. Les coordonnées s’écrivent (x ; z), comme dans le guide des '
          'usines. Posez chaque machine en vous tenant du côté indiqué par son triangle noir : sa façade se tourne '
          'vers vous.'),
        *plans('premier-son', {1: 'Plan de l’installation, au sol'}, 60),
        *etapes(
            '<b>Générateur à combustion</b> en (0 ; 0), façade au sud. Sa prise est au dos, au nord. Ouvrez-le '
            '(clic droit) et mettez du charbon. Il est en 12 V à la pose : gardez cette tension. Accroupi, un clic droit '
            'la change.',
            '<b>Disjoncteur</b> en (1 ; −1), façade à l’ouest : posez-le en regardant vers l’est. Ses bornes sont devant et '
            'derrière. Il est posé fermé et réglé sur 16 A : gardez ce calibre.',
            '<b>Câbles de cuivre</b> en (0 ; −1), (2 ; −1) et (3 ; −1). Le câble en (0 ; −1) relie le générateur au '
            'disjoncteur : deux appareils accolés ne se relient pas.',
            '<b>Rack de synthé</b> en (3 ; 0), façade au sud. L’alimentation entre par l’arrière, donc par le câble '
            'en (3 ; −1).',
            '<b>Haut-parleur</b> en (4 ; 0), façade au sud.',
            'Câble audio en main, clic droit sur le rack, puis sur le haut-parleur. Le jeu répond « Haut-parleur '
            'relié au rack ». La portée est de 16 blocs ; le câble ne s’use pas.',
            'Module en main, clic droit sur le premier emplacement libre du rack, à gauche.',
            'Clic droit sur le rack pour ouvrir sa façade. Tirez un cordon, à la souris, de la prise de sortie du '
            'module (en bas) à la prise <b>SORTIE</b> du rack.'),
        attention('<b>Sans ce cordon, le rack reste muet.</b> La façade affiche alors « Rien n’est branché à la '
                  'sortie ». C’est l’oubli le plus courant.'),
        figure(facade('premier'), 'La façade attendue : ' + cordons('premier')[0] + '.'),
        image('rack-premier-son', 'La façade du rack en jeu, le module en place.', 'ecran'),
        p('Le son sort aussitôt. Le bouton de volume de la façade est à mi-course sur un rack neuf. Le volume « Blocs '
          'musicaux » du jeu agit aussi, et le son porte à 24 blocs.'),
        p('Vérifiez votre installation. En jeu, générateur en 12 V, le rack reçoit <b>11,996 V</b> et prend '
          '<b>84,9 mA</b>, soit <b>1,018 W</b>. C’est ce que prévoit la loi du chapitre 1 :'),
        calc(f'P réseau = 0,96 W + P modules / 0,9 = 0,96 + {virgule(MESURES["relaxation"]["puissance_w"], 3)} / 0,9 '
             f'= {virgule(0.96 + MESURES["relaxation"]["puissance_w"] / 0.9, 4)} W'),
        p('En 24 V, il prend la même puissance (1,019 W) et joue. En 48 V, ou disjoncteur ouvert, il se tait ; il rejoue '
          'dès que le disjoncteur est refermé.'),

        h2('Changer la note'),
        p('La formule f = 1 / (2 · R3 · C1 · ln 3) dit tout : doubler R3 ou C1 descend la note d’une octave '
          '(fréquence divisée par deux). Changez la valeur dans l’éditeur, repassez au banc, refaites la carte et le '
          'module.'),
        table(['R3 (C1 = 100 nF)', 'Formule', 'Banc', 'C1 (R3 = 10 kΩ)', 'Formule', 'Banc'], lignes),
        p('Avec C1 = 10 µF, vous n’entendez plus une note mais des clics, 4,5 par seconde. Un oscillateur aussi lent '
          's’appelle un <b>LFO</b> (oscillateur basse fréquence) ; il sert à commander d’autres modules (chapitre 10).'),
        h3('Choisir R3 pour une note voulue'),
        p('Retournez la formule. Pour le la, 440 Hz, avec C1 = 100 nF :'),
        calc('R3 = 1 / (2 · C1 · f · ln 3)',
             '   = 1 / (2 × 100·10⁻⁹ × 440 × 1,0986) = 10 343 Ω'),
        p('L’éditeur accepte toute valeur, avec un préfixe : tapez <code>10.34k</code> (la virgule marche aussi). '
          'Le banc devrait trouver environ 439 Hz, puisqu’il mesure 0,2 % sous la formule à cette valeur. Pour '
          'tomber juste, tapez <code>10.32k</code> : le banc mesure alors 440,2 Hz. Sur un vrai montage, vous '
          'prendriez la résistance normalisée de 10 kΩ, et la note monterait à 454 Hz.'),
        h3('Un potentiomètre à la place de R3'),
        p('Un potentiomètre permet de changer la note en jouant : la façade du rack le montre comme un bouton, et '
          'le jeu remesure le module à chaque nouvelle position. Montez-le en résistance variable : reliez le '
          '<b>curseur</b> à la borne 1 (celle de gauche quand le composant n’est pas tourné).'),
        attention(f'Seul, il tombe à 0 Ω à fond de course (curseur à 1). L’oscillateur part alors à '
                  f'{virgule(ultrason["hz"], 6)} Hz, un ultrason inaudible de {virgule(ultrason["crete"], 2)} V '
                  'seulement : le module paraît muet.'),
        p('La solution est un <b>talon</b> : une résistance fixe de 4,7 kΩ en série avec la piste de 100 kΩ. La '
          'résistance totale ne descend plus sous 4,7 kΩ. R3 devient donc 4,7 kΩ, suivie du potentiomètre RV1 '
          '(Résistance : 100k).'),
        calc('R = 4,7 kΩ + 100 kΩ × (1 − curseur)'),
        table(['Curseur'] + [x[0] for x in pot],
              [['R totale'] + [x[1] for x in pot], ['Note (banc, R fixe égale)'] + [x[2] for x in pot]], 'etroit'),
        p('La note varie comme 1/R : presque toute la montée est en fin de course. Pour une course régulière en '
          'octaves, il faut le VCO du chapitre 4.'),
        h2('En cas de panne'),
        p('Refus du banc pour ce module :'),
        pannes(
            ("Pas d'oscillation : la sortie reste à %1$s. Augmentez le gain de boucle ou vérifiez la réaction",
             'entrées + et − de U1 échangées, ou R1-R2 mal reliées',
             'R1-R2 sur l’entrée +, R3-C1 sur l’entrée −'),
            ("Aucun jack de sortie : ajoutez-en un et choisissez son signal",
             'jack absent, ou réglé sur « Entrée »', 'réglez le jack sur « Sortie »'),
            ("Aucun module n'a ces jacks (entrées : %1$s ; sortie : %2$s). Changez le signal d'un jack",
             'jack de sortie sur « Commande » ou « Porte »', 'choisissez « Audio, ±5 V »'),
            ("Il oscille, mais à %1$s crête seulement : il en faut %2$s. Amplifiez la sortie",
             'R5 trop petite ou R4 trop grande : sortie sous 100 mV', 'R4 = R5 = 10 kΩ'),
            ("Pas de son régulier après %1$s : accélérez l'oscillateur (R ou C plus petits) ou augmentez son gain",
             'R3 ou C1 beaucoup trop grandes', 'vérifiez les préfixes : 100 nF, 10 kΩ'),
            ("Ajoutez un symbole de masse et reliez-le au circuit", 'aucune Masse', 'posez-en sur C1, R2, R5 et le jack'),
        ),
        h3('Rack muet, ou son inattendu'),
        symptomes(
            ('« Pas de courant »', 'générateur vide ou en 48 V, disjoncteur ouvert, câble manquant ou pas derrière le rack',
             'suivez les câbles depuis le générateur ; il faut 9 à 26 V à l’entrée'),
            ('« Rien n’est branché à la sortie »', 'cordon vers SORTIE oublié', 'tirez le cordon'),
            ('« Aucun haut-parleur relié »', 'câble audio non posé', 'clic droit sur le rack, puis sur le haut-parleur'),
            ('Façade correcte, mais silence',
             'volume de la façade à zéro, « Blocs musicaux » coupé, ou vous êtes à plus de 24 blocs',
             'montez les volumes, approchez-vous'),
            ('Module présent, mais silence avec un potentiomètre', 'curseur à fond : ultrason',
             'tournez le bouton en arrière, ajoutez le talon'),
            ('La note n’est pas celle du calcul', 'R3 ou C1 mal saisie (k, M, n, µ)', 'relisez les valeurs sur la fiche'),
        ),
    ]
