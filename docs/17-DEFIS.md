# 17 — Défis notés et classement

Après « mon processeur », le jeu n'avait plus de but. Le **banc de défis** en donne : seize cahiers des charges, un banc qui mesure vraiment le circuit présenté, et une comparaison au record du joueur, à un circuit de référence et aux autres joueurs du serveur.

Décisions : D176 à D180 (`13-DECISIONS.md`). Les défis ne bloquent rien et ne donnent aucun objet.

À ajouter au tableau des documents de `CLAUDE.md` :

| Sujet | Fichier |
| --- | --- |
| Défis notés et classement | `docs/17-DEFIS.md` |

Où trouver le code :

| Fichier | Contenu |
| --- | --- |
| `sim/challenge/` | défis, bancs, mesures, empreinte d'un circuit, classement ; sans Minecraft, testé par JUnit |
| `sim/challenge/reference/` | le circuit de référence de chaque défi, dessiné en code |
| `challenge/` | essais sur le serveur, sauvegarde du classement, carnet du joueur |
| `network/Challenge…`, `block/ChallengeBenchBlock`, `client/screen/ChallengeScreen` | paquets, bloc, écran |

## 1. En jeu

1. Fabriquer un **banc de défis** : 2 fers, 1 papier, 2 fils de cuivre, 1 multimètre, 3 planches. Il n'a ni prise de courant ni emplacement.
2. Clic droit : la liste des défis, et pour chacun l'énoncé, les **noms exacts des ports**, l'alimentation, et ce qui est mesuré.
3. Dessiner la réponse à l'établi, sur un plan électronique ou logique selon le défi.
4. Revenir avec le plan sur soi, le choisir, l'essayer. Rien n'est consommé, et aucun composant ni aucune porte n'est exigé.
5. Le résultat arrive en moins d'une seconde pour la plupart des circuits. Si l'écran est fermé avant, un message l'annonce dans le chat, et l'écran le garde.

**Réussi** : chaque mesure est montrée à côté de la référence et du record **d'avant** l'essai (« — » à la première réussite). Le record à jour est dans l'énoncé. **Raté** : le message nomme le cas.

| Échec | Ce que dit l'écran |
| --- | --- |
| Sortie logique fausse | cycle d'horloge, entrées appliquées, sorties attendues, sorties lues (X ou Z compris) |
| Grandeur hors tolérance | valeur mesurée, bornes permises, conditions de l'essai (VCC, courant, fréquence) |
| Composant surchargé | son repère, la valeur atteinte et sa limite |
| Règle non respectée | la règle, et les ports ou la pièce en cause |
| Plan incorrect | le premier défaut trouvé par la vérification de l'éditeur |

## 2. Les seize défis

| Niveau | Défi | Ports | Il faut | Expérience |
| --- | --- | --- | --- | --- |
| Premiers circuits | `loaded_divider` | → OUT | 2,5 V ± 5 % sous 5 V, de 0 à 0,5 mA | 100 |
| | `full_adder` | A, B, CIN → S, COUT | additionner trois bits | 100 |
| | `low_pass` | IN → OUT | 0 dB ± 1 dB à 10 Hz, aucune bosse de plus de 1 dB, 3 dB de moins à 1 kHz ± 5 %, charge 100 kΩ | 100 |
| | `comparator` | A[4], B[4] → LT, EQ, GT | comparer sans signe | 100 |
| | `seven_segments` | D[4] → SEG[7] | afficher 0 à 9 ; bit 0 = segment a ; libre au-delà de 9 | 100 |
| Confirmé | `schmitt_trigger` | IN → OUT | seuils à 3 V et 2 V ± 5 % ; bas < 1 V, haut > 3 V, quelle que soit IN ; charge 10 kΩ | 400 |
| | `decade_counter` | CLK, RESET, EN → Q[4], CO | compter de 0 à 9 | 400 |
| | `voltage_reference` | → OUT | 3,3 V ± 5 %, VCC de 9 à 15 V, de 0 à 5 mA | 400 |
| | `adder` | A[8], B[8], CIN → S[8], COUT | additionner deux octets | 400 |
| | `amplifier` | IN → OUT | gain 10 ± 5 % de 20 Hz à 20 kHz, distorsion < 1 % à 5 V, charge 10 kΩ | 400 |
| | `crc8` | CLK, RESET, D → CRC[8] | x⁸ + x² + x + 1, poids fort d'abord, départ à 0 | 400 |
| Expert | `oscillator` | → OUT | 1 kHz ± 5 %, ≥ 2 V crête à crête, VCC de 4,5 à 5,5 V, départ en 20 ms, sans vivre sur ses condensateurs | 1 200 |
| | `multiplier` | A[4], B[4] → P[8] | multiplier sans signe | 1 200 |
| | `band_pass` | IN → OUT | centre 1 kHz ± 5 %, Q = 10 ± 20 %, 0 dB ± 3 dB, charge 100 kΩ | 1 200 |
| | `serial_receiver` | CLK, RESET, RX → DATA[8], VALID | 8N1, 8 cycles par bit, dérive de ± 2 % ; RESET agit même au milieu d'un octet | 1 200 |
| | `alu` | A[8], B[8], OP[3] → Y[8], ZERO | six opérations : +, −, ET, OU, OU exclusif, A < B | 1 200 |

