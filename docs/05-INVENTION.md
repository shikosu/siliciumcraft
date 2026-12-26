# 05 — Mécanique d'invention

Une porte logique est **inventée** quand le joueur la câble dans l'éditeur électronique et qu'un banc de test automatique confirme sa table de vérité, avec des niveaux de tension corrects. La porte rejoint alors l'éditeur logique **avec les caractéristiques mesurées sur le circuit du joueur**.

## Flux

```
 Éditeur électronique          Banc de test                  Éditeur logique
 ┌──────────────────┐    ┌────────────────────────┐    ┌────────────────────────┐
 │ Circuit à MOSFET │───►│ 1. 2ⁿ combinaisons (DC)│───►│ Porte NAND (CMOS)      │
 │ + broches A,B,Y, │    │ 2. Marges de bruit     │ OK │ t_pd = 12 ns           │
 │   VCC, GND       │    │ 3. t_pd (transitoire)  │    │ P_stat = 0,1 µW        │
 └──────────────────┘    │ 4. Puissance, sortance │    │ fan-out = 10           │
          ▲              └───────────┬────────────┘    └────────────────────────┘
          │       échec : rapport    │
          └──────────────────────────┘
```

*(Les valeurs de l'exemple sont illustratives.)*

## Déroulement du banc de test

1. Le joueur déclare les broches du circuit : entrées, sorties, VCC, GND, et la famille visée.
2. Le banc applique les **2ⁿ combinaisons** d'entrées aux niveaux logiques de la famille (par ex. 0 V et 5 V).
3. Pour chaque combinaison, une **analyse DC** calcule les sorties. Chaque sortie doit respecter V_OL,max (pour 0) ou V_OH,min (pour 1).
4. Le banc mesure les **marges de bruit** :

   ```
   NM_H = V_OH,min − V_IH,min
   NM_L = V_IL,max − V_OL,max
   ```

   Une marge négative fait échouer l'invention.
5. Une **analyse transitoire** sur un front mesure **t_pd**, entre le passage à 50 % de l'entrée et celui de la sortie, avec une charge égale à une entrée de la même porte.
6. Le banc calcule la **puissance statique** (VCC × I_CC moyen sur toutes les combinaisons) et la **sortance** : le nombre d'entrées identiques que la sortie peut piloter en gardant V_OL et V_OH dans les limites.
7. Si la table de vérité correspond à une porte connue, elle est inventée.

## Portes reconnues

| Porte | Entrées | Type de test |
| --- | --- | --- |
| Buffer, NOT | 1 | Table de vérité |
| NAND, NOR, AND, OR, XOR, XNOR | 2 à 4 | Table de vérité |
| Verrou SR | 2 | Séquence temporelle (set, maintien, reset, maintien) |
| Verrou D, bascule D | 2 | Séquence temporelle, plus mesure de t_setup et t_clk→q |
| Tampon 3 états | 2 | Table + test de haute impédance (sortie flottante) |

Pour les éléments séquentiels, le banc envoie une **séquence** plutôt qu'une table.

En pratique (décision D32), tout circuit à 2 entrées joue d'abord une séquence de 27 changements d'entrée, qui passe par toutes les situations (entrées, état mémorisé) des trois mémoires. Si une même combinaison d'entrées donne tantôt 0, tantôt 1, le circuit a une mémoire, et ses sorties sont comparées à celles de chaque mémoire théorique. Le verrou SR reconnu est actif à 1, la bascule D sur front montant.

## Fiche d'invention

Le résultat est un item : la fiche d'invention. Elle contient le nom de la porte, la famille, t_pd, la puissance statique, la sortance et les marges de bruit. Elle sert à la fois d'ingrédient et de fiche technique, comme une vraie datasheet.

Une fiche peut aussi décrire un **module audio** (oscillateur, filtre, ampli commandé, enveloppe, convertisseur) : un plan de technologie « Audio » passe au même banc, qui mesure le module au lieu d'une table de vérité (voir `15-AUDIO.md` §6). Elle porte alors les mesures et le schéma, et ne s'apprend pas.

Un joueur peut inventer **plusieurs versions** d'une même porte (une NAND rapide mais gourmande, une autre lente mais sobre) et choisir laquelle utiliser dans chaque design. Le banc de défis (`17-DEFIS.md`) mesure un plan logique avec ces portes : une meilleure porte y fait gagner des places.

## Familles technologiques

| Famille | Construite avec | Ère | Caractère en jeu |
| --- | --- | --- | --- |
| Logique à relais | Relais | 1 | Très lente (ms), robuste, bruyante |
| Logique à tubes | Triodes | 2 | Rapide pour l'époque, chauffe, consomme beaucoup |
| RTL / DTL | Résistances, diodes, BJT | 3 | Simple, sortance faible |
| TTL | BJT multiémetteur, totem-pole | 3 | Rapide, consommation moyenne |
| CMOS | MOSFET N et P | 3–4 | Puissance statique quasi nulle ; seule famille intégrable en puce : la porte ne doit contenir que des NMOS et des PMOS (D46) |

> **Décision D21** : l'invention se fait à partir des transistors. Relais et tubes restent dans l'éditeur électronique, et leurs circuits se soudent sur une carte ; leurs lignes dans cette table décrivent une extension possible, pas le comportement actuel. Le banc les refuse, comme le régulateur et l'AOP, en citant le repère du composant (D77).

## Multijoueur

Une invention vaut pour le joueur qui l'a faite. Sa fiche d'invention est un item qu'il peut donner ou échanger (décision D23).

## Implémentation (pistes)

- `InventionBench` (dans `sim`) prend une netlist analogique et une déclaration de broches, puis renvoie un `InventionReport` (record) : succès ou échec, porte reconnue, mesures, raison de l'échec.
- La reconnaissance compare la table de vérité mesurée à une table de référence par porte (bitmask sur 2ⁿ bits).
- Côté jeu : capability ou data attachment par joueur, qui contient la liste des inventions.
