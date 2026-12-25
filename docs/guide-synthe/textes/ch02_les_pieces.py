"""Chapitre 2 : recettes, chaîne des puces et comptes de pièces."""
import math

from blocs import *
from dessins import flux
from schemas import MONTAGES, NOMS, total

VOIX_COMPLETE = ['vco', 'vcf', 'vca', 'adsr']
COLONNES = [('relaxation', 'Osc.'), ('vco', 'VCO'), ('vcf', 'VCF'), ('vcf_resonant', 'VCF rés.'),
            ('vcf_jfet', 'VCF JFET'), ('vca', 'VCA'), ('attack_release', 'AR'), ('adsr', 'ADSR'), ('converter', 'CNA'),
            ('tambour', 'Tamb.'), ('grosse_caisse', 'Gr. c.')]

# Surfaces et rendement d'une puce analogique (DieReport, ChipYield) : tier 1, air libre.
PAR_WAFER = 64
TRANSISTOR_CM2, PLOT_CM2 = 1.0e-4, 4.0e-4
DEFAUTS_CM2 = 0.50 + 14 * 0.63   # wafer neuf, puis 7 insolations et 7 passages à la station


def grille(titre, rangees, legende):
    cases = ''.join('<tr style="background:#fff">' + ''.join(
        f'<td style="width:15mm;height:9mm;text-align:center;vertical-align:middle;background:{"#eef3f8" if c else "#fff"}">'
        f'{c}</td>' for c in r) + '</tr>' for r in rangees)
    return (f'<div style="text-align:center"><b>{titre}</b><table style="width:auto;margin:1mm auto;font-size:7.4pt">'
            f'{cases}</table><div class="note">{legende}</div></div>')


def grilles(*g):
    return '<div style="display:flex;gap:4mm;justify-content:center;margin-bottom:3mm">' + ''.join(g) + '</div>'


def croise():
    rangs = []
    for sorte in NOMS:
        n = [MONTAGES[i]['bom'].get(sorte, 0) for i, _ in COLONNES]
        if any(n):
            rangs.append([NOMS[sorte]] + [str(x) if x else '·' for x in n])
    rangs.append(['<b>Total</b>'] + [f'<b>{sum(MONTAGES[i]["bom"].values())}</b>' for i, _ in COLONNES])
    return table(['Pièce'] + [c for _, c in COLONNES], rangs)


def rendement(transistors, broches):
    return math.exp(-(transistors * TRANSISTOR_CM2 + broches * PLOT_CM2) * DEFAUTS_CM2)


