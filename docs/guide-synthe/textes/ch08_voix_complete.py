"""Chapitre 8 : la voix complète, jouée au clavier."""
import math

import dessins
from blocs import *
from facade import PATCHS, cordons, facade
from schemas import MESURES, VOIX, courbe, figures, si, virgule

MODULES = ('vco', 'vcf', 'vca', 'adsr')

# Relevé en jeu avec la voix du chapitre : touche, note, demi-tons depuis le do3, fréquence en hertz.
JOUEES = (('W', 'do3', 0, 262.73), ('C', 'mi3', 4, 331.18), ('B', 'sol3', 7, 394.00), ('N', 'la3', 9, 442.36),
          ('A', 'do4', 12, 526.23))
NOTES = [(touche, note, f'{virgule(hz, 5)} Hz', f'{virgule(261.6256 * 2 ** (n / 12), 5)} Hz',
          f'+{virgule(1200 * math.log2(hz / (261.6256 * 2 ** (n / 12))), 2)} cents') for touche, note, n, hz in JOUEES]


def ondes():
    """Trois périodes de la même note après le VCO, le VCF et le VCA."""
    v = VOIX['adsr']
    series = [(nom, [(i / 48.0, x) for i, x in enumerate(v[cle])])
              for nom, cle in (('après le VCO', 'vco'), ('après le VCF', 'vcf'), ('après le VCA', 'vca'))]
    return courbe(series, 'temps (ms)', 'tension (V)', largeur=178, hauteur=58, x=(0, 11.4), y=(-6, 6))


def enveloppe():
    v = VOIX['adsr']
    points = [(i * v['pas_s'] - 0.1, x) for i, x in enumerate(v['enveloppe'])]
    return courbe([('', points)], 'temps depuis l’appui (s)', 'commande (V)', largeur=178, hauteur=40,
                  x=(-0.1, 1.1), y=(0, 5), reperes=[(0.0, 'appui'), (0.4, 'courbes ci-dessus')])


