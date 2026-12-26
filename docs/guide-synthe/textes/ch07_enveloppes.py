"""Chapitre 7 : les enveloppes (AR et ADSR)."""
from blocs import *
from schemas import MESURES, VOIX, composants, courbe, figures, schema, si, variante, virgule

AR, ADSR = MESURES['attack_release'], MESURES['adsr']


def secondes(points, fin=None, facteur=1.0):
    """[(t, V)…] d'une courbe du banc, le temps multiplié par facteur."""
    return [(t * facteur, v) for t, v in points if fin is None or t * facteur <= fin]


def ms(s):
    return virgule(s * 1000, 3) + ' ms'


def duree(s):
    return si(s, 's')


def s_(s):
    return virgule(s, 3) + ' s'


def volts(v):
    return virgule(v, 3) + ' V'


def meme_note():
    """La même touche de 0,5 s à travers les deux enveloppes, telle que le moteur de son la rejoue."""
    series = []
    for nom, cle in (('AR', 'ar'), ('ADSR', 'adsr')):
        v = VOIX[cle]
        series.append((nom, [(i * v['pas_s'] - 0.1, x) for i, x in enumerate(v['enveloppe'])
                             if -0.05 <= i * v['pas_s'] - 0.1 <= 1.0]))
    return courbe(series, 'temps depuis l’appui (s)', 'sortie (V)', largeur=178, hauteur=42,
                  x=(-0.05, 1.0), y=(0, 6.4), reperes=[(0.0, 'touche enfoncée'), (0.5, 'touche lâchée')])