Alimentation des défis analogiques : 5 V pour le pont, le trigger et l'oscillateur ; ±12 V (technologie Audio) pour les autres.

L'expérience d'un niveau mène un joueur neuf à environ 7, 17 ou 28 niveaux. Elle se gagne une fois par défi.

### Mesures des références

Les références sont des montages de cours, justes et sans astuce. L'écran montre leurs mesures, jamais leur dessin. `ReferencesTest` repasse chacune au banc et compare à cette table, tirée de `ChallengeCatalog`.

| Défi | Pièces | Deuxième mesure | Troisième mesure |
| --- | --- | --- | --- |
| `loaded_divider` | 2 | écart 4,46 % | 17,2 mW |
| `full_adder` | 50 | retard 44,9 ns | 1,28 nJ |
| `low_pass` | 2 | écart 1,07 % | coupure 20,0 dB |
| `comparator` | 172 | retard 86,3 ns | 3,09 nJ |
| `seven_segments` | 168 | retard 52,2 ns | 3,06 nJ |
| `schmitt_trigger` | 4 | écart 1,23 % | 3,78 mW |
| `decade_counter` | 318 | horloge 8,90 MHz | 4,27 nJ |
| `voltage_reference` | 5 | écart 0,624 % | 249 mW |
| `adder` | 400 | retard 180 ns | 8,74 nJ |
| `amplifier` | 3 | écart 0,0822 % | 41,2 mW |
| `crc8` | 466 | horloge 10,2 MHz | 8,40 nJ |
| `oscillator` | 8 | écart 1,56 % | 17,1 mW |
| `multiplier` | 696 | retard 240 ns | 13,8 nJ |
| `band_pass` | 6 | écart 0,19 % | coupure 39,9 dB |
| `serial_receiver` | 1 200 | horloge 7,83 MHz | 5,70 nJ |
| `alu` | 1 246 | retard 250 ns | 30,7 nJ |

## 3. Les mesures

| Mesure | Définition | Mieux |
| --- | --- | --- |
| Pièces | composants à souder ; pour un plan logique, tous les transistors de ses portes | moins |
| Retard | chemin critique d'un circuit sans mémoire (analyse statique, `06`) | moins |
| Horloge | f_max d'un circuit à bascules (même analyse) | plus |
| Énergie | énergie moyenne d'un calcul ou d'un cycle, sur 1 024 opérations toujours identiques, plus la puissance statique pendant ce temps | moins |
| Écart | plus grand écart relatif à la valeur demandée, dans toutes les conditions | moins |
| Coupure | affaiblissement de ce que le filtre doit arrêter, **dans le pire cas** : de 10 kHz à 1 MHz, et aussi de 10 à 100 Hz pour le passe-bande | plus |
| Puissance | la plus grande puissance consommée pendant l'essai (voir plus bas) | moins |

