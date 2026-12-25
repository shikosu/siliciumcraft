"""Chapitre 12 : en cas de panne, et aide-mémoire."""
from blocs import astuce, calc, etapes, h1, h2, h3, p, pannes, symptomes, table, ul
from schemas import MESURES, MONTAGES, si, virgule

NOTES = ['do', 'do#', 'ré', 'ré#', 'mi', 'fa', 'fa#', 'sol', 'sol#', 'la', 'la#', 'si']
F0 = 261.6256


def resume():
    m = MESURES
    zero = lambda i: next(q for q in m[i]['points'] if q['v'] == 0)
    w = lambda i: si(m[i]['puissance_w'], 'W', 2)
    n = lambda i: str(sum(MONTAGES[i]['bom'].values()))
    return [
        ('Oscillateur simple', '—', 'audio', f'{virgule(m["relaxation"]["notes"][0]["hz"], 3)} Hz, carré', n('relaxation'), w('relaxation'), '3'),
        ('VCO', 'hauteur', 'audio', '262,7 Hz à 0 V, triangle, 1 V/octave', n('vco'), w('vco'), '4'),
        ('VCF passe-bas', 'audio, hauteur', 'audio', f'coupure {virgule(zero("vcf")["fc"], 3)} Hz à 0 V, gain 0,97', n('vcf'), w('vcf'), '5'),
        ('VCF résonant', 'audio, hauteur', 'audio', f'coupure {virgule(zero("vcf_resonant")["fc"], 3)} Hz à 0 V, Q = 4,5, gain 0,21', n('vcf_resonant'), w('vcf_resonant'), '5'),
        ('VCF à JFET', 'audio, hauteur', 'audio', f'coupure {virgule(zero("vcf_jfet")["fc"], 3)} Hz à 0 V, gain 0,96', n('vcf_jfet'), w('vcf_jfet'), '5'),
        ('VCA', 'audio, commande', 'audio', 'gain 0 à 0,95, de 0 à 5 V', n('vca'), w('vca'), '6'),
        ('Enveloppe AR', 'porte', 'commande', 'attaque 29 ms, relâchement 1,4 s', n('attack_release'), w('attack_release'), '7'),
        ('Enveloppe ADSR', 'porte', 'commande', 'attaque 12 ms, déclin 1,7 s, maintien 2,46 V, relâchement 0,30 s', n('adsr'), w('adsr'), '7'),
        ('Convertisseur', 'bus, 8 bits', 'hauteur', '1/48 V par pas, 0 à 5,31 V', n('converter'), w('converter'), '9'),
        ('Tambour', 'porte', 'audio', '154 Hz, −20 dB en 0,23 s, ±4,1 V', n('tambour'), w('tambour'), '11'),
        ('Grosse caisse', 'porte, commande, hauteur', 'audio', 'de 112 à 46 Hz, −20 dB en 1,65 s, ±2,4 V', n('grosse_caisse'), w('grosse_caisse'), '11'),
    ]