def chapitre():
    v = total(VOIX_COMPLETE)
    tout = total([i for i, _ in COLONNES])
    attendu_aop, attendu_ota = PAR_WAFER * rendement(17, 5), PAR_WAFER * rendement(15, 6)
    return [
        h1(2, 'Les pièces'),
        p('Toutes les recettes de ce chapitre sont celles du jeu. « Établi » désigne la grille de fabrication ordinaire. '
          'La colonne <b>Ère</b> suit la progression du mod.'),
        h2('Les composants'),
        table(['Pièce', 'Fabrication', 'Donne', 'Ère'], [
            ('<b>Fil de cuivre</b>', 'établi : 1 lingot de cuivre (ou à la <b>Tréfileuse</b>)', '6 à l’établi', '0'),
            ('<b>Résistance</b>', 'établi, en ligne : fil, charbon, fil', '2', '0'),
            ('<b>Condensateur</b>', 'établi, en ligne : lingot de cuivre, papier, lingot de cuivre', '4', '1'),
            ('<b>Potentiomètre</b>', 'établi : pépite de fer en haut ; fil, charbon, fil ; fil en bas', '1', '3'),
            ('<b>Jack</b>', 'établi : fil de cuivre + pépite de fer + papier', '2', '1'),
            ('<b>Condensateur polarisé</b>', 'établi : lingot d’aluminium + papier + fil', '4', '3'),
            ('<b>Lingot d’aluminium</b>', '<b>Four à arc</b> : 2 boules d’argile + 3 charbons', '1', '3'),
            ('<b>Silicium polycristallin</b>', 'Four à arc : 1 quartz du Nether + 2 charbons', '1', '3'),
            ('<b>Diode</b>', '<b>Four à diffusion</b> : couches P, N + 1 silicium + 2 fils', '4', '3'),
            ('<b>Transistor NPN</b>', 'Four à diffusion : couches N, P, N + 1 silicium + 3 fils', '4', '3'),
            ('<b>Transistor PNP</b>', 'Four à diffusion : couches P, N, P + 1 silicium + 3 fils', '4', '3'),
            ('<b>JFET canal N</b>', 'Four à diffusion : couches N, N, P + 1 silicium + 3 fils', '4', '3'),
            ('<b>AOP audio (type TL072)</b>', 'puce : voir plus bas', '64 par wafer', '4'),
            ('<b>OTA</b>', 'puce : voir plus bas. En jeu : <b>Amplificateur à transconductance (type LM13700)</b>', '64 par wafer', '4'),
        ]),
        p('Au four à diffusion, les couches vont de haut en bas dans les trois emplacements du haut ; le silicium et le fil '
          'vont dans la grille. Couche <b>N</b> : poudre d’os. Couche <b>P</b> : boule d’argile.'),
        h2('Les blocs et le câble'),
        grilles(
            grille('Rack de synthé', [['Fer', 'Jack', 'Fer'], ['Fer', 'AOP', 'Fer'], ['Fer', 'Transfo', 'Fer']],
                   'Fer = lingot ; AOP audio ou non'),
            grille('Haut-parleur (bloc)', [['Bois', 'Bois', 'Bois'], ['Bois', 'HP 8 Ω', 'Bois'], ['Bois', 'Jack', 'Bois']],
                   'Bois = planches'),
            grille('Clavier', [['Inter', 'Inter', 'Inter'], ['Bois', 'R', 'Bois'], ['Bois', 'Jack', 'Bois']],
                   'Inter = interrupteur ; R = résistance'),
        ),
        table(['Objet', 'Recette', 'Ère'], [
            ('<b>Câble audio</b>', '2 jacks + 2 fils (sans forme)', '1'),
            ('<b>Haut-parleur 8 Ω</b>', '1 Bobine + 1 lingot de fer + 1 papier', '1'),
            ('<b>Bobine</b>', '<b>Bobineuse</b> : 1 pépite de fer + 2 fils donnent 2 bobines', '1'),
            ('<b>Transformateur</b>', 'Bobineuse : 1 lingot de fer + 8 fils', '2'),
            ('<b>Interrupteur</b>', 'établi : 1 levier + 2 fils donnent 2', '0'),
            ('<b>Pile</b>', 'établi, en colonne : lingot de cuivre, papier, lingot de fer', '0'),
            ('<b>Multimètre</b>', 'établi : vitre en haut ; résistance, boussole, pile ; un fil dans chaque coin du bas', '0'),
            ('<b>Plan électronique</b>', 'papier + teinture bleue', '0'),
            ('<b>Câble de cuivre</b>', 'établi : 3 fils, 1 papier au centre, 3 fils donnent 2', '0'),
            ('<b>Générateur à combustion</b>', 'établi (Cu, Fer : lingots) : Fer, Fer, Fer ; fil, four, fil ; Fer, câble de cuivre, Fer', '0'),
            ('<b>Disjoncteur</b>', 'établi : Cu au milieu en haut ; câble de cuivre, bobine, câble de cuivre ; Fer, pépite de fer, Fer', '1'),
        ]),
        h3('Les établis et les machines'),
        grilles(
            grille('Établi électronique', [['Fil', 'R', 'Fil'], ['Bois', 'Table', 'Bois'], ['Bois', '', 'Bois']],
                   'Table = table d’artisanat'),
            grille('Banc de test', [['Fil', 'Multi', 'Fil'], ['Fer', 'Pile', 'Fer'], ['Fer', '', 'Fer']],
                   'Multi = multimètre'),
            grille('Une machine', [['Cu', 'R', 'Cu'], ['Fer', 'X', 'Fer'], ['Fer', 'Fer', 'Fer']],
                   'Cu, Fer = lingots'),
        ),
        p('Les machines partagent la troisième forme. <b>X</b> est la pièce qui les distingue ; <b>R</b> est de la '
          'poudre de redstone, sauf pour les cinq machines marquées « transistor » : il faut alors un NPN ou un '
          'MOSFET canal N. L’<b>Établi logique</b> se fait comme l’établi électronique, avec de la poudre de redstone à la '
          'place de la résistance.'),
        table(['Machine', 'X', 'R', 'Alimentation'], [
            ('Presse à stratifier', 'piston', 'redstone', '24 V, 240 W'),
            ('Station de gravure', 'seau', 'redstone', '24 V, 48 W'),
            ('Perceuse CNC', 'diamant', 'redstone', '24 V, 96 W'),
            ('Station de soudure', 'résistance', 'redstone', '24 V, 48 W'),
            ('Bobineuse', 'métier à tisser', 'redstone', '12 V, 36 W'),
            ('Four à diffusion', 'four', 'redstone', '24 V, 240 W'),
            ('Four à arc', 'haut fourneau', 'redstone', '24 V, 360 W'),
            ('<b>Tireuse Czochralski</b>', 'chaudron', 'transistor', '48 V, 720 W'),
            ('<b>Scie et polisseuse</b>', 'tailleur de pierre', 'transistor', '24 V, 240 W'),
            ('<b>Aligneur par contact</b>', 'longue-vue', 'transistor', '24 V, 360 W'),
            ('<b>Station de procédé</b>', 'alambic', 'transistor', '24 V, 360 W'),
            ('<b>Testeur de puces</b>', 'multimètre', 'transistor', '24 V, 96 W'),
        ]),

        h2('Produire l’AOP audio et l’OTA'),
        p('Ce sont des circuits intégrés. Vous les gravez à partir d’un <b>plan de puce</b> tout fait : vous ne les '
          'dessinez pas. Il se débloque quand vous avez <b>inventé une porte à transistors bipolaires</b> (NPN ou PNP). '
          'Un inverseur en technologie RTL suffit : un NPN, 10 kΩ à la base, 1 kΩ au collecteur, avec les symboles '
          '<b>Entrée</b> et <b>Sortie</b>, accepté au banc.'),
        flux([['Plan logique + Résine', 'établi', '*Plan de puce', 'établi logique', 'AOP audio ou OTA'],
              ['7 Masques vierges + plan', 'aligneur', '*Jeu de masques'],
              ['Silicium', 'tireuse', 'Lingot', 'scie', '8 Wafers'],
              ['Wafer', '7 × (insolation + procédé)', 'Wafer fini', 'testeur + boîtiers', '*64 puces au plus']]),
        *etapes('Le <b>Plan logique</b> (papier + teinture verte) et la <b>Résine photosensible</b> (sucre + poudre de '
                'glowstone + poche d’encre : 4) donnent un <b>Plan de puce</b>.',
                'Tenez-le et faites un clic droit sur l’<b>Établi logique</b>. Le message <b>Plan écrit</b> nomme la puce. '
                'Cliquez de nouveau jusqu’à lire <b>AOP audio (type TL072)</b>. Pour l’OTA, faites un second plan de puce : '
                '<b>Amplificateur à transconductance (type LM13700)</b>.',
                'Fabriquez des <b>Masques vierges</b> (quartz + vitre + pépite de fer : 2). Dans l’aligneur, 7 masques '
                'vierges et le plan de puce donnent un <b>Jeu de masques</b>. Le jeu resservira à chaque wafer.',
                'Tirez un lingot (8 silicium + 1 boule d’argile), sciez-le : 8 wafers.',
                'Pour chaque couche : <b>insolez</b> à l’aligneur (wafer, masques, 1 résine), puis passez à la station de '
                'procédé avec la matière de la couche.',
                'Au <b>Testeur de puces</b>, mettez le wafer fini, le plan de puce et <b>64 Boîtiers DIP</b>. Il rend les '
                'puces bonnes et des rebuts. Les boîtiers des puces ratées restent.'),
        table(['Couche', '1 isolation', '2 caisson N', '3 grille', '4 implant. N', '5 implant. P', '6 contacts', '7 métal'], [
            ('Matière', 'gaz', 'poudre d’os', 'gaz', 'poudre d’os', 'argile', 'gaz', 'fil de cuivre'),
        ]),
        p('<b>Gaz de procédé</b> : fiole + poudre à canon, donne 4. <b>Boîtier DIP</b> : 6 fils autour d’une algue séchée '
          '(trois en haut, trois en bas), donne 4 ; il en faut 16 fabrications pour 64.'),
        pourquoi('64 puces sans salle blanche',
                 'Ces puces sont minuscules. La fraction de puces bonnes suit Y = exp(−A·D<sub>0</sub>), avec A la surface '
                 'et D<sub>0</sub> la densité de défauts. À l’air libre, un wafer fini a environ 9,3 défauts par cm². '
                 f'L’AOP audio fait 0,0037 cm² et l’OTA 0,0039 cm² : vous attendez environ {attendu_aop:.0f} AOP et '
                 f'{attendu_ota:.0f} OTA bons sur 64.'),

        h2('Les pièces de chaque module'),
        p('Comptes tirés des neuf montages d’exemple et des deux percussions du chapitre 11. Un point signifie zéro. « Osc. » '
          'est l’oscillateur simple du chapitre 3, « CNA » le convertisseur, « Tamb. » le tambour, « Gr. c. » la grosse caisse.'),
        croise(),
        h2('La voix complète'),
        p('La voix du chapitre 8 réunit un VCO, un VCF passe-bas, un VCA et une enveloppe ADSR.'),
        table(['Pièce', 'Besoin', 'Fabrications', 'Matières'], [
            ('Résistance', v['resistor'], '18 (36 produites)', '36 fils, 18 charbons'),
            ('Jack', v['jack'], '5 (10)', '5 fils, 5 pépites de fer, 5 papiers'),
            ('Condensateur', v['capacitor'], '2 (8)', '4 lingots de cuivre, 2 papiers'),
            ('Condensateur polarisé', v['capacitor_polarized'], '1 (4)', '1 aluminium, 1 papier, 1 fil'),
            ('Diode', v['diode'], '1 passage (4)', '1 silicium, 2 fils, 1 poudre d’os, 1 argile'),
            ('Transistor NPN', v['npn'], '1 passage (4)', '1 silicium, 3 fils, 2 poudres d’os, 1 argile'),
            ('Transistor PNP', v['pnp'], '2 passages (8)', '2 silicium, 6 fils, 2 poudres d’os, 4 argiles'),
            ('AOP audio', v['op_amp_audio'], '1 wafer', '1 wafer et ses 7 couches, 64 boîtiers'),
            ('OTA', v['ota'], '1 wafer', '1 wafer et ses 7 couches, 64 boîtiers'),
        ]),
        attention(f'La voix demande {v["op_amp_audio"]} AOP audio et {v["ota"]} OTA. Un seul wafer ne suffit pas : un wafer '
                  'ne porte qu’<b>un dessin</b>. Il en faut <b>deux</b>, avec deux plans de puce et deux jeux de masques. '
                  f'Ces deux wafers couvrent aussi les onze montages du tableau ({tout["op_amp_audio"]} AOP et '
                  f'{tout["ota"]} OTA).'),

        h2('Ce qui s’ajoute pour chaque module'),
        table(['Par module', 'Détail'], [
            ('1 Stratifié', 'établi : 2 papiers + 1 vitre en donnent 2'),
            ('1 lingot de cuivre', 'à la presse, pour la plaque cuivrée'),
            ('1 lingot de fer ou d’aluminium', 'la façade, à l’assemblage'),
            ('1 Plan électronique', 'jamais consommé : gardez-le pour refaire le module'),
        ], 'etroit'),
        p('La soudure ne consomme ni barre de soudure ni fil. La fiche d’invention vient du banc, sans matière.'),
        h2('Dans quel ordre vous équiper'),
        *etapes('L’établi électronique et un plan : dessinez et <b>écoutez</b> vos circuits, sans aucune pièce.',
                'Un générateur à combustion et des câbles, puis le four à arc, le four à diffusion et le banc de test : des '
                'transistors, puis une porte bipolaire. '
                'Elle débloque les plans de puce.',
                'L’établi logique et la chaîne du silicium, puis un wafer d’<b>AOP audio</b> : sans lui, aucun module.',
                'Les pièces de l’oscillateur simple (chapitre 3) et les quatre machines à cartes.',
                'La bobineuse (transformateur du rack, bobine du haut-parleur), puis le rack, le haut-parleur et le câble.',
                'Le wafer d’<b>OTA</b>, les diodes et les transistors pour la voix.',
                'Le clavier, puis le convertisseur et le séquenceur. Le tambour du chapitre 11 (dix pièces, un seul AOP audio) '
                'peut se faire dès que le rack est posé.'),
    ]
