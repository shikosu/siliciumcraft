"""Chapitre 9 : le convertisseur et le séquenceur."""
import dessins
from blocs import (astuce, attention, calc, etapes, figure, h1, h2, h3, image, images, p, pannes, plans, pourquoi,
                   symptomes, table, ul)
from facade import cordons, facade
from schemas import MESURES, composants, courbe, figures, schema, si, virgule

SUITE = [0, 4, 5, 7, 15, 11, 10, 8]
NOTES = ['do', 'do#', 'ré', 'ré#', 'mi', 'fa', 'fa#', 'sol', 'sol#', 'la', 'la#', 'si']
F0 = 261.6256


def nom(demi_tons):
    return f'{NOTES[demi_tons % 12]}{3 + demi_tons // 12}'


def johnson():
    """Les huit états du compteur : (Q0, Q1, Q2, Q3)."""
    etat, tous = (0, 0, 0, 0), []
    for _ in range(8):
        tous.append(etat)
        etat = (1 - etat[3],) + etat[:3]
    return tous


def suite(poids):
    return [sum(q * w for q, w in zip(etat, poids)) for etat in johnson()]


def escalier():
    points = []
    for i, n in enumerate(SUITE + SUITE[:1]):
        points += [(0.25 * i, n / 12), (0.25 * (i + 1), n / 12)]
    return points


def porte():
    """Le conducteur 8, tel que la carte le publie à chaque tick : 2 ticks à 1, 3 ticks à 0."""
    points = []
    for i in range(9):
        t = 0.25 * i
        points += [(t, 5), (t + .1, 5), (t + .1, 0), (t + .25, 0)]
    return points


