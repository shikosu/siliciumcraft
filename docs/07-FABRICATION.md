# 07 — Chaînes de fabrication

Il y a deux chaînes : une pour les **PCB** (ère 3 et plus) et une pour les **puces de silicium** (ère 4 et plus). Le lien avec la conception est direct : le trait de gravure du PCB et le **masque de lithographie** sont des items générés à partir du design du joueur.

## Chaîne silicium : six étapes

```
 Quartz + charbon                                                       Puces
      │                                                                   ▲
      ▼                                                                   │
 [1 Four à arc] ─► [2 Tirage Czochralski] ─► [3 Scie / polisseuse] ─► [4 Photolithographie]
   Si polycristallin    lingot monocristallin P      wafers polis        │  ▲ masque (design)
                                                                          ▼
                                       [6 Test, découpe, boîtier] ◄─ [5 Station de procédé]
                                                                      gravure, dopage,
                                                                      métallisation (× couches)
```

| # | Machine | Entrée | Sortie | Notes |
| --- | --- | --- | --- | --- |
| 1 | Four à arc | Quartz, charbon | Silicium polycristallin | Réduction de SiO₂ par le carbone ; purification simplifiée |
| 2 | Tireuse Czochralski | Si pur, bore (dopant) | Lingot monocristallin type P | Machine lente, très gourmande en énergie |
| 3 | Scie et polisseuse | Lingot | N wafers polis | |
| 4 | Photolithographie | Wafer, résine, **masque** | Wafer insolé | Machine la plus chère ; sa résolution définit le tier de gravure |
| 5 | Station de procédé | Wafer insolé, gaz, dopants, métal | Wafer traité (une couche) | Répétée une fois par couche |
| 6 | Testeur, découpe, mise en boîtier | Wafer fini | Puces bonnes (DIP, puis QFP), rebuts | Le rendement s'applique ici |

## Rendement : la contrainte qui pousse au progrès

Le modèle de Poisson, utilisé dans l'industrie pour une première estimation :

```
Y = exp(−A · D₀)

  Y  : fraction de puces bonnes
  A  : surface d'une puce (cm²)
  D₀ : densité de défauts (défauts / cm²)
```

Exemple : avec D₀ = 0,5 cm⁻², une puce de 0,2 cm² donne Y = e^(−0,1) ≈ 90 %. Une puce de 2 cm² donne Y = e^(−1) ≈ 37 %.

Le joueur peut donc :

- **réduire D₀** : salle blanche (blocs filtrants, sas, combinaison), pureté des matières premières ;
- **réduire A** : gravure plus fine (tier de lithographie supérieur) ou design plus compact (moins de transistors).

### Surface d'une puce (proposition)

```
A = N_transistors × surface_par_transistor(tier) + surface_pads
```

| Tier de lithographie | Surface par transistor (valeur de jeu) |
| --- | --- |
| T1 | 1·10⁻⁴ cm² |
| T2 | 1·10⁻⁵ cm² |
| T3 | 1·10⁻⁶ cm² |

*(Valeurs de gameplay à équilibrer, pas des valeurs physiques.)*

## Chaîne PCB : quatre étapes

| # | Étape | Machine | Notes |
| --- | --- | --- | --- |
| 1 | Plaque cuivrée | Presse à stratifier | Stratifié + feuille de cuivre |
| 2 | Insolation et gravure | Insoleuse, bac de gravure | Le tracé vient du design |
| 3 | Perçage | Perceuse CNC | En tier avancé : métallisation des trous (double face) |
| 4 | Assemblage | Station de soudure | Consomme les composants de la nomenclature (BOM) du design |

Les quatre machines se branchent sur le réseau en 24 V ; puissances et durées dans la décision D44.

## Masques et tracés : des items porteurs de données

Le masque et le film de gravure sont des items qui portent, en data component, une **référence au design** (identifiant et empreinte). Une modification du design invalide les masques déjà faits : il faut les refaire, comme dans la réalité.