def chapitre():
    patch = PATCHS['voix']
    puissance = sum(MESURES[m]['puissance_w'] for m in MODULES)
    reseau = 0.96 + puissance / 0.9
    suivi = patch['suivi']
    do = next(hz for t, _, hz in suivi if 0.2 <= t and hz)
    sol = next(hz for t, _, hz in suivi if 1.3 <= t and hz)

    return [
        h1(8, 'La voix complète, jouée au clavier'),
        p('Vous avez les quatre modules d’une <b>voix</b> de synthétiseur : le VCO (chapitre 4) donne la note, le VCF '
          '(chapitre 5) choisit le timbre, le VCA (chapitre 6) règle le volume, et l’enveloppe ADSR (chapitre 7) '
          'donne sa forme à chaque note. Ce chapitre les réunit et les joue.'),
        image('voix', 'La voix complète : rack, haut-parleurs et clavier'),
        h2('Le matériel'),
        table(['À préparer', 'Où'], [
            ['4 <b>Modules de rack</b> : VCO 1 V/octave, VCF passe-bas, VCA, enveloppe ADSR', 'chapitres 1 et 4 à 7'],
            ['Les blocs du tableau ci-dessous', 'recettes : chapitre 2 et JEI'],
            ['1 <b>Câble audio</b> (il ne s’use pas)', 'chapitre 2'],
        ]),
        dessins.tableau_blocs('voix'),
        h2('Le monde'),
        p('Le générateur, à gauche, alimente le rack par l’arrière à travers un disjoncteur de 16 A. Les '
          'haut-parleurs et le clavier ne prennent pas de courant : le câble audio les relie au rack, de bloc à bloc, '
          'à travers l’air.'),
        *plans('voix', {1: 'Vue de dessus (une seule couche)'}, hauteur=80),
        *etapes('Posez le <b>Rack de synthé</b> en regardant vers le nord : sa façade se tourne vers vous.',
                'Derrière lui, posez les câbles de cuivre, le disjoncteur et le générateur, comme sur le plan. '
                'L’arrivée de courant du rack est sa face arrière. Le disjoncteur a ses bornes devant et derrière : '
                'posez-le en regardant vers l’est ou vers l’ouest, dans l’axe de la ligne. Il est fermé à la pose. '
                'Laissez le générateur sur 12 V et chargez-le en charbon.',
                'Posez un <b>Haut-parleur</b> de chaque côté du rack, et le <b>Clavier</b> deux blocs devant.',
                'Câble audio en main, clic droit sur le rack, puis sur un haut-parleur. Recommencez pour le second '
                'haut-parleur et pour le clavier. La barre d’action répond <b>Haut-parleur relié au rack</b> ou '
                '<b>Clavier relié au rack</b>.',
                'Module en main, clic droit sur un emplacement libre de la façade : VCO en 1, VCF en 2, VCA en 3, '
                'ADSR en 4. Accroupi, main principale vide, un clic droit reprend un module.'),
        p('Un rack porte au plus 4 haut-parleurs et 1 clavier, à 16 blocs au plus. Il lui faut de 9 à 26 V à son '
          'entrée : en pratique 12 ou 24 V, jamais 48 V. Mesuré en jeu avec ce montage : 11,994 V au dos du rack.'),

        h2('La façade'),
        p('Clic droit sur le rack, main vide, pour ouvrir la façade. Tirez un cordon à la souris d’une prise à l’autre. '
          'Un clic droit sur une prise d’entrée retire son cordon. Une sortie peut alimenter plusieurs entrées ; une '
          'entrée ne prend qu’un cordon. Le panneau <b>ENTR.</b>, à gauche, a les prises du clavier ; la prise '
          '<b>SORTIE</b>, à droite, envoie le son aux haut-parleurs, et se règle avec son volume.'),
        figure(facade('voix'), 'Les six cordons de la voix et le réglage de coupure à +2 V.'),
        *etapes(*cordons('voix')),
        image('rack-voix', 'La façade branchée. En haut à droite, la puissance des modules ; sous « porte », la dernière '
              'note jouée.'),

        h2('Ce que transporte chaque cordon'),
        table(['Cordon', 'Signal', 'Pourquoi'], [
            ['Clavier, hauteur → VCO', 'Une tension continue, 1 V par octave : 0 V au do du milieu (Do3), '
             '+1/12 V par demi-ton.', 'La touche choisit la note.'],
            ['VCO → VCF', 'Audio : un triangle de ±5 V.', 'La source du son : la note et ses harmoniques.'],
            ['VCF → VCA', 'Audio : le même son, dont les harmoniques aigus sont réduits.', 'Le timbre est réglé avant '
             'le volume.'],
            ['Clavier, porte → ADSR', 'Porte : 5 V touche enfoncée, 0 V sinon.', 'L’enveloppe sait quand la note '
             'commence et finit.'],
            ['ADSR → VCA, commande', 'Commande : de 0 à 4,3 V, la forme de la note.', 'Le VCA multiplie le son par '
             'cette forme. À 0 V, il se tait (−75 dB).'],
            ['VCA → SORTIE', 'Audio : au plus 3,5 V de crête ici.', 'Vers les haut-parleurs.'],
        ]),
        p('La porte n’est pas reliée au VCO : il oscille sans arrêt. C’est le VCA, commandé par l’enveloppe, qui le '
          'fait taire entre les notes. La hauteur reste à sa dernière valeur quand vous lâchez la touche : la fin de la '
          'note reste juste.'),
        h3('Le réglage de coupure : +2 V'),
        p('L’entrée de hauteur du VCF n’a pas de cordon : un bouton apparaît au-dessus d’elle. Montez-le à <b>+2 V</b> '
          '(glissez vers le haut, ou molette ; avec Maj, plus fin ; double-clic : retour à 0 V). La hauteur s’aimante '
          'au demi-ton, et le jeu affiche la note de la tension : <b>Do5</b> pour +2 V.'),
        calc('coupure à 0 V : 339 Hz     → elle double à chaque volt',
             'coupure à +2 V : 339 × 2 × 2 ≈ 1 360 Hz          banc : 1 361 Hz'),
        p('À 0 V, la coupure de 339 Hz est à peine au-dessus du do du milieu (262 Hz) : tous les harmoniques sont '
          'affaiblis, et le son est sourd. À +2 V, les premiers harmoniques passent. Montez le bouton pour un son '
          'clair, baissez-le pour un son étouffé.'),

        h2('Tester module par module'),
        p('Si la voix reste muette, déplacez seulement le cordon de la prise <b>SORTIE</b>, de gauche à droite. Tirez '
          'de la sortie d’un module vers SORTIE : le nouveau cordon remplace l’ancien. Baissez d’abord le volume.'),
        table(['SORTIE branchée sur…', 'Vous devez entendre', 'Sinon, vérifiez'], [
            ['1 · VCO', 'Un son continu, sans toucher au clavier. Sa hauteur suit les touches.',
             'haut-parleur, courant, cordon de hauteur'],
            ['2 · VCF', 'Le même son, plus doux. Le bouton de coupure le change.', 'cordon audio, bouton'],
            ['3 · VCA', 'Une note seulement quand une touche est enfoncée.', 'cordons de porte et de commande'],
        ]),
        p('Branchée sur l’ADSR, la sortie ne fait pas de son : une commande est trop lente pour l’oreille. Au plus, un '
          'léger choc au début de la note.'),

        h2('Suivre la note d’un module à l’autre'),
        p('Les courbes suivantes viennent du moteur de son du mod : le do du milieu, 0,4 s après l’appui, pendant le '
          'déclin. Le bouton du filtre est à +2 V : la coupure vaut donc 1 361 Hz.'),
        figures(ondes(), legende='Le triangle du VCO, adouci par le VCF, puis réduit par le VCA.'),
        p('Le VCO donne ±5,0 V. Le VCF, dont la coupure est cinq fois plus haute que la note, garde la fondamentale et '
          'affaiblit les harmoniques : les pointes du triangle s’arrondissent, la crête tombe à ±4,4 V, et le signal prend un '
          'léger retard. Le VCA multiplie par un gain d’environ 0,19 par volt de '
          'commande. L’enveloppe vaut alors 3,4 V :'),
        calc('gain ≈ 0,19 × 3,4 = 0,65          4,4 V × 0,65 ≈ 2,9 V de crête          mesuré : 2,8 V'),
        figure(enveloppe(), 'La commande de l’ADSR, sur une figure à part : elle varie bien plus lentement que le '
                            'son. La touche reste enfoncée 0,5 s.'),
        p('Le rack entier, rejoué par le mod avec le branchement et le bouton à +2 V, donne '
          f'<b>{virgule(do, 4)} Hz</b> au do et <b>{virgule(sol, 3)} Hz</b> au sol, sept demi-tons plus haut (le calcul '
          f'donne 262,7 × 2<sup>7/12</sup> = 393,6 Hz). La crête en sortie est de '
          f'<b>{virgule(patch["crete_v"], 3)} V</b>, volume au maximum.'),

        h2('La puissance'),
        table(['Module', 'Puissance prise aux rails ±12 V'],
              [[nom, si(MESURES[m]['puissance_w'], 'W', 3)] for nom, m in
               (('VCO', 'vco'), ('VCF', 'vcf'), ('VCA', 'vca'), ('ADSR', 'adsr'))]
              + [['<b>Total</b>', f'<b>{si(puissance, "W", 3)}</b>']], 'etroit'),
        p('Le rack a un seul convertisseur ±12 V, qui donne 12 W au plus aux modules. Il a des pertes : 0,96 W à vide, '
          'et un rendement de 90 % sur le reste. À partir de 9 V d’entrée :'),
        calc(f'P<sub>réseau</sub> = 0,96 W + {virgule(puissance, 3)} W / 0,9 = {virgule(reseau, 4)} W',
             f'sous 12 V : I = {virgule(reseau, 4)} W / 12 V = {virgule(reseau / 12 * 1000, 4)} mA',
             'mesuré en jeu : 1,585 W et 132,1 mA sous 11,994 V'),
        p(f'Il reste {virgule(12 - puissance, 3)} W de marge. La place manque avant la puissance : une voix occupe '
          '4 des 8 emplacements, le rack loge donc deux voix. Mais la prise SORTIE ne prend qu’un cordon et il n’y a '
          'pas de mélangeur : on n’entend qu’une voix à la fois.'),

        h2('Le clavier'),
        p('Le bloc <b>Clavier</b> se relie avec le câble audio, comme un haut-parleur. Un clic droit dessus, sans le '
          'câble en main, ouvre son écran. La première ligne doit dire <b>Relié à un rack</b>.'),
        image('clavier', 'L’écran du clavier en AZERTY, octave 0. La touche N tient un la3.'),
        p('L’écran montre 29 touches, d’un do à un mi. Jouez à la souris (vous pouvez glisser d’une touche à l’autre) '
          'ou avec le clavier de l’ordinateur. Le jeu utilise la <b>position</b> des touches, et écrit sur chaque '
          'touche du piano le nom de la vôtre. En AZERTY :'),
        table(['Octave', 'Touches blanches (do, ré, mi…)', 'Touches noires'], [
            ['du bas (à partir du do de gauche)', 'W X C V B N , ; : !', 'S D, puis G H J, puis L M'],
            ['du haut (une octave plus haut)', 'A Z E R T Y U I O P', 'é &quot;, puis ( - è, puis ç à'],
        ]),
        table(['Touche', 'Note', 'Mesuré en jeu', 'Idéal', 'Écart'], NOTES, 'etroit'),
        ul('Les flèches <b>←</b> et <b>→</b>, ou les deux boutons, changent d’octave, de −4 à +4. L’octave 0 '
           'commence au do du milieu. Aux octaves +3 et +4, les touches au-delà de +5 V sont grisées et muettes.',
           '<b>Une note à la fois.</b> La dernière touche enfoncée gagne. Quand vous la lâchez, la précédente encore '
           'tenue reprend sans rouvrir la porte : l’enveloppe ne repart pas.',
           'Échap ferme l’écran. Fermer, s’éloigner, mourir ou quitter lâche la touche.',
           '<b>Un seul joueur à la fois</b> par clavier. Un autre reçoit <b>Ce clavier est occupé</b>.'),
        h3('Qui entend quoi'),
        p('Tous les joueurs à moins de 24 blocs d’un haut-parleur relié entendent le rack. Le volume baisse avec la '
          'distance, et suit le curseur <b>Blocs musicaux</b> des options. Chaque ordinateur calcule le son ; il en '
          'calcule 4 racks au plus, les plus proches. La documentation du mod mesure, de la touche au son, environ '
          '85 ms chez celui qui joue et 195 ms chez un autre joueur.'),
        astuce('Pour faire bouger le timbre avec la note ou avec l’enveloppe, reliez la hauteur du clavier ou la sortie '
               'de l’ADSR à l’entrée de hauteur du VCF : voyez le chapitre 10.'),

        h2('En cas de panne'),
        p('La façade affiche en bas son message le plus grave ; survolez-le pour les lire tous.'),
        pannes(
            ('Pas de courant', 'Entrée du rack sous 9 V : générateur vide, disjoncteur ouvert, câble absent. Ou '
             'au-dessus de 26 V : le rack se coupe.', 'Vérifiez la ligne derrière le rack, et le 12 V du générateur.'),
            ('Aucun haut-parleur relié', 'Pas de câble audio vers un haut-parleur.', 'Reliez-en un.'),
            ('Rien n\'est branché à la sortie', 'Pas de cordon sur la prise SORTIE.', 'Tirez la sortie du VCA vers elle.'),
            ('Aucun clavier relié (%s). Reliez un bloc clavier à ce rack avec le câble audio. La prise se branche déjà.',
             'Bulle d’une prise du clavier.', 'Reliez un clavier.'),
            ('Rails en surcharge : %s demandés, %s au plus', 'Les modules demandent plus de 12 W.',
             'Retirez un module.'),
        ),
        p('En posant le câble audio :'),
        pannes(
            ('Trop loin : le câble porte à 16 blocs au plus', 'Plus de 16 blocs.', 'Rapprochez le bloc.'),
            ('Ce clavier est déjà relié à un autre rack', 'Il appartient à un autre rack.',
             'Détachez-le d’abord : mêmes deux clics sur l’autre rack.'),
            ('Ce rack a déjà un clavier', 'Un clavier par rack.', 'Détachez l’ancien.'),
        ),
        symptomes(
            ('Silence, aucun message', 'Volume du rack ou des Blocs musicaux à zéro ; aucune touche enfoncée ; cordon '
             'de porte ou de commande absent ; vous êtes à plus de 24 blocs.', 'Testez avec SORTIE sur le VCO.'),
            ('Le clavier reste muet', 'Écran : « Aucun rack relié », ou cordons du clavier absents.',
             'Reliez le clavier ; vérifiez ENTR. haut. et porte.'),
            ('La note ne s’arrête pas', 'Porte A, porte B ou un bouton ouvre l’enveloppe ; ou SORTIE est restée sur le '
             'VCO ou le VCF.', 'Branchez SORTIE sur le VCA et la porte sur le clavier.'),
            ('Toutes les notes sont identiques', 'Pas de cordon entre clavier, hauteur et VCO.', 'Ajoutez-le.'),
            ('La note est fausse d’une octave ou plus', 'Octave du clavier changée ; VCO modifié (C1).',
             'Revenez à l’octave 0.'),
            ('Le son est très sourd', 'Coupure du filtre à 0 V ou moins.', 'Montez le bouton à +2 V.'),
            ('Deux notes jouées de suite n’en font qu’une', 'La première touche est encore tenue : la porte ne se '
             'referme pas entre les deux.', 'Lâchez une touche avant d’enfoncer la suivante.'),
        ),
    ]
