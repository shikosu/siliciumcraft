"""Chapitre 5 : le filtre commandé en tension (VCF), sous ses trois formes."""
import math

from blocs import *
from schemas import MESURES, VARIANTES, composants, courbe, figures, reponse, schema, si, variante, virgule

CARRE = math.sqrt(math.sqrt(2) - 1)   # coupure de deux pôles identiques, rapportée à celle d'un seul


def point(mesures, volts):
    return next(x for x in mesures['points'] if abs(x['v'] - volts) < 1e-6)


def bode(series, titre, haut=50):
    return courbe(series, 'Fréquence (Hz)', 'Gain (dB)', titre=titre, largeur=178, hauteur=haut, log_x=True,
                  x=(20, 20000), y=(-50, 5))


def trois(ident, titre):
    return bode([(f'{n} V', reponse(ident, v)) for n, v in (('−3', -3), ('0', 0), ('+3', 3))], titre)


def lignes_variantes_c():
    rangs = []
    for c in (2.2e-10, 4.7e-10, 1e-9, 2.2e-9):
        m = variante('vcf', C1=c, C2=c)
        bas = point(m, -5)['fc']
        rangs.append((si(c, 'F') + (' (montage)' if c == 4.7e-10 else ''),
                      'sous 5 Hz' if c > 2e-9 else si(bas, 'Hz'), si(point(m, 0)['fc'], 'Hz'),
                      si(point(m, 5)['fc'], 'Hz')))
    return rangs


def lignes_variantes_q():
    rangs = []
    for r in (1e5, 1.8e5, 2.7e5, 4.7e5, 1e6):
        q = point(variante('vcf_resonant', R20=r), 0)['resonance']
        gain = point(variante('vcf_resonant', R20=r), 0)['gain']
        rangs.append((si(r, 'Ω') + (' (montage)' if r == 2.7e5 else ''), virgule(q, 2), virgule(q * gain, 2)))
    return rangs


def lignes_coupures():
    rangs = []
    for v in range(-5, 6):
        rangs.append((f'{"+" if v > 0 else "−" if v < 0 else ""}{abs(v)} V',
                      *(si(point(MESURES[i], v)['fc'], 'Hz') for i in ('vcf', 'vcf_jfet', 'vcf_resonant'))))
    return rangs