def chapitre():
    m = MESURES['converter']
    assert suite((4, 1, 2, 8)) == SUITE
    lignes = []
    for i, (etat, n) in enumerate(zip(johnson(), SUITE), 1):
        code = 4 * n
        lignes.append((str(i), ' '.join(map(str, etat)), str(n), nom(n), f'{code} = <code>{code:08b}</code>',
                       f'{virgule(code / 48, 4)} V', f'{virgule(F0 * 2 ** (n / 12), 4)} Hz'))
    autres = []
    for poids, idee in (((4, 1, 2, 8), 'la carte de ce chapitre'), ((3, 4, 8, 0), 'do mineur, avec un sol# de passage'),
                        ((12, 3, 0, 0), 'basse à l’octave'), ((7, 8, 0, 16), 'grands sauts')):
        autres.append((' / '.join(map(str, poids)), ' '.join(map(str, suite(poids))), idee))
    return [
        h1(9, 'Convertisseur et séquenceur'),
        p('Jusqu’ici, vous jouiez au clavier. Dans ce chapitre, vos <b>portes logiques</b> jouent à votre place : une '
          'carte compte les pas, envoie un nombre sur un bus, et un module <b>convertisseur</b> en fait la tension de '
          'hauteur du VCO. C’est la rencontre des deux moitiés du mod.'),
        image('sequenceur', 'Le séquenceur monté : la carte logique, le bus de 16 bits, le rack et son haut-parleur.'),
        dessins.flux([['*Carte séquenceur', 'bits 0 à 7', '*Convertisseur', 'hauteur', 'VCO'],
                      ['*Carte séquenceur', 'bit 8', 'Prise porte A', 'porte', 'Enveloppe']]),
        p('Il vous faut la voix du chapitre 8, un module de plus, et trois portes inventées : <b>NON</b>, <b>ET</b> et '
          '<b>bascule D</b>.'),

        h2('Le convertisseur 8 bits'),
        table(['En bref', ''], [
            ('Entrées', '8 entrées logiques D0 à D7, lues sur le bus (pas de jack d’entrée)'),
            ('Sortie', f'hauteur, de 0 à {virgule(m["plein"], 3)} V'),
            ('Un pas', '1/48 V : un demi-ton vaut 4 pas'),
            ('Puissance', si(m['puissance_w'], 'W', 2)),
        ], 'etroit'),
        figure(schema('converter'), 'Le convertisseur : une échelle R-2R (à gauche) et un AOP de gain 16/15 (à droite).'),
        composants('converter'),

        h3('L’échelle R-2R : chaque bit pèse deux fois le précédent'),
        p('Chaque entrée vaut 0 V ou 5 V et arrive par 200 kΩ (2R). Entre deux entrées, il y a 100 kΩ (R). En regardant '
          'vers la gauche depuis n’importe quel nœud, on voit toujours 2R : au premier nœud, RT vaut 2R ; en parallèle '
          'avec RA0, cela fait R ; plus RB1, cela refait 2R, et ainsi de suite.'),
        p('Un bit allumé donne donc, sur son nœud, un générateur équivalent (Thévenin). Chaque nœud traversé vers la '
          'droite divise encore cette tension par 2. D7, le plus proche de la sortie, apporte 5/2 V ; D6 apporte 5/4 V ; '
          'D0 apporte 5/256 V. Par superposition, pour un nombre N de 0 à 255 :'),
        calc('V(échelle) = 5 V × N / 256', 'un pas = 5/256 = 19,53 mV'),
        h3('L’AOP : tomber juste sur les demi-tons'),
        p('Un demi-ton vaut 1/12 V, soit 83,33 mV. Avec des pas de 19,53 mV, il en faudrait 4,27 : toutes les notes '
          'seraient fausses. L’AOP U1, monté en amplificateur non inverseur, corrige l’échelle. Son entrée ne prend '
          'presque aucun courant : il ne charge donc pas l’échelle.'),
        calc('gain = 1 + RF/RG = 1 + 1 kΩ / 15 kΩ = 16/15',
             'un pas = 5/256 × 16/15 = 1/48 V = 20,83 mV      donc 1 demi-ton = 4 pas',
             f'mesuré par le banc, bit 0 : {virgule(m["bits"][0] * 1000, 4)} mV ; pleine échelle : {virgule(m["plein"], 4)} V '
             f'(théorie : 255/48 = {virgule(255 / 48, 4)} V)'),
        pourquoi('Ne pas faire un pas par demi-ton',
                 'Ce serait plus simple : le nombre serait directement la note. Mais 255 demi-tons font 255/12 = 21,3 V. '
                 'Avec une alimentation de ±12 V, l’AOP ne peut pas les donner. À 4 pas par demi-ton, 8 bits couvrent '
                 '5,3 octaves, et les bits 0 et 1 restent libres pour désaccorder par quarts de demi-ton.'),
        h3('La fiche de mesures'),
        image('fiche-convertisseur', 'Les mesures du convertisseur au banc de test.', 'ecran'),
        table(['Ligne', 'Ce qu’elle veut dire', 'Valeur'], [
            ('Bits', 'nombre d’entrées logiques : 8 ou 16', '8'),
            ('Pas', 'hauteur moyenne d’une marche', '20,83 mV'),
            ('Code 0', 'tension quand tous les bits sont à 0 ; l’idéal est 0 V', f'{virgule(m["zero"] * 1e6, 3)} µV'),
            ('Pleine échelle', 'tension quand tous les bits sont à 1', f'{virgule(m["plein"], 4)} V'),
            ('Erreur INL', 'écart maximal avec la droite idéale ; 1 LSB = un pas. S’il n’est pas nul, 100 kΩ et 200 kΩ sont '
             'sans doute inversés quelque part : le banc accepte quand même', '0,0 LSB'),
            ('Erreur DNL', 'écart maximal d’une seule marche avec un pas', '0,0 LSB'),
            ('Établissement', 'temps pour atteindre la nouvelle tension', si(m['etablissement'], 's', 4)),
        ]),
        p(f'La fiche arrondit : l’erreur INL vaut {virgule(m["inl"], 1)} pas, soit 0,05 cent. Personne ne peut '
          'l’entendre. En jeu, les 50 Ω de sortie de la carte, '
          'en série avec les 200 kΩ, coûtent au plus 1,6 cent.'),
        pannes(
            ('Un convertisseur demande 8 ou 16 entrées logiques, ce schéma en a %1$s',
             'il manque une entrée, ou il y en a une de trop', 'posez exactement D0 à D7'),
            ('Le bit %1$s pèse %2$s, pas plus que %3$s (%4$s) : échangez-les ou corrigez leurs résistances',
             'deux entrées croisées, ou une résistance très fausse (1 MΩ, 20 kΩ)', 'les bits sont rangés par nom : D0 est le plus loin de l’AOP'),
            ('Le bit %1$s ne fait pas monter la sortie (il ajoute %2$s) : vérifiez son câblage',
             'entrée non reliée, ou reliée à la masse', 'suivez le fil de cette entrée jusqu’à son nœud')),

        h2('Le compteur de Johnson'),
        p('Il faut huit pas, donc huit états. Un compteur binaire demanderait des portes OU exclusif. Un <b>compteur de '
          'Johnson</b> n’a besoin que de quatre bascules D en file : à chaque front d’horloge, chaque bascule copie la '
          'précédente, et la première reçoit l’<b>inverse</b> de la dernière. Les 1 entrent un par un, puis les 0.'),
        image('sequenceur-logique', 'La carte dans l’éditeur logique, au pas 4. La sortie N vaut 0x011C : le code 0x1C = 28 '
              '(7 demi-tons) et la porte, bit 8.'),
        table(['Élément', 'Rôle'], [
            ('Quartz 4 Hz', 'l’horloge : un front montant toutes les 250 ms, un pas par front montant'),
            ('4 bascules D (Q0 à Q3)', 'la file ; elle retient l’état'),
            ('Porte NON', 'renvoie l’inverse de Q3 à l’entrée'),
            ('Porte ET avec RUN', 'RUN à 0 : la file se remplit de zéros. Après quatre pas, il ne reste que le do3, répété '
             'toutes les 250 ms : l’horloge bat toujours, donc RUN ne coupe pas le son'),
            ('Éclateur 16 bits, retourné', 'range les fils sur le bus ; les conducteurs inutiles sont à 0'),
        ]),
        attention('<b>Démarrez avec RUN à 0.</b> À la mise sous tension, une bascule ne vaut ni 0 ni 1 : elle vaut '
                  '<b>X</b>, indéterminé. L’inverse de X est X. Avec RUN déjà à 1, les X tournent donc en rond sans fin, et '
                  'le rack, qui les lit comme des 0, répète le do3. RUN à 0 pendant quatre pas (1 s) remplit la file de '
                  'zéros. Faites de même après une coupure de courant.'),
        p('Il n’y a pas de table de notes. Chaque bascule <b>pèse</b> un nombre de demi-tons, selon le conducteur du bus '
          'où on la branche. Comme un demi-ton vaut 4 pas, le conducteur 2 vaut 1 demi-ton, le 3 en vaut 2, le 4 en vaut '
          '4, le 5 en vaut 8, le 6 en vaut 16 et le 7 en vaut 32.'),
        table(['Bascule', 'Conducteur du bus', 'Poids dans le code', 'Demi-tons'], [
            ('Q0', '4', '16', '4'), ('Q1', '2', '4', '1'), ('Q2', '3', '8', '2'), ('Q3', '5', '32', '8'),
            ('Horloge', '8', '—', 'porte de l’enveloppe'),
        ], 'etroit'),
        table(['Pas', 'Q0 Q1 Q2 Q3', 'Demi-tons', 'Note', 'Code', 'Tension', 'Fréquence idéale'], lignes),
        figures(courbe([('', escalier())], 'temps (s)', 'hauteur (V)', 'Sortie du convertisseur (calculée)', y=(-.1, 1.4)),
                courbe([('', porte())], 'temps (s)', 'porte (V)', 'Conducteur 8 du bus : la porte (calculée)', y=(-.5, 5.5)),
                legende='La hauteur change au front montant de l’horloge, au moment même où la porte s’ouvre : chaque pas '
                        'relance l’enveloppe. La porte reste ouverte 100 ms sur 250.'),
        astuce('Un front d’horloge doit changer la note et ouvrir la porte <b>ensemble</b>. Si vous prenez l’inverse de '
               'l’horloge pour la porte, chaque note démarre avec la hauteur de la précédente, puis saute.'),

        h2('Fabriquer la carte'),
        *etapes(
            'À l’<b>Établi logique</b>, suivez l’image. Posez les quatre bascules de gauche à droite : U3 porte Q0, U4 Q1, '
            'U5 Q2 et U6 Q3. Reliez chaque sortie Q à l’entrée D suivante.',
            'Ajoutez le NON (U1), de Q3 vers le ET (U2). L’autre entrée du ET reçoit <code>RUN</code> ; sa sortie va sur '
            'l’entrée D de U3.',
            'Posez un <b>Quartz</b> (Y1), fréquence 4 Hz, et reliez-le aux quatre entrées d’horloge, marquées d’un triangle. '
            'Mettez une <b>Étiquette</b> <code>clk</code> sur ce fil.',
            'Posez un <b>Éclateur</b> et retournez-le avec <code>F</code>. Largeur : 16. Tranches : '
            '<code>4, 2, 3, 5, 8, 1:0, 7:6, 15:9</code>. Une broche par tranche, de haut en bas : dans cet ordre, les fils ne '
            'se croisent pas.',
            'Reliez les tranches 4, 2, 3 et 5 à Q0, Q1, Q2 et Q3. Sur la tranche 8, posez une seconde étiquette '
            '<code>clk</code> : même nom, même fil. Sur les trois dernières, posez des <b>Constantes</b> de valeur 0, larges '
            'de 2, 2 et 7 bits.',
            'De l’autre côté, reliez le bus à une <b>Sortie</b> de 16 bits, <code>N</code>.',
            'Ouvrez <b>Broches</b> et vérifiez : <code>RUN</code> à <b>gauche</b>, au rang 0, le seul que la redstone lit ; '
            '<code>N</code> à <b>droite</b>, à partir du rang 0. Enregistrez.',
            'Fabriquez la carte avec la chaîne habituelle (presse, gravure, perçage, soudure).'),

        h2('Monter le séquenceur'),
        dessins.tableau_blocs('sequenceur'),
        *plans('sequenceur', {1: 'Le montage, vu de dessus'}, hauteur=70),
        *etapes(
            'Posez le rack en (5 ; 0), en vous tenant au sud : sa façade vous regarde.',
            'Posez la carte en (3 ; 0), façade au sud elle aussi. Entre les deux, en (4 ; 0), posez un <b>Câble de bus '
            '16 bits</b> : il touche la droite de la carte et la gauche du rack.',
            'Derrière, au nord, posez les câbles de cuivre de (2 ; −1) à (5 ; −1). La carte et le rack prennent leur '
            'courant dans le dos.',
            'Posez le disjoncteur en (1 ; −1), en regardant vers l’est ou vers l’ouest : ses bornes sont devant et derrière. '
            'Puis un câble en (0 ; −1), et le générateur en (0 ; 0), laissé sur 12 V.',
            'Posez un levier au sol en (2 ; 0), contre la gauche de la carte : c’est RUN. Laissez-le à 0.',
            'Posez le haut-parleur en (6 ; 0) et reliez-le au rack avec le câble audio.'),
        attention('Le rack lit le bus sur sa gauche, sa droite, son dessus et son dessous. <b>Jamais</b> devant (la façade) '
                  'ni derrière (l’alimentation).'),
        table(['Mesuré en jeu', 'Tension', 'Courant', 'Puissance prise au réseau'], [
            ('Rack (modules : 601 mW)', '11,991 V', '135,8 mA', '1,628 W'), ('Carte', '11,995 V', '7,0 mA', '0,084 W'),
        ], 'etroit'),

        h2('Brancher la façade'),
        figure(facade('sequenceur'), 'La voix du chapitre 8, avec le convertisseur en emplacement 5. Le clavier n’est plus branché.'),
        ul(*cordons('sequenceur')),
        ul('<b>Convertisseur</b> : son sélecteur indique les conducteurs lus. Laissez <b>0–7</b>. Clic, clic droit ou '
           'molette pour passer à 8–15, 16–23 ou 24–31.',
           '<b>Porte A</b> : son sélecteur est sur <b>8</b> à la pose. C’est le conducteur de l’horloge.',
           'Bouton de hauteur du VCF : +2 V, comme au chapitre 8.'),
        image('rack-sequenceur', 'La façade en jeu, au pas 4 : le voyant de la porte A est à 1 et le convertisseur lit 0x1C.',
              'ecran'),
        p('Attendez une seconde, puis actionnez le levier (RUN à 1) : la mélodie démarre. En jeu, les 25 notes relevées sur '
          'le bus sont justes, à raison de 5 ticks par pas et 2 s par tour. Jouée par le moteur de son du mod, la suite donne 263, 331, 351, 394, '
          '626, 497, 469 et 417 Hz. L’écart avec les fréquences idéales vient du VCO (chapitre 4) : 7 à 10 cents, presque '
          'le même pour toutes les notes. L’air entier est un peu haut, mais il reste juste.'),

        h2('Choisir le tempo'),
        p('Une carte change ses sorties au plus une fois par tick, soit toutes les 50 ms. Un pas doit donc durer un nombre '
          '<b>entier</b> de ticks, sinon les pas sont inégaux et la musique boite.'),
        table(['Quartz', 'Pas', 'Ticks', 'Tempo, 4 pas par temps', 'Tempo, 2 pas par temps'], [
            ('10 Hz', '100 ms', '2', '150', '300'), ('5 Hz', '200 ms', '4', '75', '150'),
            ('4 Hz', '250 ms', '5', '60', '120'), ('2,5 Hz', '400 ms', '8', '37,5', '75'),
            ('2 Hz', '500 ms', '10', '30', '60'),
        ]),
        calc('pas = 1/f(quartz)      ticks = pas / 50 ms      tempo = 60 / (pas × nombre de pas par temps)',
             'exemple : 4 Hz → 250 ms → 5 ticks → 60 / (0,25 × 4) = 60 temps par minute'),
        astuce('À 5 ticks, l’horloge reste haute 125 ms, soit 2 ticks et demi. Le bus ne suit que les ticks entiers : la porte '
               'dure 2 ticks à chaque note, puis reste fermée 3 ticks. Avec un pas pair (2, 4, 8 ou 10 ticks), elle est '
               'ouverte exactement la moitié du temps.'),

        h2('Changer la mélodie'),
        p('Gardez le compteur et changez seulement les conducteurs. Avec des poids a, b, c, d pour Q0 à Q3, la suite est :'),
        calc('0 → a → a+b → a+b+c → a+b+c+d → b+c+d → c+d → d → 0'),
        p('Une bascule peut piloter plusieurs conducteurs : reliée aux conducteurs 2 et 3, elle pèse 1 + 2 = 3 demi-tons. '
          'Mais un conducteur n’accepte qu’<b>une</b> source : deux bascules ne peuvent pas partager le même.'),
        table(['Poids Q0 / Q1 / Q2 / Q3', 'Suite, en demi-tons', 'Idée'], autres),
        p('Seule la première ligne a été jouée ; les autres sont calculées. Pour monter toute la mélodie, reliez à une '
          'constante 1 un conducteur libre : le conducteur 6, par exemple, ajoute 16 demi-tons. On ne peut pas la '
          'descendre ainsi : le code 0 donne déjà 0 V.'),
        h3('Plusieurs voix sur un même bus'),
        p('Un convertisseur peut commencer au conducteur 0, 8, 16 ou 24. Un <b>Câble de bus 32 bits</b> porte donc deux '
          'voix avec leurs portes : la première sur 0–7 et 8, la seconde sur 16–23 et 24. Comme un rack n’a qu’une sortie de '
          'son, la seconde voix va dans un second rack, sur le même bus : réglez-y le convertisseur sur 16–23 et la porte A '
          'sur 24.'),

        h2('En cas de panne'),
        symptomes(
            ('Une seule note, qui se répète', 'RUN est à 0 : le compteur est vide mais l’horloge bat', 'actionnez le levier ; vérifiez que RUN est au rang 0 à gauche'),
            ('Aucun son, voyant A éteint', 'porte A sur un autre conducteur, ou carte sans courant', 'sélecteur A sur 8 ; ouvrez la carte : elle doit indiquer « En marche »'),
            ('Le sélecteur affiche des Z', 'rien ne pilote ces conducteurs', 'le câble de bus doit toucher la face de sortie de la carte et un côté du rack'),
            ('Le sélecteur affiche des X', 'bascules jamais mises à zéro, ou conflit', 'mettez RUN à 0 pendant une seconde, puis à 1 ; sinon, cherchez deux sorties sur le même conducteur'),
            ('Les notes sont fausses, mais régulières', 'bits décalés ou croisés', 'comparez chaque bascule au tableau des poids'),
            ('Le rythme boite', 'pas qui n’est pas un multiple de 50 ms', 'choisissez un quartz du tableau des tempos')),
        pannes(('Conducteurs %s du bus : %s. Z : rien ne pilote. X : indéterminé ou conflit. Ces bits valent 0. Molette, clic ou flèches pour changer.',
                'infobulle du sélecteur du convertisseur', 'elle montre les bits lus : comparez-les au code attendu'),
               ('Conflit de bus : une autre sortie impose le niveau contraire', 'écran de la carte : deux cartes pilotent le même conducteur', 'séparez les bus ou changez le brochage')),
    ]