- **Une valeur a trois chiffres significatifs**, avec un plancher par mesure (0,01 % pour l'écart). Un écart plus fin que le banc n'est pas un progrès, et deux circuits équivalents sont à égalité.
- **Un plan logique est jugé en transistors séparés**, avec les caractéristiques des portes que le joueur a inventées (`05-INVENTION.md`). Une puce de silicium posée dans le plan est comptée de la même façon. Sinon, l'accès à une gravure fine déciderait du classement à la place du dessin.
- **La puissance suit l'essai** : au repos pour le pont et la référence, à chaque point du balayage pour le trigger, au repos ou en moyenne à 5 V crête pour l'amplificateur (la plus grande des deux).
- **Celle de l'oscillateur est un bilan**, sur des périodes entières : P = (E_alim + E_stockée(t₁) − E_stockée(t₂)) / (t₂ − t₁), avec E_stockée = Σ ½·C·V² + Σ ½·L·I². Un circuit qui se coupe de l'alimentation et vit sur un gros condensateur ne passe donc pas pour sobre. S'il prend plus d'un dixième de son énergie à ses réserves, il est refusé : il va s'arrêter.
- L'analyse des retards est **pessimiste** : elle additionne le chemin le plus long même s'il ne sert jamais. Elle l'est pour tout le monde.

## 4. Le banc

Le serveur relit le plan dans l'inventaire du joueur, puis calcule sur un fil à part (`PlayerTaskQueue`), un joueur après l'autre : un essai en cours par joueur, seize en attente au plus.

**Logique** (`LogicBench`)

1. Ports : noms, sens et largeurs exacts. Une sortie en plus est permise, une entrée en plus non.
2. Structure : 4 096 portes au plus, aucune boucle sans bascule. Sans horloge, aucune mémoire. Avec horloge, seulement des bascules D, branchées directement sur CLK, qui ne va nulle part ailleurs.
3. Sans horloge, **toutes** les combinaisons d'entrées sont essayées, jusqu'aux 2¹⁹ de l'UAL. Elles passent en code de Gray : un seul bit change à chaque essai.
4. Avec horloge, un juge joue de 4 000 à 40 000 cycles, à la **plus haute fréquence annoncée** (+1 % de période). La graine vient du serveur et change à chaque essai. L'état de départ est inconnu : c'est RESET qui doit l'effacer. L'ordre est tiré au hasard, mais les cas importants passent à chaque essai :
   - compteur : les 40 couples (état, RESET, EN), en 270 cycles au plus, puis des entrées au hasard ;
   - CRC : 8 000 bits au hasard, où les 512 couples (état, D) sont tous passés dans 20 000 essais sur 20 000 ;
   - récepteur série : les 256 octets dans le désordre, puis de nouveau (337 octets au moins sur 3 000 essais), avec des parasites, des octets sans bit d'arrêt, et des RESET au milieu d'un octet, que RX soit à 0 ou à 1.
5. Une sortie X ou Z est fausse, sauf là où l'énoncé laisse libre.

**Analogique** (`AnalogBench`)

1. Alimentation et prises exactes ; charge et générateur ajoutés par le banc.
2. Point de repos, balayage continu, petits signaux ou transitoire, selon le défi, avec les moteurs de `04-SIMULATION-ANALOGIQUE.md`. Pas de second solveur.
   - Filtres : 40 fréquences par décade, de 10 Hz à 1 MHz. Au-delà de 1 MHz, tout est permis, et l'énoncé le dit. La coupure du passe-bas se compte 3 dB sous le gain **à 10 Hz**, pas sous le sommet d'une bosse. Au-dessus de 10 kHz, le gain ne doit jamais repasser cette limite : un réjecteur est refusé.
   - Trigger : 1 000 points à la montée et à la descente. Les niveaux se vérifient à chacun d'eux, jusqu'au bord des seuils.
3. Un composant qui dépasserait ses limites fait rater l'essai : un record ne se gagne pas en brûlant une résistance.

**Plafonds** : 200 millions d'unités de travail en logique, 5 s de calcul estimées en analogique. Au-delà, l'essai s'arrête et le dit. Le travail est compté et non chronométré : le même circuit donne le même verdict sur toute machine.

L'oscillateur de référence a été comparé à LTspice (`ch1-astable-1khz.asc`). `ReferencesTest` garde les cas extrêmes, la fréquence à 4,5 V et la puissance à 5,5 V :

| VCC | LTspice | Banc |
| --- | --- | --- |
| 4,5 V | 984,25 Hz | 984,36 Hz |
| 5,0 V | 990,47 Hz | 990,54 Hz |
| 5,5 V | 995,54 Hz | 995,61 Hz |

## 5. Le classement

- **Pas de note globale** : elle mélangerait des nanosecondes et des transistors. Chaque défi a deux ou trois classements, un par mesure, où un joueur a au plus un record. On peut tenir les trois premières places avec trois circuits.
- **Égalités** : même rang, et le suivant saute d'autant (1, 1, 3). La plus ancienne est écrite d'abord. Le tableau montre cinq lignes ; un joueur à égalité avec la dernière y prend sa place. Le serveur marque la ligne du joueur (en jaune), sans envoyer l'identifiant de personne.
- **Copies** : chaque circuit a une empreinte (`CircuitSignature`), calculée sur ses composants, leurs valeurs et leurs liaisons. Déplacer, tourner ou renommer des pièces ne la change pas, ni ajouter un ampèremètre (un fil, sur une carte) ou une sortie que l'énoncé ne demande pas. Un circuit déjà présenté par un autre joueur compte dans le carnet de celui qui le copie (progrès et expérience compris), mais n'entre pas au classement.
- **Discrétion** : le client reçoit des noms, des valeurs, des dates et des rangs. Jamais un plan, ni une empreinte.
- **Débit** : une réponse par joueur tous les 5 ticks. Une demande arrivée trop tôt attend, et la suivante la remplace.
- **Répartition** : un histogramme en échelle logarithmique situe le joueur et la référence parmi tous les records.
- **Taille** : 256 joueurs par classement (les moins bons partent), 2 048 empreintes par défi (les plus anciennes hors classement partent).

## 6. Sauvegarde

| Donnée | Où | Versions |
| --- | --- | --- |
| Classements | `data/siliciumcraft_challenges.dat`, avec le monde principal | un défi inconnu ou plus récent est gardé et réécrit tel quel ; un défi plus ancien est abandonné |
| Carnet du joueur | pièce jointe `challenges`, avec le joueur, gardée à sa mort | la réussite reste ; les records d'une autre version sont oubliés |
| Expérience due | pièce jointe `challenge_experience_owed`, vide sauf si le joueur meurt pendant l'essai | versée à sa réapparition, même après une déconnexion |

Chaque défi porte un numéro de **version**. L'augmenter quand le banc ou l'énoncé change : ses anciennes mesures ne se comparent plus. En version 2 : `low_pass`, `band_pass`, `amplifier`, `oscillator`, `schmitt_trigger`, `decade_counter` et `serial_receiver`.

## 7. Limites connues

- Changer une valeur de très peu (1,60 kΩ → 1,61 kΩ) donne un autre circuit : la copie passe. À trois chiffres significatifs, elle finit au mieux à égalité, derrière l'original.
- En créatif, un joueur peut fabriquer un plan aux portes truquées : le serveur ne garantit que les plans enregistrés à l'établi.
- Les seuils du trigger de Schmitt sont lus au pas de 5 mV.
- L'oscillateur est observé 30 ms : un circuit alimenté pendant l'essai, mais qui s'arrête plus tard, passe. Il n'y gagne rien.
- La puissance prise au générateur d'entrée n'est pas comptée, seulement celle des alimentations.

## 8. Ajouter un défi

1. Le déclarer à la fin de son niveau dans `ChallengeCatalog` : identifiant définitif, ports, fonction ou juge, mesures. La liste de l'écran en montre 17 ; au-delà, il faudra la faire défiler.
2. Dessiner sa référence dans `sim/challenge/reference`, l'ajouter à `References`, puis lancer `ReferencesTest`, qui donne les mesures à recopier.
3. Écrire son nom (18 caractères environ, la largeur de la liste) et son énoncé dans `ChallengeTexts`, en français et en anglais. L'énoncé dit tout ce que le banc vérifie. Y écrire « ~ » pour une espace insécable : `A~+~B`, `12~V`.
4. Lancer `./gradlew runData`, et compléter les tables du §2.

## 9. Tests

| Test | Vérifie |
| --- | --- |
| `ReferencesTest` | chaque référence réussit et donne les mesures annoncées |
| `LogicBenchTest`, `AnalogBenchTest` | chaque sorte d'échec, avec son cas ; les circuits qui trompent (réjecteur, piège accordé, oscillateur coupé, niveaux qui traînent) et les circuits justes qui ne doivent pas être refusés |
| `LogicJudgesTest` | tous les cas joués à chaque essai, quelle que soit la graine |
| `CircuitSignatureTest` | même circuit redessiné, ampèremètre ou sortie en plus, circuits voisins |
| `LeaderboardTest` | records, égalités, copies, plafonds |
| `ChallengeStorageTest` | sauvegarde, versions, entrées abîmées, réponses du banc |
| `ChallengePayloadTest` | aller-retour des paquets, quelle que soit la première classe chargée : deux classes qui s'initialisent l'une l'autre se voient à moitié prêtes |
| `TableLayoutTest` | colonnes du résultat à 320 pixels de large, avec la police du jeu, dans les deux langues |
| `ChallengeTextsTest` | aucun texte oublié ; formules et unités insécables |
| `ChallengeGameTests` | succès, échec expliqué, record battu, égalité, copie, carnet relu, mort pendant l'essai, demandes trop rapides, paquets relus dans les deux sens ou refusés |
