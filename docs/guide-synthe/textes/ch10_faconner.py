"""Chapitre 10 : façonner le son."""
from blocs import astuce, attention, calc, etapes, figure, h1, h2, h3, p, pannes, pourquoi, symptomes, table, ul
from facade import PATCHS, cordons, facade
from schemas import MESURES, courbe, figures, si, variante, virgule


def suivi(ident, colonne, t0=0.0, t1=99.0):
    """À la sortie du rack : la crête (1), mesurée toutes les 20 ms, ou la hauteur (2), toutes les 50 ms."""
    if colonne == 1:
        return [(t + .01, crete) for t, crete in PATCHS[ident]['contour'] if t0 <= t < t1]
    return [(t + .025, hz) for t, _, hz in PATCHS[ident]['suivi'] if t0 <= t < t1 and hz > 0]


def branchement(ident, legende):
    return [figure(facade(ident), legende), ul(*cordons(ident))]


def crete(ident):
    return f'{virgule(PATCHS[ident]["crete_v"], 2)} V'


def chapitre():
    fc = next(q for q in MESURES['vcf_resonant']['points'] if q['v'] == 0)['fc']
    f0 = next(n for n in MESURES['vco']['notes'] if n['v'] == 0)['hz']
    aigu = next(n for n in MESURES['vco']['notes'] if n['v'] == 5)['hz']
    lent = {n['v']: n['hz'] for n in variante('vco-lent', C1=1e-6)['notes']}
    piste = [(x, variante('relaxation-pot-R3', piste=1e5, position=x)['notes'][0]['hz']) for x in (0, .1, .25, .5, .75)]
    ar = [(x, variante('attack_release-pot-R2', piste=1e6, position=x)['relachement']) for x in (0, .1, .5, 1)]
    return [
        h1(10, 'Façonner le son'),
        p('Vous avez une voix qui marche. Ce chapitre la transforme sans rien refabriquer ou presque : on déplace des '
          'cordons, on tourne des boutons, on change une résistance. Chaque branchement a été joué par le moteur de son du '
          'mod ; les courbes montrent la crête du signal à la sortie du rack, mesurée toutes les 20 ms.'),
        h2('Les règles du jeu'),
        ul('Une <b>sortie</b> alimente autant d’entrées que vous voulez. Une <b>entrée</b> n’accepte qu’un cordon.',
           'Tous les signaux sont des tensions : vous pouvez brancher n’importe quelle sortie sur n’importe quelle entrée. '
           'Rien ne casse.',
           'Une entrée sans cordon prend la tension de son bouton. Dès qu’un cordon arrive, le bouton ne compte plus. '
           'On ne peut donc pas <b>ajouter</b> un réglage à une enveloppe.',
           'Un branchement se juge à l’oreille, mais il se prévoit par le calcul : multipliez les volts par ce que l’entrée '
           'en fait (1 octave par volt pour une hauteur, gain 0,19 par volt pour le VCA).'),

        h2('Basse : l’enveloppe ouvre aussi le filtre'),
        p('Remplacez le VCF par le filtre <b>résonant</b> et reliez l’enveloppe à deux entrées : la commande du VCA et la '
          'hauteur du VCF. Le son s’ouvre brillant, puis s’assombrit pendant le déclin. C’est le son de basse synthétique '
          'classique.'),
        *branchement('basse', 'Basse : une seule enveloppe pilote le volume et le timbre.'),
        calc(f'coupure = {virgule(fc, 3)} Hz × 2^V(enveloppe)',
             f'au sommet, 4,29 V : {virgule(fc, 3)} × 2^4,29 = {virgule(fc * 2 ** 4.29 / 1000, 3)} kHz      '
             f'au maintien, 2,46 V : {virgule(fc * 2 ** 2.46 / 1000, 3)} kHz'),
        p(f'Jouez dans le grave, deux octaves sous le do du milieu. La crête n’est que de {crete("basse")} : le filtre '
          'résonant a un gain de 0,21 dans sa bande passante (chapitre 5). Montez le volume, ou prenez un VCA avec '
          'R7 = 47 kΩ, dont le gain passe de 0,95 à 1,65 (chapitre 6).'),

        h2('Nappe : une attaque lente'),
        p('Prenez l’enveloppe <b>attaque / relâchement</b> avec R1 = 100 kΩ au lieu de 10 kΩ. L’attaque passe de 29 ms à '
          f'{virgule(variante("attack_release", R1=1e5)["attaque"] * 1000, 3)} ms : le son gonfle, puis s’éteint en '
          'plus d’une seconde. L’enveloppe ouvre aussi le filtre, comme pour la basse.'),
        figure(facade('nappe'), 'Nappe : les mêmes cordons que la basse, avec le filtre passe-bas et l’enveloppe AR lente.'),
        figures(courbe([('', suivi('basse', 1, 0, .8))], 'temps (s)', 'crête (V)', 'Basse : une note de 0,4 s', y=(0, 1)),
                courbe([('', suivi('nappe', 1))], 'temps (s)', 'crête (V)', 'Nappe : une note de 1 s', y=(0, 5)),
                legende='La basse démarre d’un coup ; la nappe monte, tient, puis retombe lentement.'),

        h2('Tambour électronique : l’enveloppe tire la hauteur'),
        p('Débranchez le clavier de la hauteur du VCO et mettez l’enveloppe à la place. Avec une enveloppe '
          'courte (AR, R1 = 1 kΩ, R2 = 100 kΩ), la note plonge de cinq octaves en une fraction de seconde : c’est un « piou » '
          'de tambour électronique. Appuyez très brièvement sur une touche ; toutes donnent le même son. Pour une peau qui résonne, '
          'construisez plutôt le module <b>percussion</b> du chapitre 11.'),
        *branchement('percussion', 'Tambour électronique : la même enveloppe pilote la hauteur et le volume.'),
        calc(f'à 5 V : {virgule(f0, 4)} Hz × 2^5 = {virgule(f0 * 32 / 1000, 3)} kHz (banc : {virgule(aigu / 1000, 3)} kHz)      '
             f'à 0 V : {virgule(f0, 4)} Hz'),
        figures(courbe([('', suivi('percussion', 2, 0, .75))], 'temps (s)', 'hauteur (Hz)', 'Tambour électronique : la hauteur', log_y=True,
                       y=(200, 10000)),
                courbe([('', suivi('percussion', 1, 0, .75))], 'temps (s)', 'crête (V)', 'Tambour électronique : le volume', y=(0, 2.5)),
                legende='La hauteur et le volume tombent ensemble. Le VCF, réglé à +3 V, adoucit le tout début, trop aigu.'),

        h2('Fabriquer un oscillateur lent (LFO)'),
        p('Un <b>LFO</b> (low frequency oscillator) oscille trop lentement pour s’entendre : il sert à faire bouger un '
          'réglage. Le mod n’a pas de module LFO tout fait, mais vos deux oscillateurs en deviennent un si vous agrandissez '
          'leur condensateur.'),
        table(['LFO', 'Changement', 'Fréquence', 'Forme'], [
            ('Oscillateur simple', 'R3 = 100 kΩ, C1 = 1 µF', f'{virgule(variante("lfo", C1=1e-6, R3=1e5)["notes"][0]["hz"], 3)} Hz', 'carré, ±5 V'),
            ('Oscillateur simple, plus lent', 'R3 = 100 kΩ, C1 = 10 µF', f'{virgule(variante("lfo", C1=1e-5, R3=1e5)["notes"][0]["hz"], 3)} Hz', 'carré, ±5 V'),
            ('LFO doux', 'le premier, avec R5 = 1 kΩ', f'{virgule(variante("lfo-doux", C1=1e-6, R3=1e5, R5=1e3)["notes"][0]["hz"], 3)} Hz', 'carré, ±0,95 V'),
            ('VCO lent', 'VCO avec C1 = 1 µF', f'{virgule(lent[-2], 2)} Hz à −2 V ; {virgule(lent[0], 3)} Hz à 0 V ; {virgule(lent[3], 3)} Hz à +3 V',
             'triangle, ±5 V, réglable au bouton'),
        ]),
        pourquoi('1 µF et pas 100 µF',
                 'Au-delà de 10 µF, le mod n’accepte qu’un condensateur polarisé. Il ne supporte pas une tension inversée, '
                 'or celle de C1 change de signe à chaque période. On agrandit donc plutôt la résistance.'),

        h2('Trémolo : le volume bat'),
        p('Branchez un LFO sur la commande du VCA, à la place de l’enveloppe. Le carré coupe et rouvre le son ; le triangle '
          'du VCO lent, réglé à +2 V (4,1 Hz), donne un battement plus doux.'),
        *branchement('tremolo-doux', 'Trémolo doux : le VCO lent, en emplacement 5, commande le VCA.'),
        figures(courbe([('', suivi('tremolo', 1))], 'temps (s)', 'crête (V)', 'Trémolo avec le carré', y=(0, 5)),
                courbe([('', suivi('tremolo-doux', 1))], 'temps (s)', 'crête (V)', 'Trémolo avec le triangle', y=(0, 5)),
                legende='Le LFO descend à −5 V : sous 0 V, le VCA est fermé. Le son est donc '
                        'coupé la moitié du temps.'),
        p('Sans enveloppe, le son ne s’arrête plus quand vous lâchez la touche : le VCA ne connaît que le LFO.'),

        h2('Sirène : deux notes sans clavier'),
        p('Reliez le LFO doux à la hauteur du VCO. Son carré de ±0,95 V fait sauter la note entre deux hauteurs.'),
        figure(facade('sirene'), 'Sirène : deux modules et deux cordons.'),
        calc(f'{virgule(f0, 4)} × 2^(−0,951) = {virgule(f0 * 2 ** -.951, 3)} Hz      {virgule(f0, 4)} × 2^(+0,951) = {virgule(f0 * 2 ** .951, 3)} Hz',
             'mesuré à la sortie du rack : 136 Hz et 508 Hz'),
        p('Pour un écart de n demi-tons entre les deux notes, il faut une amplitude de ±n/24 V. Le pont R4 et R5 de '
          'l’oscillateur simple la fixe (chapitre 3) : diminuez R5 pour rapprocher les notes.'),

        h2('Balayage : le filtre se promène'),
        p('Le VCO lent pilote cette fois la hauteur du filtre <b>résonant</b>. La coupure parcourt dix octaves. Quand elle '
          'passe sur la note, la résonance la fait ressortir ; quand elle descend dessous, le son disparaît.'),
        *branchement('balayage', 'Balayage : le bouton du VCO est à −1 V, celui du VCO lent à 0 V.'),
        figures(courbe([('', suivi('balayage', 1))], 'temps (s)', 'crête (V)', 'Balayage : le volume suit la coupure', largeur=178,
                       hauteur=46, y=(0, 4)),
                legende=f'Une période dure environ 1 s ({virgule(lent[0], 3)} Hz). Les pics sont les passages de la résonance sur la '
                        'note de 131 Hz.'),

        h2('Le filtre qui suit le clavier'),
        p('Avec le bouton du VCF fixe, les notes aiguës sont plus sourdes que les graves : la coupure ne bouge pas, la note '
          'monte. Tirez un second cordon de la prise <b>clavier, hauteur</b> vers la hauteur du VCF. La coupure suit alors la '
          'note, octave pour octave, et le timbre reste le même sur tout le clavier.'),
        figure(facade('suivi'), 'Suivi du clavier : la prise de hauteur alimente le VCO et le VCF.'),
        calc(f'filtre résonant : coupure / note = {virgule(fc, 3)} / {virgule(f0, 4)} = {virgule(fc / f0, 3)}, à toutes les hauteurs'),
        p('Ce rapport ne change pas d’une touche à l’autre : chaque harmonique garde donc le même gain, et le timbre reste le '
          'même. Le sommet de la résonance suit aussi, toujours à deux fois la note (chapitre 5). Mesuré sur trois octaves '
          '(263, 526 et 1 053 Hz), la crête reste entre 0,86 et 0,88 V.'),

        h2('Des boutons en façade'),
        p('Un <b>potentiomètre</b> dessiné dans un module devient un bouton de sa façade. Il y en a 4 au plus par module, '
          'dans l’ordre de leurs repères. Quand vous en tournez un, le mod remesure le module au banc : ce que vous '
          'entendez est bien le nouveau circuit.'),
        *etapes(
            'Dans l’éditeur, remplacez la résistance par un potentiomètre (repère <code>RV1</code>).',
            'Reliez son <b>curseur</b> W à sa broche 1 : il devient une résistance variable. Position 0 : toute la piste. '
            'Position 100 % : presque 0 Ω.',
            'Ajoutez une résistance fixe en série, le <b>talon</b>, pour ne jamais tomber à 0 Ω.',
            'Repassez au banc, refaites la carte et le module : le schéma a changé.'),
        table(['Oscillateur simple, R3 = 100 kΩ variable'] + [f'{round(x * 100)} %' for x, _ in piste],
              [['Note mesurée'] + [f'{virgule(hz, 3)} Hz' for _, hz in piste]]),
        table(['Enveloppe AR, R2 = 1 MΩ variable'] + [f'{round(x * 100)} %' for x, _ in ar],
              [['Relâchement mesuré'] + [si(t, 's', 3) for _, t in ar]]),
        p('Pour l’oscillateur, la note bouge peu au début de la course et beaucoup à la fin : f est proportionnelle à 1/R. '
          'C’est la raison d’être du convertisseur exponentiel du VCO.'),
        attention('À 100 %, sans talon, l’oscillateur simple part à 104 kHz : inaudible. Avec un talon de 4,7 kΩ, il '
                  f's’arrête à {virgule(variante("relaxation-talon", R3=4.7e3)["notes"][0]["hz"], 3)} Hz.'),
        table(['Bouton utile', 'Remplacez', 'Effet'], [
            ('Résonance', 'R20 du VCF résonant', 'Q de 1,8 à 100 kΩ, 4,5 à 270 kΩ, 13,6 à 1 MΩ'),
            ('Volume de la voix', 'R7 du VCA', 'gain de 0,35 à 10 kΩ, 1,65 à 47 kΩ'),
            ('Attaque', 'R1 de l’enveloppe AR', '3 ms à 1 kΩ, 248 ms à 100 kΩ'),
            ('Maintien', 'R2 de l’enveloppe ADSR', '3,95 V à 22 kΩ, 1,6 V à 220 kΩ'),
        ]),

        h2('Ce que le mod ne permet pas (encore)'),
        table(['Vous voulez', 'Pourquoi ce n’est pas possible', 'Ce que vous pouvez faire'], [
            ('Un vibrato au clavier', 'l’entrée de hauteur du VCO n’a qu’un cordon : clavier <b>ou</b> LFO', 'mettre le LFO sur le VCF ou sur le VCA'),
            ('Un accord', 'une note à la fois au clavier, un VCO par voix', 'plusieurs racks, chacun avec sa voix et son clavier, ou un séquenceur commun'),
            ('Mélanger deux VCO, ou une voix et une percussion', 'pas de module mélangeur ; un module n’a qu’une entrée audio', 'deux racks et deux haut-parleurs côte à côte'),
            ('Du bruit, de l’écho', 'ces modules n’existent pas ; leur ajout est une question ouverte du projet (Q13)', '—'),
        ]),
        h2('En cas de panne'),
        symptomes(('Le son ne s’arrête plus', 'VCA sur un LFO ou son bouton', 'reliez l’enveloppe à la commande du VCA'),
                  ('Le bouton de hauteur ne fait rien', 'un cordon occupe l’entrée', 'clic droit sur la prise pour le retirer')),
        pannes(('%s refusé par le banc : %s', 'le bouton a mené le circuit hors des limites du banc ; le module se tait', 'ramenez le bouton, ou ajoutez un talon'),
               ('Remesure en cours…', 'le banc travaille : de 0,02 à 10 s environ', 'attendez ; l’ancien son continue pendant ce temps')),
    ]