def chapitre():
    def ligne(nom, montage, colonnes, **valeurs):
        m = variante(montage, **valeurs)
        return [nom] + [f(m[c]) for c, f in colonnes]

    ar_cols = [('attaque', ms), ('relachement', s_)]
    ar_rangs = ([ligne('R1 = ' + si(r, 'Ω'), 'attack_release', ar_cols, R1=r) for r in (1e3, 1e5)]
                + [ligne('montage d’origine', 'attack_release', ar_cols, R1=1e4)]
                + [ligne('R2 = ' + si(r, 'Ω'), 'attack_release', ar_cols, R2=r) for r in (4.7e4, 1e5, 1e6)])
    adsr_cols = [('sommet', volts), ('maintien', volts), ('declin', s_), ('relachement', s_)]
    adsr_rangs = ([ligne('montage d’origine', 'adsr', adsr_cols, R2=1e5)]
                  + [ligne(f'{ref} = {si(x, unite)}', 'adsr', adsr_cols, **{ref: x})
                     for ref, unite, liste in (('R2', 'Ω', (2.2e4, 4.7e4, 2.2e5)), ('R3', 'Ω', (4.7e4, 2.2e5, 4.7e5)),
                                               ('C1', 'F', (4.7e-7, 2.2e-6)), ('C2', 'F', (2.2e-6, 4.7e-6, 2.2e-5)))
                     for x in liste])
    pot = [[pos, res, duree(variante('attack_release-pot-R2', piste=1e6, position=x)['relachement']),
            ms(variante('attack_release-pot-R2', piste=1e6, position=x)['attaque'])]
           for x, pos, res in ((0.0, '0', '1 MΩ'), (0.1, '0,1', '900 kΩ'), (0.5, '0,5', '500 kΩ'), (1.0, '1', '0 Ω'))]

    return [
        h1(7, 'Les enveloppes (AR et ADSR)'),
        p('Une <b>enveloppe</b> est la forme du volume d’une note dans le temps. Au piano, le son arrive d’un coup, '
          'puis s’éteint lentement, même si la touche reste enfoncée. À l’orgue, il arrive d’un coup, reste égal, '
          'et s’arrête dès qu’on lâche. Au violon, il monte doucement sous l’archet. À hauteur égale, cette forme '
          'suffit à distinguer les trois.'),
        p('Le module <b>générateur d’enveloppe</b> fabrique cette forme sous la forme d’une tension. Il reçoit la '
          '<b>porte</b> (5 V tant que la touche est enfoncée, 0 V sinon) et sort une <b>commande</b> de 0 à 5 V. '
          'Seul, il ne produit aucun son : il commande en général le VCA (chapitre 6). La façade du rack l’appelle '
          '<b>ADSR</b>, même si c’est une enveloppe AR.'),
        h2('Les mots, tels que le banc les mesure'),
        p('Le banc ouvre la porte (5 V) et la garde jusqu’à ce que la sortie ne bouge plus (60 s au plus), puis la '
          'referme. S’il y a un déclin, il joue une seconde note, coupée au sommet.'),
        table(['Mot', 'Ce que le banc mesure'], [
            ['<b>Repos</b>', 'La sortie avant d’ouvrir la porte.'],
            ['<b>Sommet</b>', 'La plus haute tension atteinte, porte ouverte.'],
            ['<b>Attaque</b>', 'De l’ouverture de la porte à l’instant où la sortie atteint le sommet à 5 % près '
                               '(5 % de la montée).'],
            ['<b>Déclin</b>', 'Du sommet à l’instant après lequel la sortie reste à moins de 5 % de la descente du '
                              'maintien. Il vaut 0 si la descente ne dépasse pas 5 % de la montée.'],
            ['<b>Maintien</b> (une tension)', 'La sortie à la fin d’une longue note.'],
            ['<b>Relâchement</b>', 'De la fermeture de la porte à l’instant après lequel il reste moins de 5 % de la '
                                   'descente à faire.'],
        ]),
        p('A, D, S, R sont les initiales anglaises : <i>attack, decay, sustain, release</i>. L’enveloppe <b>AR</b> '
          'n’a que l’attaque et le relâchement.'),
        calc('Un condensateur qui se charge ou se décharge à travers R, avec τ = R · C :',
             'reste à faire = e<sup>−t/τ</sup>     →     reste 5 % quand t = τ · ln 20 = 3,00 τ',
             'Tous les temps « à 5 % » du banc valent donc 3 τ.'),

        # ---- AR ----
        h2('L’enveloppe AR'),
        table(['En bref', ''], [['Entrée', 'porte'], ['Sortie', 'commande, 0 à 5 V'],
                                ['Valeurs d’origine', f'attaque {ms(AR["attaque"])}, relâchement {s_(AR["relachement"])}, '
                                                      f'sommet {volts(AR["sommet"])}'],
                                ['Pièces', '2 AOP audio, 1 diode, 2 résistances, 1 condensateur, 2 jacks'],
                                ['Puissance', si(AR['puissance_w'], 'W', 2)]], 'etroit'),
        figure(schema('attack_release', largeur_mm=165), 'Le montage d’exemple <b>Enveloppe AR</b>. La porte entre par JG, à gauche.'),
        composants('attack_release'),

        h3('La diode « idéale » : U2 et D1'),
        figure(schema('attack_release', fenetre=(0, -6, 20.6, 2.6), surligne=('U2', 'D1'), largeur_mm=95),
               'L’étage d’entrée, le même dans les deux enveloppes. Appelons X le point situé après la diode.'),
        p('Une diode ne laisse passer le courant que dans un sens : la porte pourra <b>charger</b> C1, mais pas le '
          'vider par ce chemin. Seule, elle prendrait environ 0,6 V au passage. Ici elle est placée <b>dans la boucle '
          'de réaction</b> de U2 : l’entrée « − » reprend la tension en X, après la diode. L’AOP monte sa sortie '
          'jusqu’à ce que X égale la porte. Il la monte donc à environ 5,6 V, et X vaut 5 V, comme la porte.'),
        p('Quand la porte retombe à 0 V, X est plus haut que la porte. La sortie de U2 part vers −12 V, la diode se '
          'bloque, et X est isolé de l’AOP.'),
        pourquoi('Ne pas mettre une diode seule',
                 'La charge s’arrêterait près de 4,4 V, et la fin de la montée passerait par R2, 47 fois plus grande '
                 'que R1. La documentation du mod relève alors une attaque de 115 ms au lieu de 29 ms.'),

        h3('La charge et la décharge : R1, R2, C1'),
        p('Porte ouverte, C1 se charge par R1 depuis X = 5 V. Attention : R2 relie aussi C1 à la porte, qui est alors '
          'à 5 V. R2 charge donc C1 en même temps : les deux résistances sont <b>en parallèle</b>. Le jack de la porte '
          'a en plus 1 kΩ en série. Seul le courant de R2 le traverse, mais il y perd un peu de tension : U2 recopie '
          'cette porte abaissée, et X est un peu sous 5 V au début. Le calcul complet donne :'),
        calc('τ<sub>A</sub> = C1 · R1 · (R2 + 1 kΩ) / (R1 + R2) = 1 µF · 10 k · 471 k / 480 k = 9,81 ms',
             f'attaque = 3,00 · τ<sub>A</sub> = 29,4 ms          banc : {ms(AR["attaque"])}'),
        p('R2 ne change presque rien ici (10 kΩ sans elle, 9,81 kΩ avec). Mais avec R2 = 47 kΩ, on a τ<sub>A</sub> = '
          f'8,42 ms et une attaque de 25,2 ms : le banc mesure {ms(variante("attack_release", R2=4.7e4)["attaque"])}. '
          'Régler le relâchement déplace un peu l’attaque.'),
        p('Porte fermée, la diode est bloquée. C1 n’a plus qu’un chemin : R2 (puis le 1 kΩ du jack) vers la porte, à '
          '0 V.'),
        calc('τ<sub>R</sub> = (R2 + 1 kΩ) · C1 = 471 kΩ · 1 µF = 0,471 s',
             f'relâchement = 3,00 · τ<sub>R</sub> = 1,411 s          banc : {virgule(AR["relachement"], 4)} s'),
        p('L’écart, 1 %, vient de D1. Bloquée, elle laisse encore fuir environ 15 nA vers la sortie de U2, à −12 V : '
          'ce petit courant aide C1 à se vider.'),
        figures(courbe([('', secondes(AR['ouverte'], facteur=1000))], 'temps (ms)', 'sortie (V)', 'Porte ouverte',
                       x=(0, 80), y=(0, 5.5), hauteur=42, reperes=[(AR['attaque'] * 1000, 'attaque')]),
                courbe([('', secondes(AR['fermee']))], 'temps (s)', 'sortie (V)', 'Porte fermée',
                       x=(0, 2.5), y=(0, 5.5), hauteur=42, reperes=[(AR['relachement'], 'relâchement')]),
                legende='Courbes mesurées par le banc. Les deux axes du temps n’ont pas la même échelle.'),
        h3('La sortie : U1'),
        p('U1 est monté en <b>suiveur</b> : sa sortie recopie la tension de C1 sans lui prendre de courant. Sans lui, '
          'l’entrée du module suivant (100 kΩ) viderait C1 en parallèle de R2, et les temps changeraient selon ce '
          'qu’on branche.'),

        # ---- ADSR ----
        h2('L’enveloppe ADSR à une seule porte'),
        table(['En bref', ''], [['Entrée', 'porte'], ['Sortie', 'commande, 0 à 5 V'],
                                ['Valeurs d’origine', f'attaque {ms(ADSR["attaque"])}, déclin {s_(ADSR["declin"])}, '
                                                      f'maintien {volts(ADSR["maintien"])}, relâchement '
                                                      f'{s_(ADSR["relachement"])}, sommet {volts(ADSR["sommet"])}'],
                                ['Pièces', '2 AOP audio, 1 diode, 3 résistances, 2 condensateurs, 2 jacks'],
                                ['Puissance', si(ADSR['puissance_w'], 'W', 2)]], 'etroit'),
        figure(schema('adsr', largeur_mm=165), 'Le montage d’exemple <b>Enveloppe ADSR</b>. C2 est un condensateur polarisé.'),
        composants('adsr'),
        p('L’étage d’entrée (U2, D1) et le suiveur de sortie (U1) sont ceux de l’enveloppe AR. Tout se joue entre les '
          'deux. Appelons <b>B</b> le point entre R1 et R2, et <b>C</b> le point entre R2 et R3, que U1 recopie.'),
        figure(schema('adsr', fenetre=(21, -3, 43, 5.6), surligne=('C2',), largeur_mm=105),
               'R2 et C2 sont en parallèle entre B et C ; R3 et C1, en parallèle entre C et la masse.'),

        h3('1. L’attaque : C2 court-circuite R2'),
        p('Au départ les deux condensateurs sont vides. La tension d’un condensateur ne peut pas sauter : C2, vide, '
          'vaut un fil au premier instant. Le courant de R1 le traverse et charge C1, sans passer par R2. Le même '
          'courant charge donc <b>C2 puis C1, en série</b> : ils reçoivent la même charge q, et U = q / C. Le plus '
          'petit prend la plus grande part des 5 V.'),
        calc('partage :  tension de C1 = 5 V · C2 / (C1 + C2) = 5 · 10 / 11 = 4,55 V',
             'capacité en série :  C1 · C2 / (C1 + C2) = 0,909 µF',
             'attaque ≈ 3 · R1 · 0,909 µF = 3 · 4,7 kΩ · 0,909 µF = 12,8 ms'),
        p(f'Le banc mesure un sommet de {volts(ADSR["sommet"])} et une attaque de {ms(ADSR["attaque"])}. Le sommet est '
          'plus bas que 4,55 V parce que R3 vide déjà C1 pendant que la charge s’achève : la sortie culmine vers '
          '23 ms, à 4,29 V, avant de redescendre.'),
        h3('2. Le déclin : C2 se charge'),
        p('Ensuite C2 se remplit et R2 reprend sa place. La tension aux bornes de C2 monte, celle du point C '
          'redescend d’autant. Vu depuis C, B est presque fixe (R1 est petite) : les deux condensateurs se '
          'comportent comme s’ils étaient en parallèle.'),
        calc('τ<sub>D</sub> = (R2 ∥ (R1 + R3)) · (C1 + C2) = 51,2 kΩ · 11 µF = 0,563 s',
             f'déclin = 3 · τ<sub>D</sub> = 1,69 s          banc : {s_(ADSR["declin"])}'),
        h3('3. Le maintien : un pont diviseur'),
        p('Quand plus rien ne bouge, aucun courant ne traverse les condensateurs. Il reste R1, R2 et R3 en série '
          'sous 5 V, et la sortie est la tension aux bornes de R3.'),
        calc('maintien = 5 V · R3 / (R1 + R2 + R3) = 5 · 100 / (4,7 + 100 + 100) = 2,443 V',
             f'banc : {virgule(ADSR["maintien"], 4)} V'),
        p('Le banc trouve 16 mV de plus. La cause est C2 : un condensateur polarisé <b>fuit</b>. Le modèle du mod lui '
          'donne 10 MΩ de fuite (I = 0,01 · C · V) et 0,1 µA de courant inverse de sa diode interne. Ces deux '
          'courants passent à côté de R2. Ajoutés au calcul du pont, ils donnent 2,459 V.'),
        h3('4. Le relâchement : C1 se vide seul'),
        p('Porte fermée, D1 se bloque. Plus aucun courant ne passe dans R1. C1 ne peut se vider que par R3.'),
        calc('τ<sub>R</sub> = R3 · C1 = 100 kΩ · 1 µF = 0,100 s',
             f'relâchement = 3 · τ<sub>R</sub> = 0,30 s          banc : {s_(ADSR["relachement"])}'),
        p('C2, lui, reste chargé. Ses deux bornes ne sont plus reliées qu’à travers R2 : il se vide dans cette boucle, '
          'avec τ\u00a0=\u00a0R2\u00a0·\u00a0C2\u00a0=\u00a0<b>1 s</b>, sans rien changer à la sortie.'),
        figures(courbe([('', secondes(ADSR['ouverte'], facteur=1000))], 'temps (ms)', 'sortie (V)', 'Attaque',
                       x=(0, 40), y=(0, 5), hauteur=42),
                courbe([('', secondes(ADSR['ouverte']))], 'temps (s)', 'sortie (V)', 'Déclin puis maintien',
                       x=(0, 3.5), y=(0, 5), hauteur=42, reperes=[(ADSR['declin'], 'fin du déclin')]),
                legende='Porte ouverte, mesurée par le banc : le début à gauche, la note entière à droite.'),
        figures(courbe([('depuis le maintien', secondes(ADSR['fermee'])),
                        ('depuis le sommet', secondes(ADSR['coupee']))],
                       'temps depuis la fermeture (s)', 'sortie (V)', 'Porte fermée', x=(0, 0.6), y=(0, 5),
                       largeur=178, hauteur=40),
                legende='Note longue ou note coupée au sommet : le relâchement a la même durée.'),
        h3('Rejouer vite'),
        p('Si vous rappuyez avant que C2 se soit vidé, il n’est plus un fil : le partage des 5 V laisse moins à C1, et '
          'le sommet est plus bas. Calcul du circuit, après une longue note :'),
        table(['Silence avant la note', '0,3 s', '1 s', '3 s'], [['Sommet', '2,8 V', '3,6 V', '4,2 V']], 'etroit'),
        attention('<b>Au rack, vous n’entendrez pas cet effet.</b> Le moteur de son ne simule pas le circuit : il '
                  'rejoue les courbes mesurées au banc. Une porte rouverte pendant le relâchement reprend la courbe '
                  'd’attaque à la tension où elle se trouve, et remonte à 4,3 V. La carte réelle, elle, monterait '
                  'moins haut.'),
        figure(meme_note(), 'La même touche de 0,5 s dans les deux enveloppes, rejouée par le moteur de son du mod. '
                            'L’AR tient 5 V puis traîne ; l’ADSR donne un coup, redescend, et s’arrête vite.'),
        pourquoi('Un condensateur polarisé pour C2',
                 '10 µF est une grosse valeur : en vrai, on prend d’ordinaire un condensateur électrolytique, petit et '
                 'bon marché, qui a un sens. Son « + » va du côté de B. Comme D1 ne laisse entrer le courant que par '
                 'B, B reste toujours au-dessus de C : C2 n’est jamais chargé à l’envers. L’éditeur accepte aussi un '
                 'condensateur ordinaire jusqu’à 10 µF ; il ne fuit pas.'),

        # ---- Construction et fiche ----
        h2('Construire les montages'),
        p('Sur une feuille vide, en technologie Audio, ouvrez <b>Montages d’exemple…</b> et dessinez <b>Enveloppe '
          'AR</b> ou <b>Enveloppe ADSR</b> (les gestes communs sont au chapitre 1). À la main, avancez dans cet '
          'ordre :'),
        *etapes('Posez le jack d’entrée (signal <b>porte</b>), U2 et D1. Fermez la boucle : la cathode de D1 revient '
                'sur l’entrée « − » de U2.',
                'Ajoutez R1, C1 et la masse. Pour l’AR, ajoutez R2 entre C1 et le jack d’entrée. Pour l’ADSR, ajoutez '
                'R2 et C2 en parallèle, puis R3 en parallèle de C1.',
                'Ajoutez le suiveur U1 et le jack de sortie (signal <b>commande</b>).'),
        p('Dans l’éditeur, le jack d’entrée envoie un <b>sinus</b> d’essai à 1 Hz entre 0 et 5 V, pas une vraie porte. '
          'À l’oscilloscope, la sortie doit monter avec lui et redescendre plus lentement. N’utilisez pas '
          '<b>Écouter</b> pour juger : une enveloppe varie trop lentement pour s’entendre. Seul le banc envoie une '
          'porte franche.'),
        h2('La fiche de mesures'),
        images(('fiche-ar', 'La fiche de l’enveloppe AR'), ('fiche-adsr', 'La fiche de l’enveloppe ADSR')),
        p('Le banc affiche <b>Module accepté : générateur d’enveloppe</b>, deux courbes (<b>Porte ouverte</b> et '
          '<b>Porte fermée</b>) et les lignes <b>Attaque</b>, <b>Déclin</b>, <b>Maintien</b>, <b>Relâchement</b>, '
          '<b>Repos</b>, <b>Sommet</b> et <b>Puissance</b>. Les valeurs attendues sont celles des tableaux « En '
          'bref ». En plus : Repos est pratiquement à 0 V ; en AR, Déclin vaut 0 s et Maintien égale Sommet (5 V). '
          'Pour l’ADSR, le graphique <b>Porte fermée</b> porte deux courbes : la fin d’une longue note et celle '
          'd’une note coupée au sommet.'),

        # ---- Réglages ----
        h2('Régler la forme'),
        table(['Pour obtenir…', 'Changez…', 'Résultat'], [
            ['Un son <b>percussif</b> (AR)', 'R1 = 1 kΩ, R2 = 100 kΩ', 'attaque 3 ms, relâchement 0,30 s'],
            ['Une <b>nappe</b> qui enfle (AR)', 'R1 = 100 kΩ, R2 = 1 MΩ', 'attaque 0,27 s, relâchement 2,9 s'],
            ['Un <b>orgue</b> (AR)', 'R1 = 1 kΩ, R2 = 47 kΩ', 'attaque 3 ms, relâchement 0,14 s'],
            ['Un coup puis un son faible (ADSR)', 'R2 = 220 kΩ', 'maintien 1,6 V, déclin 2,3 s'],
            ['Presque pas de déclin (ADSR)', 'R2 = 22 kΩ', 'maintien 3,95 V sous un sommet de 4,3 V'],
        ]),
        p('Ces durées sont mesurées au banc. Dans les deux tableaux suivants, une seule valeur change à la fois.'),
        table(['Enveloppe AR', 'Attaque', 'Relâchement'], ar_rangs, 'etroit'),
        table(['Enveloppe ADSR', 'Sommet', 'Maintien', 'Déclin', 'Relâchement'], adsr_rangs),
        p('R2 règle surtout le maintien et le déclin. R3 change à la fois le maintien et le relâchement. C1 règle le '
          'relâchement et l’attaque. C2 règle le déclin et le sommet. Dans l’AR, doubler C1 double les deux temps.'),
        h3('Un bouton de relâchement en façade'),
        p('Remplacez R2 de l’AR par un <b>potentiomètre</b> de 1 MΩ, curseur <code>W</code> relié à la broche 1. Il devient un '
          'bouton sur la façade du rack, et le module est remesuré quand vous le tournez.'),
        table(['Position', 'Résistance', 'Relâchement', 'Attaque'], pot, 'etroit'),
        p('Avec ce câblage, tourner le bouton vers le haut <b>raccourcit</b> la note.'),

        h2('En cas de refus au banc'),
        pannes(
            ('La sortie ne monte que de %1$s quand la porte s’ouvre : il faut au moins %2$s',
             'La montée reste sous 1 V : porte non reliée à U2, D1 à l’envers (ADSR), ou R3 bien plus petite que R1.',
             'Vérifiez le sens de D1 et les valeurs.'),
            ('Porte fermée, la sortie reste à %1$s au lieu de %2$s : ajoutez un chemin de décharge',
             'Il reste plus de 10 % de la montée après 60 s : R2 absente (AR) ou R3 absente (ADSR). La diode interdit '
             'tout retour par U2.', 'Posez la résistance qui vide C1.'),
            ('Aucun module n’a ces jacks (entrées : %1$s ; sortie : %2$s). Changez le signal d’un jack',
             'L’entrée n’est pas réglée sur <b>porte</b>, ou la sortie sur <b>commande</b>.',
             'Réglez le signal de chaque jack.'),
            ('Aucun jack de sortie : ajoutez-en un et choisissez son signal', 'Pas de jack en sortie.',
             'Ajoutez-le après U1.'),
        ),
        symptomes(
            ('Module AR accepté, mais attaque de 1,4 s et relâchement de 29 ms', 'D1 est montée à l’envers : C1 se '
             'charge par R2 et se vide par R1.', 'Retournez D1.'),
            ('Module ADSR accepté, mais maintien vers 4,2 V', 'C2 est monté à l’envers : sa diode interne conduit et '
             'court-circuite en partie R2.', 'Mettez son « + » du côté de R1.'),
        ),
    ]
