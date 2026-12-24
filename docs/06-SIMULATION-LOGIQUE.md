# 06 — Éditeur logique et moteur événementiel

L'éditeur logique est un éditeur de schéma numérique, à la Logisim ou Digital. On n'y place que des **portes déjà inventées**, des fils, des **bus de N bits** et des ports. Tout circuit enregistré devient une **puce réutilisable** dans un autre circuit.

## Éléments de l'éditeur

| Élément | Rôle |
| --- | --- |
| Porte inventée | Instance d'une fiche d'invention (avec son t_pd, sa puissance, sa sortance) |
| Fil | 1 bit |
| Bus | N bits (1 à 32), avec des éclateurs et des assembleurs par **tranches** (voir plus bas) |
| Étiquette | Un nom posé sur un fil : deux fils de même nom sont reliés, sans trait |
| Copies | Une porte ou une puce peut être répétée 1 à 32 fois (voir plus bas) |
| Port | Entrée ou sortie du circuit, assigné plus tard à une broche du bloc |
| Constante | 0 ou 1 |
| Horloge | Générateur de test : sur la carte ou sur une puce, elle devient une broche d'entrée |
| Quartz | Oscillateur soudé sur la carte, de 0,5 Hz à 200 MHz, 16 au plus par carte ; sur une puce, il devient une broche (D50) |
| Sous-circuit | Un autre design du joueur, vu comme une boîte à broches |
| Puce de silicium | Un sous-circuit gravé : plus rapide, plus sobre, et impossible à modifier (D47) |

## Dessiner de grands circuits

Trois outils de vrai schéma, qui ont ramené le dessin du processeur de référence de 9 958 à 3 736 segments :

- **Étiquette** (`L`) : 1 à 32 caractères ; elle prend la largeur du fil touché. Deux largeurs différentes sous le même nom sont une erreur. Une étiquette seule s'affiche en orange.
- **Tranches** d'un éclateur : une broche par tranche, dans l'ordre écrit, `haut:bas` ou un seul bit, 32 broches au plus. `F` le retourne en assembleur.

  | Écrit | Broches obtenues |
  | --- | --- |
  | `31:20, 19:15, 7` | 12 bits, 5 bits, 1 bit |
  | `31:12×1` | les bits 31 à 12, tous reliés à un seul fil (`x` et `*` marchent aussi) : utile pour étendre un signe |
  | rien | un bit par broche |

- **Copies** : une porte ×32 travaille sur des bus de 32 bits. Chaque entrée est répartie (◇, un bit par copie) ou commune (◆, la même pour toutes, par exemple l'horloge).

Clavier : `Ctrl+C`, `Ctrl+X`, `Ctrl+V` ; `G` ou glisser déplace en gardant les fils, `M` sans eux ; `Échap` annule. Une erreur montre la pièce fautive, même au fond d'un sous-circuit.

Ouvrir une puce simule sa feuille **à part**, avec ses propres entrées d'essai. Pendant ce temps la feuille du dessus est en pause : en remontant, on retrouve l'état de ses bascules, sauf si le plan a changé.

## Simulation événementielle

On ne recalcule une porte que lorsqu'une de ses entrées change.

```
file de priorité (triée par date) :
    [t=0 ns  : A ← 1]
    [t=0 ns  : B ← 1]

prendre la date t la plus ancienne, et appliquer TOUS ses événements ;
puis, une seule fois par porte connectée à un signal modifié :
    nouvelle_sortie ← évaluer(porte)
    si nouvelle_sortie ≠ sortie visée par la porte :
        annuler l'événement encore en attente de cette porte      (retard inertiel)
        si nouvelle_sortie ≠ sortie_actuelle :
            ajouter [t + t_pd(porte) : sortie ← nouvelle_sortie]
```

- **Retard inertiel** (décision D30) : une porte ne réagit pas à une impulsion plus courte que son t_pd.
- **Valeurs** : `0`, `1`, `X` (indéterminé, par ex. au démarrage ou en conflit), `Z` (haute impédance, pour les bus 3 états).
- **Conflits** : deux sorties actives sur le même fil donnent `X` et un avertissement (court-circuit). Dans le monde, cela crée un échauffement.
- **Boucles combinatoires** : détectées à la compilation (recherche de cycle dans le graphe des portes, hors bascules déclarées) et signalées.

## Hiérarchie

- Un sous-circuit garde ses broches et son nom dans l'éditeur.
- À la **compilation**, la hiérarchie est aplatie en une seule netlist de portes.
- La récursion (un circuit qui se contient lui-même) est interdite et détectée.

## Analyse temporelle statique

À la compilation, le mod cherche le **chemin critique** : le chemin combinatoire le plus lent entre deux éléments mémoire (ou entre une entrée et une sortie).

```
f_max = 1 / (t_clk→q + t_critique + t_setup)
```

Exemple illustratif avec des portes à 10 ns : un additionneur à propagation de retenue sur 32 bits traverse environ 2 portes par bit, soit ~64 portes, donc ~640 ns. On obtient f_max ≈ 1,5 MHz. Avec une anticipation de retenue (carry-lookahead), on gagne un ordre de grandeur. **Le joueur a intérêt à optimiser, comme en conception réelle.**

L'éditeur affiche le chemin critique en surbrillance.

## Puissance

```
P_totale = Σ P_statique  +  α · C · V² · f       (dynamique, en CMOS)
```

En première version, on peut simplifier : la puissance dynamique d'une porte = énergie par commutation (mesurée au banc) × nombre de commutations par seconde (compté par le moteur).

## Sorties d'un design logique

| Sortie | Ère | Description |
| --- | --- | --- |
| Carte à puces discrètes | 3–4 | Chaque porte est faite de ses transistors, soudés sur un PCB : 4 096 portes au plus par carte. |
| Circuit intégré sur mesure | 4–5 | Le design entier devient un jeu de masques. Le nombre de transistors fixe la surface, qui fixe le rendement (`07-FABRICATION.md`). La puce se soude ensuite sur une carte, à côté d'autres puces ou de portes en transistors : 32 768 portes au plus en tout. |

## Implémentation (pistes)

- `sim.logic.Netlist` : portes, signaux, connexions (après aplatissement).
- `sim.logic.EventSimulator` : file de priorité (`PriorityQueue<Event>`), temps en picosecondes (`long`) pour éviter les erreurs d'arrondi.
- `sim.logic.TimingAnalyzer` : tri topologique, puis plus long chemin dans le graphe orienté acyclique (DAG).
- Dans le monde, une carte logique avance de 50 ms simulées par tick, plafonnées à un budget par tick : les événements, plus les évaluations de portes au-delà de 4 par événement (un seul front d'horloge peut faire évaluer des milliers de bascules). Au-delà, la carte « rame » : elle ralentit au lieu de faire ralentir le serveur.
