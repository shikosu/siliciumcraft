"""Chapitre 4 : le VCO 1 V/octave."""
import math

from blocs import *
from schemas import MESURES, composants, courbe, figures, periode, schema, si, variante, virgule
from facade import cordons, facade


def signe(x, chiffres=2):
    """Écart en cents, avec son signe."""
    if abs(x) < 0.5:
        return '0'
    return ('+' if x > 0 else '−') + str(round(abs(x)))


def chapitre():
    mesures = MESURES['vco']
    notes = {n['v']: n for n in mesures['notes']}
    zero = notes[0]
    volts = sorted(notes)
    octaves = math.log2(notes[5]['hz'] / notes[-5]['hz'])

    onde = courbe([('', periode('vco'))], 'temps (ms)', 'sortie (V)', largeur=86, hauteur=48, y=(-6, 6))
    ecarts = courbe([('', [(v, notes[v]['cents']) for v in volts])], 'hauteur (V)', 'écart (cents)',
                    largeur=86, hauteur=48, x=(-5, 5), y=(-30, 70), points=True)

    justesse = table(['Hauteur (V)'] + [signe(v) for v in volts],
                     [['f (Hz)'] + [virgule(notes[v]['hz'], 4 if notes[v]['hz'] >= 100 else 3) for v in volts],
                      ['écart (cents)'] + [signe(notes[v]['cents']) for v in volts]])

    registres = []
    for c in (1.95e-9, 3.9e-9, 7.8e-9):
        hz = {n['v']: n['hz'] for n in variante('vco', C1=c)['notes']}[0]
        registres.append((si(c, 'F'), f'{virgule(hz, 4)} Hz'))
    lent = {n['v']: n['hz'] for n in variante('vco-lent', C1=1e-6)['notes']}
    registres.append((si(1e-6, 'F'), f'{virgule(lent[0])} Hz'))

    return [
        h1(4, 'L’oscillateur 1 V/octave (VCO)'),
        p('Un <b>VCO</b> (oscillateur commandé en tension) produit une note dont la fréquence dépend d’une tension. '
          'C’est lui qui joue la mélodie : le clavier, ou un séquenceur, lui envoie la <b>hauteur</b>. Sa sortie est '
          'un triangle, au son doux et proche d’une flûte.'),
        table(['En bref', ''], [
            ('Entrée', 'hauteur, 1 V/octave, de −5 à +5 V'),
            ('Sortie', f'audio, triangle de ±{virgule(zero["crete"])} V'),
            ('Valeurs normales', f'0 V = do du milieu ; mesuré {virgule(zero["hz"], 4)} Hz'),
            ('Puissance', f'{virgule(mesures["puissance_w"], 2)} W'),
        ], 'etroit'),

        h2('Pourquoi un convertisseur exponentiel ?'),
        p('L’oreille compare les fréquences par leurs <b>rapports</b>, pas par leurs différences. Passer de 110 à '
          '220 Hz ou de 440 à 880 Hz s’entend comme le même intervalle : une <b>octave</b>, un rapport de 2. '
          'Le synthé adopte donc la règle du <b>1 V par octave</b> : chaque volt de plus double la fréquence.'),
        calc('f = f0 × 2^V        avec f0 = 261,63 Hz (do du milieu) à 0 V',
             'V = −1 V : 130,8 Hz      V = +1 V : 523,3 Hz      V = +3 V : 2093 Hz'),
        p('L’oscillateur du chapitre 3 ne sait pas faire cela : sa note varie comme 1/R. Il faut un étage qui '
          'transforme une tension en un courant qui <b>double</b> à chaque volt, le <b>convertisseur exponentiel</b>. '
          'Un oscillateur dont la fréquence est proportionnelle à ce courant suit alors la règle.'),

        h2('Le schéma'),
        figure(schema('vco'), 'Le montage d’exemple « VCO, 1 V/octave ». Gauche : convertisseur. '
                              'Droite : oscillateur.'),
        composants('vco'),

        h2('Comment ça marche, bloc par bloc'),
        h3('1. Le pont d’entrée : JP, R1, R2'),
        figure(schema('vco', fenetre=(0, 1.5, 13.5, 11.8), hauteur_max_mm=42), 'Le pont d’entrée.'),
        p('La tension de hauteur arrive sur le jack JP. Le transistor n’a besoin que de quelques dizaines de '
          'millivolts : le pont la réduit. Le jack ajoute la résistance de la source, 1 kΩ.'),
        calc('Vb = V × R2 / (1 kΩ + R1 + R2) = V × 220 / (1000 + 11 000 + 220) = V × 18,00 mV'),

        h3('2. La paire PNP : la loi exponentielle'),
        figure(schema('vco', fenetre=(12, -0.5, 40, 16.5), hauteur_max_mm=62),
               'Q1 et Q2 ont leurs émetteurs reliés (ligne du haut, point E).'),
        p('Le courant d’un PNP suit une exponentielle de sa tension émetteur-base :'),
        calc('I = Is × e^(Veb / VT)        VT = k·T/q = 25,85 mV (valeur du mod, 300 K)'),
        p('Q1 et Q2 ont le même émetteur E. Leurs bases seules diffèrent : Vb pour Q1, 0 V pour Q2. En faisant le '
          'rapport des deux courants, <i>Is</i> et la tension de E disparaissent :'),
        calc('I(Q2) / I(Q1) = e^((E − 0)/VT) / e^((E − Vb)/VT) = e^(Vb / VT)',
             'Le courant double quand Vb augmente de VT × ln 2 = 25,85 × 0,693 = 17,92 mV'),
        p('Le pont donne 18,00 mV par volt, pour 17,92 mV par octave : 1,0047 octave par volt. L’erreur théorique '
          'est de +5,7 cents par volt. Un <b>cent</b> est un centième de demi-ton, soit 1/1200 d’octave.'),
        h3('3. Le courant de référence : U9, R3, R4'),
        p('Il reste à fixer I(Q1), le courant de référence I0. R3 (560 kΩ) et R4 (24 kΩ) relient le collecteur de '
          'Q1, le point K1, à VEE. L’AOP U9 compare K1 à la masse et règle la tension des émetteurs, à travers R5, '
          'jusqu’à ce que K1 vaille 0 V. Toute la tension de VEE est alors sur R3 + R4 :'),
        calc('I0 = 12 V / (560 kΩ + 24 kΩ) = 12 / 584 000 = 20,55 µA',
             'courant de commande : I = I0 × e^(Vb / VT)',
             'à 0 V : 20,55 µA     à +5 V : 669 µA     à −5 V : 0,63 µA'),
        p('Quand Vb monte, Q1 tend à conduire moins. U9 remonte donc E pour garder I(Q1) constant, et Q2, dont la base '
          'reste à 0 V, conduit davantage.'),
        ul('<b>C9</b> (1 nF), entre la sortie de U9 et son entrée −, ralentit la boucle. Sur un vrai montage, U9 '
           'risquerait d’osciller sans lui ; dans le jeu, les mesures du banc sont les mêmes sans C9.',
           '<b>R5</b> (4,7 kΩ) limite le courant que U9 envoie dans les émetteurs.',
           '<b>D9</b> (diode, anode à la masse, cathode sur E) empêche E de descendre sous −0,7 V environ.',
           '<b>RL0</b> (10 kΩ) relie le collecteur de Q2 à la broche de commande de l’OTA. Elle borne ce courant à '
           'environ 1,1 mA : l’OTA grille au-delà de 2 mA.'),
        pourquoi('La diode D9',
                 'À la mise sous tension, U9 peut partir en butée basse. Il tirerait alors E vers −10 V, bases à la '
                 'masse : les jonctions base-émetteur, qui ne supportent que 6 V à l’envers, grilleraient, et le banc '
                 'refuserait le module. D9 retient E.'),

        h3('4. L’OTA et C1 : un intégrateur à courant commandé'),
        figure(schema('vco', fenetre=(22, -16.5, 55, -1.5), hauteur_max_mm=62),
               'U1 (OTA), C1 et le suiveur U2.'),
        p('Un <b>OTA</b> (amplificateur à transconductance) a pour sortie un courant, réglé par son courant de '
          'commande I : sortie = I × tanh((V+ − V−) / 2VT). Ici on ne cherche pas la linéarité. R6 (22 kΩ) et R7 '
          '(470 Ω) divisent la sortie du trigger U3 et appliquent environ ±0,22 V sur l’entrée + ; R8 (470 Ω) '
          'relie l’entrée − à la masse.'),
        calc('0,22 V / (2 × 25,85 mV) = 4,3     →     tanh(4,3) = 0,9996',
             'l’OTA est saturé : sa sortie vaut +I ou −I'),
        p('L’OTA est donc un <b>interrupteur de courant</b>. Il charge C1 (3,9 nF) avec +I, ou le décharge avec −I. '
          'À courant constant, la tension d’un condensateur varie en ligne droite : dV/dt = I / C. C’est pour cela '
          'que la sortie est un triangle.'),
        p('<b>U2</b>, monté en suiveur, recopie la tension de C1 sans lui prendre de courant (65 pA à l’entrée). '
          'Il alimente le jack de sortie et le trigger.'),

        h3('5. Le trigger : U3, R9, R10'),
        figure(schema('vco', fenetre=(54, -13.5, 73.5, 7.5), hauteur_max_mm=52), 'U3 et la sortie.'),
        p('U3 est un comparateur à hystérésis, comme au chapitre 3. Son entrée − lit le triangle, son entrée + une '
          'fraction de sa propre sortie :'),
        calc('seuils = ± Vsat × R10 / (R9 + R10) = ± 10,55 × 10 / 21 = ± 5,02 V'),
        p('Le cycle : la sortie de U3 est haute, l’OTA charge C1, le triangle monte. À +5,02 V, U3 bascule, le '
          'courant de l’OTA s’inverse, le triangle descend. À −5,02 V, U3 bascule de nouveau.'),
        h3('La fréquence'),
        p('Une période, c’est une montée de −Vs à +Vs puis une descente. Chaque moitié dure C × 2Vs / I :'),
        calc('T = 4 · C1 · Vs / I          f = I / (4 · C1 · Vs)',
             'C1 = 3,9 nF + 5 pF (sortie de l’OTA) = 3,905 nF       Vs = 5,02 V',
             'à 0 V : f = 20,55·10⁻⁶ / (4 × 3,905·10⁻⁹ × 5,02) ≈ 262 Hz',
             f'mesure du banc : {virgule(zero["hz"], 4)} Hz   (écart +0,3 %)'),
        p('La note à 0 V est 7 cents au-dessus du do du milieu (261,63 Hz). L’écart est faible et la plupart du '
          'temps inaudible. Pour le corriger, portez R4 à 26,5 kΩ : le banc mesure 261,6 Hz.'),

        h2('Construire dans l’éditeur'),
        p('Sur une feuille Audio vide, « Montages d’exemple… » puis « VCO, 1 V/octave » dessine tout. Si vous '
          'dessinez à la main, avancez par étage :'),
        *etapes(
            'Le pont et la paire : JP, R1, R2, Q1 et Q2 (transistors <b>PNP</b>), Q2 retourné (touche <b>F</b>) et '
            'base à la masse.',
            'La référence : R3, R4 vers VEE, U9, C9, R5, D9. Posez une sonde sur K1 : elle doit rester à 0 V.',
            'L’oscillateur : RL0, U1 (OTA), R6, R7, R8, C1, U2 rebouclé sur son entrée −.',
            'Le trigger et la sortie : U3, R9, R10, puis le jack JO sur la sortie de U2. Sondez le triangle et la '
            'sortie de U3 : l’oscillation démarre. « Écouter » joue le jack de sortie.'),
        astuce('Si vous posez JP vous-même, réglez-le sur « Entrée » et « Hauteur, 1 V/octave », puis mettez '
               '<b>Amplitude</b> à 0 (chapitre 1) : sinon le sinus d’essai fait vibrer la note. <b>Tension continue</b> '
               'choisit la note à écouter.'),

        h2('La fiche de mesures'),
        p('Le banc essaie une note par volt, de −5 à +5 V (chapitre 1 pour le banc).'),
        image('fiche-vco', 'La fiche du VCO en jeu : une période à 0 V, et l’écart de justesse de −5 à +5 V.', 'ecran'),
        table(['Ligne', 'Ce qu’elle veut dire', 'Attendu'], [
            ('Note à 0 V', 'fréquence quand la hauteur vaut 0 V', f'{virgule(zero["hz"], 4)} Hz'),
            ('Plage', 'octaves entre la note la plus grave et la plus aiguë', f'{virgule(octaves, 2)} oct.'),
            ('Justesse', 'pire écart à la règle 1 V/octave, par rapport à la note à 0 V',
             f'±{round(max(abs(n["cents"]) for n in mesures["notes"]))} cents'),
            ('Amplitude', 'crête du triangle', f'±{virgule(zero["crete"])} V'),
            ('Composante cont.', 'valeur moyenne', f'{virgule(zero["moyenne"] * 1000, 2)} mV'),
            ('Puissance', 'prise aux rails ±12 V', f'{virgule(mesures["puissance_w"], 2)} W'),
        ]),
        figures(onde, ecarts, legende='Les deux courbes de la fiche : une période à 0 V et l’écart de justesse.'),
        justesse,
        p('De −3 à +4 V, soit 7 octaves, l’écart reste sous 5 cents. Les deux bouts s’en écartent pour deux raisons '
          'différentes.'),
        ul('<b>En bas (−5 V)</b> : le courant de commande ne vaut plus que 0,63 µA. Les fuites du jeu (environ '
           '32 nA) s’y ajoutent, soit 5 % de plus : +86 cents. L’erreur du pont en retire 28. Au total : '
           f'{signe(notes[-5]["cents"])} cents.',
           '<b>En haut (+5 V)</b> : U3 met environ 0,8 µs à basculer. Chaque bascule coûte deux fois ce retard : le '
           'triangle dépasse le seuil, puis il doit revenir. Deux bascules par période font 3,2 µs, sur 120 µs. La note '
           f'est trop basse malgré l’erreur du pont (+28 cents) : {signe(notes[5]["cents"])} cents.'),
        calc('à +5 V : f idéale = 669 µA / (4 × 3,905 nF × 5,02 V) = 8 530 Hz',
             '         T réelle = 1/8530 + 3,2 µs = 120,4 µs     →     f ≈ 8 300 Hz',
             f'         mesure du banc : {virgule(notes[5]["hz"], 4)} Hz'),

        h2('Régler le son'),
        p('<b>C1 règle le registre</b> : la fréquence est inversement proportionnelle à C1. Doubler C1 descend tout '
          'le clavier d’une octave ; le diviser par deux le monte d’une octave.'),
        table(['C1', 'Note à 0 V (banc)'], registres, 'etroit'),
        h3('En LFO'),
        p(f'Avec C1 = 1 µF, le VCO devient un <b>LFO</b>, un oscillateur trop lent pour être entendu : '
          f'{virgule(lent[0])} Hz à 0 V, de {virgule(lent[-5], 2)} à {virgule(lent[5])} Hz sur la plage. Son '
          'triangle sert alors à faire varier un autre module, par exemple la coupure d’un filtre (chapitre 10). '
          'Il reste un module comme les autres : mettez-le dans le rack, et reliez sa sortie à l’entrée voulue.'),
        pourquoi('Deux résistances, R3 et R4',
                 'Un do juste demande environ 586,5 kΩ. Aucune résistance normalisée ne vaut cela ; 560 kΩ et 24 kΩ en '
                 'série en approchent à 0,4 %. L’éditeur accepte toute valeur : une seule résistance suffirait dans le jeu. '
                 'Sur un vrai montage, il faut aussi compenser la dérive des transistors avec la température ; le jeu ne '
                 'la simule pas.'),

        h2('Jouer le VCO seul'),
        p('Dans le rack, l’entrée de hauteur sans cordon se règle par son bouton, de −5 à +5 V, au demi-ton. Avec '
          'un clavier, reliez sa prise « haut. », dans le panneau <b>ENTR.</b>, à cette entrée (chapitre 8). Le cordon de sortie vers '
          '<b>SORTIE</b> est indispensable.'),
        figure(facade('vco-seul'), 'Façade : ' + ' ; '.join(cordons('vco-seul'))
               + f'. Puissance prise au réseau, calculée : 0,96 + {virgule(mesures["puissance_w"], 3)} / 0,9 = '
               f'{virgule(0.96 + mesures["puissance_w"] / 0.9, 3)} W.'),

        h2('En cas de refus au banc'),
        pannes(
            ("Pas d'oscillation : la sortie reste à %1$s. Augmentez le gain de boucle ou vérifiez la réaction",
             'boucle U3 → OTA → C1 → U2 → U3 coupée, ou entrées de l’OTA inversées',
             'vérifiez R6 vers l’entrée + de U1 et R9, R10 sur U3'),
            ("La note ne monte que de %1$s octave(s) : l'entrée de hauteur doit en couvrir %2$s au moins",
             'la hauteur n’atteint pas la base de Q1, ou le courant de Q2 n’arrive pas à U1 (RL0 absente)',
             'vérifiez JP, R1, R2, RL0 ; Q1 et Q2 sur le même point E'),
            ("La note descend de %1$s octave(s) quand la tension monte : inversez la commande",
             'bases de Q1 et Q2 échangées', 'le pont va sur Q1, la base de Q2 à la masse'),
            ("%3$s grille : %1$s, pour %2$s au plus. Limitez sa tension ou son courant",
             'D9 absente ou à l’envers (Q1, Q2)', 'remettez D9, cathode sur E'),
            ("Aucun module n'a ces jacks (entrées : %1$s ; sortie : %2$s). Changez le signal d'un jack",
             'jack d’entrée réglé sur « Commande » ou « Porte »', '« Hauteur, 1 V/octave » pour JP, « Audio » pour JO'),
        ),
        p('Le module est accepté mais la note ne change pas au clavier : reliez la prise « haut. » du panneau <b>ENTR.</b> à '
          'l’entrée de hauteur. Une octave d’écart sur toute la plage : relisez C1 (3,9 nF). Rack muet : voyez le chapitre 3.'),
    ]