def chapitre():
    gamme = [(f'{NOTES[n % 12]}{3 + n // 12}', str(n), f'{virgule(n / 12, 4)} V', str(4 * n), f'{virgule(F0 * 2 ** (n / 12), 4)} Hz')
             for n in range(13)]
    return [
        h1(12, 'En cas de panne et aide-mémoire'),
        h2('Rien ne s’entend : cherchez dans cet ordre'),
        p('Suivez le courant, puis le signal. Ouvrez la façade du rack : la ligne du bas donne le problème le plus grave. '
          'Passez la souris dessus pour les voir tous.'),
        *etapes(
            '<b>Courant.</b> Le générateur a-t-il du charbon ? Le disjoncteur est-il fermé ? Le câble arrive-t-il <b>au dos</b> '
            'du rack ? Il faut de 9 à 26 V : en pratique 12 ou 24 V, jamais 48 V.',
            '<b>Puissance.</b> Les modules demandent-ils plus de 12 W ? Une voix prend 0,56 W : c’est rare.',
            '<b>Haut-parleur.</b> Est-il relié par un câble audio ? Êtes-vous à moins de 24 blocs ?',
            '<b>Volume.</b> Celui du rack, puis celui du jeu : options, « Blocs musicaux ».',
            '<b>Prise SORTIE.</b> Un module doit y être relié.',
            '<b>Remontez la chaîne.</b> Déplacez le cordon de SORTIE sur le VCF, puis sur le VCO. Le premier module qu’on entend '
            'marche ; la panne est juste après lui.',
            '<b>VCA.</b> Sans cordon ni bouton sur sa commande, il est fermé. Montez le bouton à 5 V pour l’essayer.',
            '<b>Porte.</b> Le voyant de la prise s’allume-t-il quand vous jouez ?'),
        h3('Les messages de la façade'),
        pannes(
            ('Pas de courant', 'moins de 9 V au dos du rack, ou plus de 26 V', 'générateur, disjoncteur, câble au dos'),
            ('Rails en surcharge : %s demandés, %s au plus', 'plus de 12 W de modules', 'retirez un module, ou ajoutez un rack'),
            ('Aucun haut-parleur relié', 'câble audio absent', 'clic sur le rack, puis sur le haut-parleur, câble en main'),
            ('Rien n\'est branché à la sortie', 'aucun cordon sur SORTIE', 'tirez un cordon du VCA à SORTIE'),
            ('%s : fiche abîmée, module à refaire', 'les données du module sont illisibles', 'refaites le module'),
            ('Aucun clavier relié (%s). Reliez un bloc clavier à ce rack avec le câble audio. La prise se branche déjà.',
             'infobulle des prises du clavier', 'reliez un bloc clavier')),
        h3('Les symptômes'),
        symptomes(
            ('Un son continu, qui ne s’arrête pas', 'le VCA n’est pas commandé par l’enveloppe', 'chapitre 8 : cordon ADSR vers commande'),
            ('Un son très sourd', 'coupure du filtre trop basse', 'montez le bouton de hauteur du VCF'),
            ('Un son très faible', 'filtre résonant (gain 0,21) ou VCA peu ouvert', 'volume, ou R7 = 47 kΩ dans le VCA'),
            ('Un son écrasé, qui grésille', 'plus de ±9 V à la sortie', 'baissez le volume du rack'),
            ('Toutes les notes sont identiques', 'pas de cordon de hauteur vers le VCO', 'clavier, hauteur vers le VCO'),
            ('Les notes sont fausses de plus en plus', 'pont d’entrée ou R3 du VCO modifié', 'comparez au schéma du chapitre 4, repassez au banc'),
            ('La percussion ne s’entend pas', 'accent à 0 V, ou porte qui reste ouverte', 'chapitre 11 : bouton de commande vers 5 V'),
            ('Le son coupe un instant', 'module remesuré, ou jeu très chargé', 'attendez la fin de la mesure')),

        h2('Les signaux'),
        table(['Signal', 'Plage', 'Vient de', 'Va vers'], [
            ('Audio', '±5 V', 'VCO, VCF, VCA, percussion', 'VCF, VCA, SORTIE'),
            ('Hauteur', '−5 à +5 V, 1 V/octave, 0 V = do3 = 261,63 Hz', 'clavier, convertisseur', 'VCO, VCF, chute de note d’une percussion'),
            ('Commande', '0 à 5 V', 'enveloppe', 'VCA, accent d’une percussion'),
            ('Porte', '0 ou 5 V, seuil 2,5 V', 'clavier, bus, poussoir', 'enveloppe, percussion'),
        ]),
        h2('Les modules'),
        table(['Module', 'Entrées', 'Sortie', 'Mesures du banc', 'Pièces', 'Puissance', 'Chap.'], resume()),
        h2('Les formules'),
        calc('Oscillateur simple      T = 2·R3·C1·ln(3)              avec R1 = R2',
             'Hauteur                 f = 261,63 Hz × 2^V            1 demi-ton = 1/12 V = 83,3 mV',
             'Écart en cents          1200 × log2(f / f idéale)      100 cents = 1 demi-ton',
             'Transistor              I2 = I1·exp(ΔVBE / VT)         VT ≈ 26 mV, 18 mV par octave',
             'OTA                     gm = IABC / (2·VT)',
             'Un pôle gm-C            fc = gm·k / (2π·C)             k : rapport du pont d’entrée',
             'Deux pôles identiques   fc = 0,644 × celle d’un seul',
             'Charge d’un RC          t(à 5 % près) = 3·R·C          c’est le temps lu par le banc',
             'T ponté                 f = 1 / (2π·C·√(R1·R2))        durée à −20 dB = 2,3·R1·C, avec C1 = C2 = C',
             'Convertisseur           V = N / 48                     N = 4 × demi-tons',
             'Décibels                G(dB) = 20·log10(sortie / entrée)'),
        h2('Une octave, en tension, en code et en fréquence'),
        table(['Note', 'Demi-tons', 'Hauteur', 'Code du convertisseur', 'Fréquence'], gamme, 'etroit'),
        p('Une octave plus haut : ajoutez 1 V, ou 48 au code ; la fréquence double.'),
        h2('Les limites'),
        table(['Quoi', 'Limite'], [
            ('Rack', '8 emplacements, 12 W pour les modules (500 mA par rail)'),
            ('Alimentation du rack', '9 à 26 V ; en pratique 12 ou 24 V, jamais 48 V. Muet en dehors'),
            ('Câble audio', '16 blocs ; 4 haut-parleurs et 1 clavier par rack'),
            ('Son', 'entendu à 24 blocs ; 4 racks à la fois par joueur, les plus proches'),
            ('Module', '1 sortie, 1 entrée par sorte de signal, 4 boutons de circuit'),
            ('Condensateur non polarisé', '10 µF'),
            ('Séquenceur', 'un changement par tick (50 ms) au plus'),
        ], 'etroit'),
        h2('Le vocabulaire'),
        table(['Mot', 'Sens'], [
            ('VCO', '<i>voltage-controlled oscillator</i> : oscillateur dont la note suit une tension'),
            ('VCF', '<i>voltage-controlled filter</i> : filtre dont la coupure suit une tension'),
            ('VCA', '<i>voltage-controlled amplifier</i> : ampli dont le gain suit une tension'),
            ('ADSR', '<i>attack, decay, sustain, release</i> : attaque, déclin, maintien, relâchement'),
            ('LFO', '<i>low frequency oscillator</i> : oscillateur trop lent pour s’entendre, qui fait bouger un réglage'),
            ('OTA', 'ampli dont la sortie est un courant, réglé par un autre courant (IABC)'),
            ('Percussion', 'module qui sonne seul quand une porte le frappe'),
            ('Accent', 'force d’un coup de percussion, réglée par la commande'),
            ('T ponté', 'deux condensateurs et une résistance en T, une autre par-dessus : autour d’un AOP, il sonne comme une peau'),
            ('Porte', 'signal « touche enfoncée » ; à ne pas confondre avec une porte logique'),
            ('Coupure', 'fréquence où le filtre a perdu 3 dB, soit 29 % de l’amplitude'),
            ('Résonance (Q)', 'bosse du filtre juste avant la coupure'),
            ('Harmonique', 'son pur dont la fréquence est un multiple de celle de la note'),
            ('Cent', 'un centième de demi-ton'),
            ('Hystérésis', 'deux seuils différents selon le sens : le montage retient son état entre les deux'),
            ('Patch', 'l’ensemble des cordons et des réglages d’un son'),
        ]),
    ]