def chapitre():
    return [
        h1(5, 'Le filtre (VCF)'),
        p('Le <b>VCF</b> (<i>Voltage Controlled Filter</i>, filtre commandé en tension) est un filtre passe-bas : '
          'il laisse passer les fréquences graves et affaiblit les aiguës. La <b>fréquence de coupure</b> f<sub>c</sub> '
          'est la frontière : à cette fréquence, le signal a perdu 3 dB, il ne reste que 71 % de son amplitude. Ici, '
          'une tension déplace la coupure, d’une octave par volt.'),
        p('À l’oreille, une coupure basse donne un son sourd, comme derrière une porte. Une coupure haute rend le '
          'son clair. Quand la coupure bouge pendant la note, le son « parle ».'),
        table(['En bref', 'Valeur'], [
            ('Entrées', 'audio (±5 V) ; hauteur (1 V par octave), qui règle la coupure'),
            ('Sortie', 'audio'),
            ('Coupure à 0 V', f'{si(point(MESURES["vcf"], 0)["fc"], "Hz")} (plat) ; '
                              f'{si(point(MESURES["vcf_jfet"], 0)["fc"], "Hz")} (JFET) ; '
                              f'{si(point(MESURES["vcf_resonant"], 0)["fc"], "Hz")} (résonant)'),
            ('Pente', 'proche de 12 dB par octave'),
            ('Puissance', f'{si(MESURES["vcf"]["puissance_w"], "W", 2)} ; {si(MESURES["vcf_jfet"]["puissance_w"], "W", 2)} '
                          'avec les JFET'),
        ]),

        h2('Ce qu’un passe-bas fait à un son'),
        p('Un son périodique est une somme de sinus : le <b>fondamental</b>, qui donne la note, et des '
          '<b>harmoniques</b> aux multiples de sa fréquence. Ils donnent le timbre. Un triangle ne contient que les '
          'rangs impairs (3, 5, 7…), et l’amplitude du rang n vaut celle du fondamental divisée par n².'),
        p('Prenez un triangle de 5 V crête au do du milieu (262,7 Hz), envoyé dans le filtre plat réglé à 0 V '
          f'(coupure à {si(point(MESURES["vcf"], 0)["fc"], "Hz")})\u00a0:'),
        table(['Rang', 'Fréquence', 'À l’entrée', 'Gain du filtre', 'À la sortie'], [
            ('1', '263 Hz', '4,05 V', '0,773 (−2,2 dB)', '3,13 V'),
            ('3', '788 Hz', '0,45 V', '0,298 (−10,5 dB)', '0,13 V'),
            ('5', '1,31 kHz', '0,16 V', '0,134 (−17,5 dB)', '0,022 V'),
            ('7', '1,84 kHz', '0,083 V', '0,073 (−22,7 dB)', '0,006 V'),
        ]),
        p('L’harmonique 3 passe de 11 % du fondamental à 4 %, l’harmonique 7 de 2 % à 0,2 %. La sortie ressemble '
          'presque à un sinus. Ces gains sont calculés avec l’équation donnée plus bas ; ils concordent avec la '
          'réponse mesurée par le banc à mieux que 0,1 dB.'),

        h2('Le schéma'),
        figure(schema('vcf', hauteur_max_mm=68), 'Le VCF passe-bas. En haut le chemin du son, en bas la commande.'),
        composants('vcf'),

        h2('Comment ça marche'),
        h3('La commande : la tension devient un courant'),
        p('Le bas du schéma est le <b>convertisseur exponentiel</b> du chapitre 4, avec les mêmes pièces : R1, R2, '
          'Q1, R3, R4, U9, C9, R5 et D9. Une seule différence : il a <b>deux</b> transistors de sortie, Q2 et Q3, '
          'montés de la même façon (base à la masse, émetteur sur le point commun). Ils fournissent donc deux '
          'courants égaux, un par OTA. RL0 et RL1 (10 kΩ) bornent chacun d’eux à environ 1,1 mA : un OTA n’en '
          'accepte pas plus de 2 mA.'),
        calc('I<sub>ABC</sub> = 20,55 µA × 2<sup>1,0047 × V</sup> &nbsp; (V : tension sur l’entrée hauteur)'),
        attention('Ne retirez pas D9. Sans elle, U9 part en butée basse à la mise sous tension, les jonctions des '
                  'transistors reçoivent une tension inverse trop forte et le banc refuse le module.'),

        h3('Le pont d’entrée : très peu de tension pour l’OTA'),
        p('Un <b>OTA</b> (amplificateur à transconductance) sort un <b>courant</b>, proportionnel à l’écart entre '
          'ses deux entrées, et réglé par le courant de commande I<sub>ABC</sub> :'),
        calc('I<sub>sortie</sub> = I<sub>ABC</sub> × tanh((v<sub>+</sub> − v<sub>−</sub>) / (2 V<sub>T</sub>)) '
             '&nbsp; avec V<sub>T</sub> = 25,85 mV'),
        p('La tangente hyperbolique ne ressemble à une droite que près de zéro, sur une vingtaine de millivolts. '
          'Au-delà, elle s’arrondit et déforme le son. Le signal audio, lui, fait ±5 V. Le pont R10 / R11 le divise '
          'donc avant l’entrée + :'),
        figure(schema('vcf', fenetre=(-7, -15.5, 27, -2.5), surligne=('R10', 'R11', 'R12', 'R13')),
               'La première cellule : pont d’entrée, OTA U1, condensateur C1, suiveur U3.'),
        calc('k = R11 / (R10 + R11) = 220 / (56 000 + 220) = 1 / 255,5',
             '5 V × k = 19,6 mV &nbsp; : la paire d’entrée reste presque linéaire'),

        h3('OTA et condensateur : un intégrateur commandé'),
        p('Tant que l’écart reste petit, l’OTA se comporte comme une <b>transconductance</b> g<sub>m</sub> : un '
          'courant de sortie égal à g<sub>m</sub> fois l’écart d’entrée. Ce courant charge C1. La tension du '
          'condensateur est l’intégrale du courant, et la commande règle la vitesse de charge.'),
        calc('g<sub>m</sub> = I<sub>ABC</sub> / (2 V<sub>T</sub>)',
             'à 0 V : g<sub>m</sub> = 20,55 µA / 51,7 mV = 397 µS'),

        h3('La contre-réaction : une cellule passe-bas'),
        p('U3 recopie la tension de C1 sans lui prendre de courant (suiveur). Sa sortie V1 revient sur l’entrée − '
          'par un second pont, R12 / R13, identique au premier. L’OTA compare donc l’entrée et la sortie, et charge '
          'C1 jusqu’à ce qu’elles soient égales. En grave, il a le temps d’y arriver : la sortie suit l’entrée. En '
          'aigu, il est trop lent : la sortie diminue.'),
        calc('C dv/dt = g<sub>m</sub> k (v<sub>entrée</sub> − v)',
             'C’est un circuit RC, avec R = 1 / (g<sub>m</sub> k) = 643 kΩ à 0 V',
             'f<sub>p</sub> = g<sub>m</sub> k / (2π C)',
             'C = 470 pF + 5 pF de capacité de sortie de l’OTA',
             'f<sub>p</sub> = 397 µS / 255,5 / (2π × 475 pF) = 521 Hz'),
        p('Doublez I<sub>ABC</sub> : g<sub>m</sub> double, la résistance équivalente est divisée par deux, et la '
          'coupure monte d’une octave. C’est tout l’intérêt de l’OTA.'),

        h3('Deux cellules : 12 dB par octave'),
        p('La seconde cellule (U2, C2, U4) est identique et suit la première. Au-delà de la coupure, chaque cellule '
          'retire 6 dB par octave, donc 12 dB à elles deux. Le courant de Q3 la règle en même temps que la première.'),
        figure(schema('vcf', fenetre=(27, -15.5, 62, -2.5)),
               'La seconde cellule : mêmes pièces, et la sortie du module.'),
        p('Attention à la coupure. Une cellule seule perd 3 dB à f<sub>p</sub>. Les deux en série en perdent 6 à '
          'cette fréquence : le point à −3 dB est donc plus bas. Il faut résoudre :'),
        calc('1 / (1 + (f/f<sub>p</sub>)²) = 1/√2 &nbsp; donc &nbsp; f<sub>c</sub> = f<sub>p</sub> × √(√2 − 1) '
             f'= {virgule(CARRE)} f<sub>p</sub>',
             'f<sub>c</sub> = 0,644 × 521 = 335 Hz &nbsp; ; &nbsp; mesure du banc : 339 Hz'),
        p('Il reste 1 % d’écart. Il vient surtout de la résistance de sortie de l’OTA (1,6 kV / I<sub>ABC</sub>, '
          'soit 78 MΩ à 0 V), branchée en parallèle sur le condensateur : elle remonte la coupure de 0,8 %.'),
        p('Dans la bande passante, le banc mesure un gain de 0,965 (−0,3 dB) : le 1 kΩ du jack d’entrée s’ajoute '
          'à R10 et retire 1,7 % ; la résistance de sortie des OTA en retire autant.'),

        h2('Les réponses mesurées'),
        figures(trois('vcf', 'VCF passe-bas, trois tensions de commande'),
                legende='La courbe garde sa forme et se décale de trois octaves tous les 3 V.'),
        p('La pente relevée par le banc est de 11,1 dB par octave, et non 12 : il la lit entre 4 et 8 fois la '
          'coupure, où la courbe n’a pas encore atteint sa pente finale.'),

        h2('La version résonante'),
        p('Un filtre <b>résonant</b> renforce les fréquences voisines de sa coupure. Le son prend une couleur '
          'sifflante, et le balayage de la coupure s’entend beaucoup mieux. Quatre points seulement changent dans le '
          'chemin du son.'),
        figure(schema('vcf_resonant', fenetre=(-7, -18.5, 62, -2.5), surligne=('R10', 'R12', 'R20')),
               'Chemin du son du VCF résonant.'),
        table(['Changement', 'Effet'], [
            ('R10 passe de 56 kΩ à 270 kΩ', 'l’entrée de U1 reçoit 4,8 fois moins de signal'),
            ('R12 (56 kΩ) part de la sortie finale', 'la contre-réaction entoure les deux cellules'),
            ('R20 (270 kΩ) ramène V1 sur l’entrée − de U1', 'elle amortit la résonance'),
            ('R16 disparaît : l’entrée − de U2 ne garde que R17', 'la seconde cellule devient un intégrateur pur'),
        ]),
        p('Les deux cellules forment alors un filtre du second ordre. On le décrit par sa <b>fréquence propre</b> '
          'f<sub>0</sub> et son <b>facteur de qualité</b> Q, qui mesure la hauteur de la bosse :'),
        calc('f<sub>0</sub> = g<sub>m</sub> × (220 / 56 220) / (2π C) = 521 Hz à 0 V (la même formule que '
             'f<sub>p</sub>)',
             'Q ≈ R20 / R12 = 270 / 56 = 4,8 &nbsp; ; &nbsp; 4,45 en comptant la résistance de sortie des OTA',
             'gain en bande passante = R12 / R10 = 56 / 270 = 0,207 &nbsp; (−13,7 dB)',
             'gain au sommet ≈ Q × gain passant = 4,45 × 0,207 = 0,92 &nbsp; ; &nbsp; mesure : 0,93'),
        p('Le banc appelle « Résonance » le rapport entre le sommet et la bande passante : il mesure 4,48 à 0 V, '
          'et de 3,84 à 4,62 sur toute la plage. Sa coupure, lue à −3 dB <b>après</b> le sommet, vaut alors '
          '1,54 × f<sub>0</sub>, soit 805 Hz. Le sommet lui-même reste vers 520 Hz.'),
        pourquoi('Un gain de seulement 0,207',
                 'La bosse multiplie le signal par 4,5. Avec un gain de 1 dans la bande passante, un son de 5 V '
                 'placé sur la résonance sortirait à plus de 20 V : impossible sous ±12 V. En divisant la bande '
                 'passante par 4,8, le sommet reste à 0,93, sous le niveau d’entrée. L’écart entre les entrées des '
                 'OTA reste aussi vers 18 mV au lieu de près de 90 mV.',
                 'La contrepartie : ce filtre sonne plus faible que le plat. Remontez le volume, ou le gain du VCA '
                 '(R7, chapitre 6).'),
        figures(trois('vcf_resonant', 'VCF résonant, trois tensions de commande'),
                legende='La bosse suit la coupure, à hauteur presque constante.'),
        figures(bode([('plat', reponse('vcf', 0)), ('résonant', reponse('vcf_resonant', 0)),
                      ('JFET', reponse('vcf_jfet', 0))], 'Les trois filtres à 0 V'),
                legende='Le filtre à JFET suit presque le filtre plat. Le résonant passe plus bas, sauf autour de '
                        '520 Hz.'),

        h2('La version à JFET'),
        p('Ici, deux <b>JFET</b> canal N remplacent les AOP suiveurs U3 et U4. La grille est sur le condensateur '
          '(elle ne prend pas de courant), le drain sur +12 V, et la source est la sortie, tirée vers −12 V par '
          '12 kΩ. C’est un <b>suiveur à source</b>.'),
        figure(schema('vcf_jfet', fenetre=(-7, -15.5, 62, -2.5), surligne=('J1', 'J2', 'R18', 'R19')),
               'Chemin du son du VCF à JFET.'),
        p('Un suiveur à source n’a pas un gain de 1 exactement :'),
        calc('gain = g<sub>m</sub> R / (1 + (g<sub>m</sub> + g<sub>ds</sub>) R) = 0,943',
             'R = 12 kΩ en parallèle avec les 56 kΩ du retour ; courant de repos 1 mA'),
        p('Ce gain est dans la boucle : il multiplie g<sub>m</sub> k, donc la coupure baisse d’autant. Le banc '
          f'mesure {si(point(MESURES["vcf_jfet"], 0)["fc"], "Hz")} à 0 V au lieu de '
          f'{si(point(MESURES["vcf"], 0)["fc"], "Hz")}. La contre-réaction corrige aussi le décalage de la grille à '
          'la source : la sortie reste centrée sur 0 V.'),
        p('Le défaut est la <b>distorsion</b>, c’est-à-dire les harmoniques que le montage ajoute à un sinus. Un '
          'JFET n’est pas linéaire. Un AOP en suiveur corrige ses propres défauts grâce à son très grand gain ; '
          'un JFET seul n’a pas cette réserve. Le banc mesure '
          '0,12 % contre 0,0005 % pour le filtre plat. La fiche affiche « 0,1 % » et « &lt; 0,1 % ».'),
        figures(trois('vcf_jfet', 'VCF à JFET, trois tensions de commande'),
                legende='Même forme que le filtre plat, environ 6 % plus bas en fréquence.'),

        h2('Lequel choisir ?'),
        table(['', 'Passe-bas', 'Résonant', 'À JFET'], [
            ('Son', 'doux, neutre', 'coloré, balayage très audible', 'comme le passe-bas'),
            ('Gain passant', '0,97', '0,21', '0,96'),
            ('Coupure à 0 V', '339 Hz', '805 Hz (sommet : 520 Hz)', '318 Hz'),
            ('Distorsion', '0,0005 %', 'sous 0,0001 %', '0,12 %'),
            ('Actifs', '3 AOP, 2 OTA, 3 PNP', '3 AOP, 2 OTA, 3 PNP', '1 AOP, 2 OTA, 3 PNP, 2 JFET'),
        ]),
        p('Commencez par le passe-bas. Prenez le résonant pour les basses et les effets de balayage. Prenez la '
          'version à JFET si vous manquez d’AOP, ou pour étudier le suiveur à source.'),

        h2('Construire le filtre'),
        p('Sur une feuille vide en technologie Audio, cliquez sur « <b>Montages d’exemple…</b> », choisissez '
          '« VCF passe-bas », « VCF résonant » ou « VCF à JFET », puis « <b>Dessiner sur la feuille</b> ». Les '
          'gestes suivants (banc, carte, module) sont au chapitre 1.'),
        p('À la main, avancez dans cet ordre :'),
        *etapes('Placez les trois jacks : une entrée audio, une entrée hauteur, une sortie audio.',
                'Dessinez le convertisseur avec Q2 seul. N’oubliez pas D9 ni RL0.',
                'Dessinez la première cellule et reliez la sortie de U3 au jack de sortie. Vous pouvez la passer au '
                'banc : un seul étage est déjà un passe-bas commandé, d’environ 6 dB par octave.',
                'Ajoutez Q3, RL1 et la seconde cellule, puis déplacez la sortie sur U4.',
                'Pour la version résonante, faites les quatre changements du tableau ci-dessus.'),

        h2('La fiche de mesures'),
        image('fiche-vcf', 'La fiche du VCF passe-bas.', 'ecran'),
        table(['Ligne', 'Ce qu’elle dit', 'Attendu (plat)'], [
            ('Genre', 'passe-bas, passe-haut, passe-bande ou coupe-bande', 'passe-bas'),
            ('Coupure', 'la plus basse et la plus haute trouvées, de −5 à +5 V', 'environ 11 Hz à 10,8 kHz'),
            ('Pente', 'dB perdus par octave au-delà de la coupure', '11,1 dB/oct.'),
            ('Résonance', 'sommet divisé par le gain passant ; 1,0 : pas de bosse', '1,0'),
            ('Distorsion', 'harmoniques ajoutés à un sinus de 5 V', '&lt; 0,1 %'),
            ('Gain passant', 'gain dans la bande passante', '−0,3 dB'),
            ('Réglage', 'le signal qui commande la coupure', 'hauteur'),
            ('Puissance', 'prise aux rails ±12 V', si(MESURES['vcf']['puissance_w'], 'W', 4)),
        ]),
        images(('fiche-vcf-resonant', 'VCF résonant : résonance vers 4,6, gain passant −13,7 dB.'),
               ('fiche-vcf-jfet', 'VCF à JFET : distorsion 0,1 %.')),

        h2('Régler le son'),
        p('En jeu, sans cordon sur l’entrée hauteur, le bouton du module la règle de −5 à +5 V. Ce tableau donne la '
          'coupure mesurée par le banc :'),
        table(['Commande', 'Passe-bas', 'À JFET', 'Résonant'], lignes_coupures()),
        h3('Les condensateurs C1 et C2'),
        p('Changez-les <b>ensemble</b>, à la même valeur. Un condensateur plus gros donne une coupure plus basse : '
          'f<sub>c</sub> est à peu près 161 kHz divisés par (C + 5 pF), C en picofarads, à 0 V.'),
        table(['C1 = C2', 'à −5 V', 'à 0 V', 'à +5 V'], lignes_variantes_c()),
        p('Ces mesures sont faites sur le filtre plat. Avec 2,2 nF, la coupure à −5 V tombe sous la plage lue par '
          'le banc.'),
        h3('R20, la résonance'),
        p('Sur le filtre résonant, R20 règle Q. Plus elle est grande, plus la bosse est haute ; la coupure bouge à peine.'),
        table(['R20', 'Résonance à 0 V', 'Gain au sommet'], lignes_variantes_q()),
        attention('Avec 470 kΩ ou 1 MΩ, le sommet dépasse 1 : un son fort placé sur la résonance sort plus grand '
                  'qu’à l’entrée et peut se déformer. Baissez le niveau d’entrée ou gardez 270 kΩ.'),
        pourquoi('Des ponts avec 220 Ω',
                 'Les entrées de l’OTA consomment un peu de courant, d’autant plus que I<sub>ABC</sub> est grand. Avec '
                 '220 Ω au pied des ponts, elles ne retirent que 0,1 % du signal à 0 V et 2 % à +5 V. Avec des ponts '
                 'cent fois plus résistants, ce serait 7 % et près de 70 % : la coupure ne suivrait plus la commande.'),
        pourquoi('Des suiveurs entre les cellules',
                 'L’OTA sort un courant. Si le pont de retour était branché directement sur le condensateur, ses '
                 '56 kΩ le videraient : ils sont bien plus petits que les 643 kΩ équivalents de la cellule. Le '
                 'suiveur (AOP ou JFET) isole le condensateur.'),

        h2('En cas de refus au banc'),
        p('Le banc exige 12 dB d’atténuation entre 20 Hz et 20 kHz, et une coupure qui bouge d’une octave.'),
        pannes(
            ('La commande ne change rien (%1$s dB, %2$s octave) : vérifiez qu’elle agit sur un composant',
             'la tension n’atteint pas Q1, ou U9 ne règle plus les courants',
             'vérifiez JP et R1, puis R3, R4, R5 et U9'),
            ('Commande trop faible : %1$s dB de gain (ampli : %2$s) ou %3$s octave de coupure (filtre : %4$s)',
             'R1 ou R2 fausse, ou un seul OTA commandé', 'R1 = 11 kΩ, R2 = 220 Ω ; vérifiez Q2, Q3, RL0 et RL1'),
            ('Rien ne sort (%1$s dB au plus) : vérifiez le chemin de l’entrée audio à la sortie',
             'chemin du son coupé, pont relié à la mauvaise entrée d’un OTA, ou aucun OTA commandé',
             'suivez le signal de JA à JO, puis vérifiez RL0 et RL1'),
            ('Le module oscille tout seul alors qu’il devrait se taire : réduisez sa réaction',
             'VCF résonant : R20 reliée à l’entrée + de U1 au lieu de l’entrée −', 'ramenez R20 sur l’entrée −'),
            ('%3$s grille : %1$s, pour %2$s au plus. Limitez sa tension ou son courant',
             'D9 absente ou à l’envers : Q1 reçoit environ 7 V en inverse, pour 6 V au plus',
             'posez D9, anode à la masse'),
        ),
        symptomes(
            ('Module accepté, mais pente vers 6 dB/oct. au lieu de 11', 'C1 ou C2 absent, ou non relié à la masse',
             'vérifiez les deux condensateurs'),
            ('Presque plus de son', 'coupure très basse : bouton vers −5 V', 'remontez le bouton de l’entrée hauteur'),
            ('Le filtre ne change rien à l’oreille', 'coupure bien au-dessus des harmoniques', 'baissez la commande'),
            ('Le son est plus faible avec le résonant', 'gain passant de 0,21, voulu',
             'montez le volume ou R7 du VCA'),
        ),
    ]
