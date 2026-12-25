"""Chapitre 1 : les gestes communs, du schéma dessiné au module qui joue."""
from blocs import *
from dessins import flux


def chapitre():
    return [
        h1(1, 'Du schéma au module'),
        p('Ce chapitre décrit une fois pour toutes les gestes communs à tous les modules. Les chapitres suivants y '
          'renvoient. Les recettes des pièces et des blocs sont au chapitre 2.'),
        flux([['Schéma (établi)', 'banc de test', '*Fiche d’invention'],
              ['Le même schéma', 'presse, gravure, perçage, soudure', '*Carte électronique'],
              ['Carte + fiche + lingot', 'grille de fabrication', '*Module de rack', 'rack', 'Son']]),
        p('La <b>fiche d’invention</b> dit ce que fait le circuit : ce sont les mesures du banc. La <b>carte</b> est le '
          'circuit fabriqué, avec ses vrais composants. Il faut les deux pour obtenir un module.'),

        h2('Ouvrir l’éditeur en technologie Audio'),
        *etapes('Fabriquez un <b>Plan électronique</b> (papier + teinture bleue) et posez un <b>Établi électronique</b>.',
                'Tenez le plan en main et faites un clic droit sur l’établi.',
                'En haut de l’éditeur, le bouton de technologie affiche <b>CMOS</b> sur un plan neuf. Cliquez-le '
                'jusqu’à <b>Audio</b> (CMOS, TTL, RTL, Relais, Tubes, Audio).',
                'La feuille affiche alors <b>VCC = +12,0 V</b> et <b>VEE = −12,0 V</b>.'),
        images(('editeur-vide', 'Une feuille audio vide et son bouton « Montages d’exemple… ».'),
               ('exemples', 'La liste des neuf montages. Ici, le VCO est choisi.')),

        h2('Partir d’un montage d’exemple'),
        p('Les neuf modules des chapitres 3 à 9 sont déjà dessinés dans le jeu ; les deux percussions du chapitre 11 se '
          'dessinent à la main. Le bouton <b>Montages d’exemple…</b> apparaît '
          'au milieu de la feuille, en technologie Audio, tant qu’elle est vide et que l’outil de sélection est actif.'),
        *etapes('Cliquez <b>Montages d’exemple…</b>',
                'Choisissez un montage dans la liste de gauche. Son schéma, son explication et ses composants s’affichent.',
                'Cliquez <b>Dessiner sur la feuille</b>. Le montage est posé, avec une sonde sur sa sortie. '
                '<kbd>Ctrl</kbd>+<kbd>Z</kbd> vide de nouveau la feuille.',
                'Enregistrez avec <kbd>Ctrl</kbd>+<kbd>S</kbd>.'),
        p('C’est ensuite un plan ordinaire : vous pouvez le modifier. Il faut toujours réunir les composants, passer le '
          'banc et fabriquer la carte.'),

        h2('Dessiner ou modifier à la main'),
        table(['Pour', 'Faites'], [
            ('poser un composant', 'cliquez son symbole à gauche (nom au survol, molette pour défiler), puis cliquez la feuille'),
            ('tourner, retourner', '<b>R</b>, <b>F</b>'),
            ('quitter l’outil', '<kbd>Échap</kbd>, ou clic droit sans glisser'),
            ('tirer un fil', 'cliquez une broche, puis l’arrivée. <b>W</b> prend l’outil fil ; <b>F</b> change le sens du coude'),
            ('choisir, déplacer', 'cliquez, puis glissez'),
            ('changer une valeur', 'choisissez le composant, tapez dans le champ à droite (<code>56k</code>, <code>3,9n</code>, <code>100n</code>), puis <kbd>Entrée</kbd>'),
            ('effacer, annuler, refaire', '<kbd>Suppr</kbd>, <kbd>Ctrl</kbd>+<kbd>Z</kbd>, <kbd>Ctrl</kbd>+<kbd>Y</kbd>'),
            ('zoomer, déplacer la vue', 'molette ; glisser avec le clic droit'),
            ('poser une sonde', '<b>P</b>, puis cliquez un fil (4 sondes au plus)'),
            ('enregistrer', '<b>Enregistrer</b> ou <kbd>Ctrl</kbd>+<kbd>S</kbd>'),
        ]),
        p('Il faut un symbole de <b>Masse</b>. Les symboles <b>Alimentation (VCC)</b> et <b>Alimentation négative (VEE)</b> '
          'se posent aussi depuis la palette. Si vous fermez avec <kbd>Échap</kbd> sans avoir enregistré, l’éditeur vous '
          'prévient ; un second <kbd>Échap</kbd> abandonne les changements.'),
        astuce('Le bouton <b>Écouter</b> calcule environ 3 s de votre circuit puis les joue, sans aucun composant dans '
               'l’inventaire. Il joue le haut-parleur, sinon le premier jack de sortie, sinon la voie choisie à '
               'l’oscilloscope. Le calcul n’est pas en temps réel : attendez quelques secondes.'),

        h2('Les jacks : les prises du module'),
        p('Un <b>Jack</b> est une prise. Il a deux broches : la <b>pointe</b>, reliée à votre circuit, et le <b>corps</b>, '
          'relié à la masse. Choisissez-le : deux boutons apparaissent à droite.'),
        table(['Bouton', 'Valeurs, dans l’ordre des clics'], [
            ('<b>Sens</b>', 'Sortie → Entrée'),
            ('<b>Signal</b>', 'Audio, ±5 V → Hauteur, 1 V/octave → Commande, 0 à 5 V → Porte, 0 ou 5 V'),
        ], 'etroit'),
        p('Un jack neuf est une <b>sortie audio</b>. Réglé sur <b>Entrée</b>, il porte un <b>générateur d’essai</b> : un '
          'sinus de ±5 V à 440 Hz, qui sert à l’aperçu et à l’écoute seulement. Au banc et sur la carte, l’entrée vaut 0 V '
          'derrière 1 kΩ, comme une prise sans cordon.'),
        p('Ce sinus convient à une entrée <b>audio</b>. Pour une <b>hauteur</b>, une <b>commande</b> ou une <b>porte</b>, '
          'mettez <b>Amplitude</b> à 0 et choisissez la tension avec <b>Tension continue</b> : 1 V monte la hauteur d’une '
          'octave, 5 V ouvre la porte. Les montages d’exemple sont déjà réglés ; leurs enveloppes reçoivent un sinus lent, '
          'pas un créneau.'),
        image('editeur-jack', 'Jack JG de l’enveloppe AR : « Entrée », « Porte, 0 ou 5 V », 2,5 V continus et 2,5 V '
              'd’amplitude à 1 Hz, soit 0 à 5 V.', 'ecran'),
        h3('La source de 1 kΩ et la charge de 100 kΩ'),
        p('Le module voisin est représenté par deux résistances. Une <b>entrée</b> reçoit son signal à travers 1 kΩ. Une '
          '<b>sortie</b> alimente 100 kΩ. Quand 1 kΩ attaque 100 kΩ, ils forment un <b>pont diviseur</b> :'),
        calc('U reçue = U émise × 100 kΩ / (1 kΩ + 100 kΩ) = 0,990 × U émise',
             'perte : 0,99 %, soit 20·log(0,990) = −0,086 dB',
             'sur 5 V : 4,95 V reçus'),
        p('Cette perte est inaudible sur un son. Sur une hauteur, 1 % de 1 V vaut 10 mV, soit 12 centièmes de '
          'demi-ton : un circuit précis en tient compte. Si la résistance d’entrée de votre montage est faible, la '
          'perte grandit. Les montages d’exemple incluent le 1 kΩ dans leurs calculs.'),

        h2('L’alimentation ±12 V'),
        p('Une carte audio fabrique ses deux <b>rails</b> à partir du réseau : <b>VCC = +12 V</b> et <b>VEE = −12 V</b>. '
          'Chaque rail donne 500 mA et se limite à <b>550 mA</b> : au-delà, sa tension s’effondre. Seule la technologie '
          'Audio a un rail négatif. Une carte audio permet à un signal de passer sous 0 V, comme un son.'),

        h2('Le banc de test'),
        p('Le <b>Banc de test</b> ne demande pas de courant. Il essaie le circuit du plan sur une carte virtuelle en '
          '±12 V, avec la source de 1 kΩ et la charge de 100 kΩ.'),
        *etapes('Ayez <b>tous les composants du schéma</b> dans votre inventaire. Le banc les vérifie mais '
                '<b>ne les consomme pas</b>.',
                'Tenez le plan et faites un clic droit sur le banc. Le message <b>Essai en cours…</b> s’affiche.',
                'Attendez quelques secondes. S’il accepte le module, vous recevez une <b>Fiche d’invention</b> et '
                'l’écran des mesures s’ouvre. Sinon, l’écran dit quoi corriger.'),
        p('Le banc lit vos jacks pour deviner le module, puis vérifie sa fonction. Il accepte un module imparfait : il '
          'mesure les défauts, il ne les refuse pas.'),
        table(['Entrées', 'Sortie', 'Module', 'Il faut au moins'], [
            ('aucune, ou hauteur', 'audio', 'oscillateur', '100 mV crête ; avec une hauteur, la note monte sur 1 octave'),
            ('audio, plus hauteur ou commande au choix', 'audio', 'filtre', '12 dB d’atténuation quelque part entre 20 Hz et 20 kHz ; avec une commande, coupure qui bouge de 1 octave'),
            ('audio et commande', 'audio', 'ampli commandé', '20 dB de variation de gain à toutes les fréquences'),
            ('porte', 'commande', 'enveloppe', 'montée de 1 V, puis retour au repos (à 10 % près) en 60 s au plus'),
            ('porte, plus commande, hauteur ou les deux', 'audio', 'percussion', '100 mV crête, puis un son qui s’éteint alors que la porte reste ouverte'),
            ('8 ou 16 entrées logiques (bus)', 'hauteur ou commande', 'convertisseur', 'chaque bit monte la sortie de 1 µV au moins, plus que le précédent'),
        ]),
        h3('La fiche d’invention'),
        p('La fiche porte toutes les mesures et le schéma. En main, son infobulle résume le module ; un <b>clic droit</b> '
          'rouvre les mesures et leurs courbes. Elle ne s’use pas et peut se donner à un autre joueur. Les chapitres 3 '
          'à 11 expliquent chaque fiche.'),

        h2('Fabriquer la carte'),
        p('Quatre machines, toutes en <b>24 V</b>, prise à l’arrière. Un clic droit ouvre leur écran. Le plan n’est '
          '<b>jamais consommé</b>. Si une machine reçoit moins que sa puissance, elle travaille plus lentement.'),
        table(['Machine', 'Vous mettez', 'Vous obtenez', 'Puissance', 'Durée'], [
            ('<b>Presse à stratifier</b>', '1 Stratifié + 1 lingot de cuivre', 'Plaque cuivrée', '240 W', '10 s'),
            ('<b>Station de gravure</b>', 'Plaque cuivrée + Plan', 'Plaque gravée', '48 W', '20 s'),
            ('<b>Perceuse CNC</b>', 'Plaque gravée', 'Plaque percée', '96 W', '10 s'),
            ('<b>Station de soudure</b>', 'Plaque percée + Plan + composants', '<b>Carte électronique</b>', '48 W', '0,1 s par composant, 2 s au moins'),
        ]),
        ul('La station de soudure prend les composants un par un dans ses 18 emplacements. Aucune barre de soudure ni '
           'aucun fil en plus.',
           'La plaque est liée au plan qui l’a gravée. Si vous changez le circuit, regravez une plaque.',
           'Symboles de masse et d’alimentation ne sont pas des pièces : rien à fournir pour eux.'),

        h2('Assembler le module'),
        p('Dans une grille de fabrication (celle de l’inventaire suffit), réunissez, dans n’importe quel ordre :'),
        flux([['Carte électronique + Fiche d’invention + lingot de fer ou d’aluminium', 'grille', '*Module de rack']]),
        p('Le lingot sert de façade. La carte et la fiche doivent venir du <b>même circuit</b> : même technologie, mêmes '
          'composants (repères, valeurs, positions) et mêmes fils. Le nom du plan et les sondes ne comptent pas. '
          '<b>La fiche reste dans la grille</b> : une seule fiche sert pour autant de modules identiques que vous voulez.'),

        h2('Le rack'),
        p('Le <b>Rack de synthé</b> a <b>8 emplacements</b>. Posé, sa façade est tournée vers vous ; sa prise de courant '
          'est à l’<b>arrière</b>. Alimentez-le entre <b>9 et 26 V</b> : en pratique 12 ou 24 V, jamais 48 V. Hors de cette '
          'plage, il se tait sans s’abîmer. Il fabrique ses ±12 V pour tous les modules, qui se partagent <b>12 W</b> au '
          'plus. Au-delà, il se tait aussi.'),
        calc('puissance prise au réseau = 0,96 W + puissance des modules / 0,9',
             'rack vide : 0,96 W (mesuré en jeu : 11,997 V et 80,1 mA)',
             'voix complète (0,56 W de modules) : 0,96 + 0,56 / 0,9 = 1,6 W'),
        image('rack-gros-plan', 'Un rack en jeu : quatre modules dans la rangée du haut, et leurs cordons.', 'ecran'),
        table(['Dans le monde', 'Geste'], [
            ('poser un module', 'module en main, clic droit sur un emplacement libre de la façade : 1 à 4 en haut, 5 à 8 en bas, de gauche à droite'),
            ('retirer un module', 'accroupi, <b>main principale vide</b>, clic droit sur le module : il revient dans la main'),
            ('ouvrir la façade', 'clic droit sur le rack'),
        ]),
        p('À l’écran, chaque module montre ses entrées et sa sortie. À gauche, le panneau <b>ENTR.</b> porte les prises '
          'du clavier (<b>CLAV.</b>) et du bus (<b>BUS</b>). À droite, la prise <b>SORTIE</b> et le volume. Rien ne s’entend tant qu’un module n’est '
          'pas relié à SORTIE.'),
        table(['Sur la façade', 'Geste'], [
            ('tirer un cordon', 'maintenez le clic gauche sur une prise, glissez, lâchez sur l’autre (dans les deux sens)'),
            ('retirer un cordon', 'clic droit sur la prise d’<b>entrée</b> (ou sur SORTIE)'),
            ('déplacer un cordon', 'tirez-le depuis son entrée ; lâché dans le vide, il disparaît ; lâché sur une autre sortie, l’entrée change de source'),
            ('tourner un bouton', 'glissez vers le haut ou le bas, ou molette ; <kbd>Maj</kbd> : réglage dix fois plus fin ; double-clic : valeur de départ'),
            ('ouvrir une porte', 'maintenez le clic sur le poussoir'),
            ('relire une fiche', 'clic sur le nom du module'),
            ('fermer', '<kbd>Échap</kbd>'),
        ]),
        ul('Une <b>sortie</b> alimente autant d’entrées que vous voulez. Une <b>entrée</b> ne prend qu’<b>un cordon</b> : '
           'en brancher un second remplace le premier.',
           'Une entrée de hauteur, de commande ou de porte sans cordon a son propre bouton ou poussoir. Une entrée audio '
           'sans cordon reste au silence.',
           'La ligne d’état du bas signale : <b>Pas de courant</b>, <b>Rien n’est branché à la sortie</b>, '
           '<b>Aucun haut-parleur relié</b>, <b>Rails en surcharge</b>.',
           'La façade se pilote aussi au clavier : <kbd>Tab</kbd> change de prise ou de bouton, <kbd>Espace</kbd> prend et '
           'pose un cordon, les flèches tournent un bouton.'),

        h2('Le câble audio'),
        p('Le <b>Câble audio</b> relie le rack à un bloc <b>Haut-parleur</b> ou à un bloc <b>Clavier</b>. Il se tire d’un '
          'bloc à l’autre : rien à poser entre les deux, et le câble ne s’use pas.'),
        *etapes('Câble en main, faites un clic droit sur le rack. Le message indique le premier bout.',
                'Faites un clic droit sur le haut-parleur (ou le clavier). L’ordre inverse marche aussi.',
                'Pour détacher, refaites les deux clics sur la même paire.'),
        p('Un rack accepte <b>4 haut-parleurs</b> et <b>1 clavier</b>, à <b>16 blocs</b> au plus. Le son sort du '
          'haut-parleur le plus proche de vous, porte à 24 blocs et suit le volume <b>Blocs musicaux</b>.'),

        h2('Les limites à retenir'),
        table(['Limite', 'Valeur'], [
            ('emplacements par rack', '8'),
            ('puissance des modules d’un rack', '12 W'),
            ('tension d’alimentation du rack', '9 à 26 V : réseau en 12 ou 24 V'),
            ('rails d’une carte audio', '±12 V, 550 mA au plus par rail'),
            ('entrées d’un module', 'une au plus par sorte de signal'),
            ('sorties d’un module', 'une seule'),
            ('cordons sur une entrée', 'un seul'),
            ('haut-parleurs, claviers par rack', '4, 1'),
            ('longueur du câble audio', '16 blocs'),
            ('notes au clavier', 'une à la fois'),
            ('modules absents du jeu', 'ni bruit, ni LFO tout fait, ni mélangeur, ni écho'),
        ], 'etroit'),

        h2('En cas de refus au banc'),
        p('Les refus propres à un module sont dans son chapitre. Voici les refus communs.'),
        pannes(
            ('Composants absents de votre inventaire', 'il manque une pièce du schéma', 'portez toutes les pièces sur vous'),
            ('Ajoutez un symbole de masse et reliez-le au circuit', 'aucune masse', 'posez une Masse et reliez-la'),
            ('Aucun jack de sortie : ajoutez-en un et choisissez son signal', 'aucun jack réglé en Sortie', 'ajoutez un jack de sortie'),
            ('Un module n\'a qu\'une sortie : ne gardez qu\'un des jacks %1$s', 'deux jacks de sortie', 'retirez-en un'),
            ('Deux entrées pour le même signal (%1$s) : changez ou retirez un des jacks %2$s', 'deux entrées de même Signal', 'changez le Signal ou retirez un jack'),
            ('Aucun module n\'a ces jacks (entrées : %1$s ; sortie : %2$s). Changez le signal d\'un jack', 'combinaison absente du tableau des modules', 'vérifiez Sens et Signal de chaque jack'),
        ),
        pannes(
            ('%3$s grille : %1$s, pour %2$s au plus. Limitez sa tension ou son courant', 'un composant dépasse sa tension ou chauffe trop', 'ajoutez la résistance qui limite le courant ; comparez au montage d’exemple'),
            ('Court-circuit : séparez VCC, VEE et la masse, et vérifiez qu\'aucune source n\'est court-circuitée', 'deux rails, ou un rail et la masse, reliés par un fil', 'cherchez le fil ou le point en trop'),
        ),
        symptomes(('Le banc parle de portes (entrées, sortie, VCC)', 'la technologie du plan n’est pas Audio : le banc '
                   'essaie alors une porte logique', 'cliquez le bouton de technologie jusqu’à <b>Audio</b>')),
        h3('Le câble audio refuse'),
        pannes(
            ('Trop loin : le câble porte à 16 blocs au plus', 'les deux blocs sont trop éloignés', 'rapprochez-les'),
            ('Ce rack a déjà 4 haut-parleurs', 'limite atteinte', 'détachez-en un'),
            ('Ce rack a déjà un clavier', 'un seul clavier par rack', 'détachez l’ancien'),
            ('Ce haut-parleur est déjà relié à un autre rack', 'un haut-parleur n’a qu’un rack', 'détachez-le de l’autre rack'),
            ('Ce clavier est déjà relié à un autre rack', 'un clavier n’a qu’un rack', 'détachez-le de l’autre rack'),
            ('Le câble relie un rack à un haut-parleur ou à un clavier', 'les deux blocs ne vont pas ensemble', 'l’un des deux doit être un rack'),
            ('Le premier bout a disparu ou est trop loin : recommencez', 'le premier bloc est cassé ou hors de la zone chargée', 'cliquez de nouveau les deux blocs'),
        ),
    ]
