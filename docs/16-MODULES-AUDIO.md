# 16 — Recettes de modules à OTA et JFET

Des montages complets pour le synthé de `15-AUDIO.md` : schémas, valeurs, équations et mesures du banc.

Tous les montages sont vérifiés sur le banc audio (carte ±12 V) : §1 à §6 par `OtaModulesTest.java`, §7 par `ModuleExampleTest.java`, §8 par `ConverterBenchTest.java`, §9 par `PercussionBenchTest.java`.
Notations : `[11k]` résistance, `||C` condensateur, V_T = 25,85 mV.

**Dans le jeu**, ces montages sont déjà dessinés, sauf la grosse caisse (§9) : dans l'éditeur électronique, sur une feuille vide en technologie Audio, le bouton « Montages d'exemple… » les propose (D155). `ModuleExampleTest.java` vérifie que chaque dessin est bien le circuit décrit ici.

| Montage d'exemple | Où | Repères à régler |
| --- | --- | --- |
| Oscillateur simple | §7 | R3 ou C1 : la note |
| VCO, 1 V/octave | §1 et §2 | C1 : le registre |
| VCF passe-bas, VCF résonant, VCF à JFET | §1 et §3 | C1 et C2 : la coupure ; R20 du résonant : la crête |
| VCA | §4 | R7 : le gain |
| Enveloppe AR | §5 | R1 : l'attaque ; R2 : le relâchement |
| Enveloppe ADSR | §6 | R1 : l'attaque ; R2 et R3 : le maintien ; C1 : le relâchement |
| Convertisseur 8 bits | §8 | — |

Dans le convertisseur exponentiel (§1), R3 et R4 sont le 560 kΩ et le 24 kΩ, R5 le 4,7 kΩ, C9 le 1 nF, RL0 et RL1 les 10 kΩ des sorties.

## 0. Rappels

**L'OTA** sort un courant, réglé par un autre courant I_ABC :

```
I_s = I_ABC · tanh((v+ − v−) / (2·V_T))        g_m = I_ABC / (2·V_T)
```

Trois règles :

1. **Jamais d'I_ABC sans résistance** : limite 2 mA.
2. **En linéaire, moins de 20 mV entre les entrées**, avec un pont diviseur.
3. La broche IABC est à environ V− + 1,3 V, soit −10,7 V. Une résistance vers une commande de 0 à 5 V ne sait donc pas l'éteindre : il faut une **source de courant**.

Deux effets du jeu comptent aux très petits courants : chaque jonction fuit de 1 nS, et chaque nœud de la carte a 1 GΩ vers la masse.

## 1. Convertisseur exponentiel 1 V/octave (commun au VCO et au VCF)

```
CV (jack hauteur) ──[11k]──┬── base Q1                   base Q2 ── masse
                         [220]                               
                          masse

              E ──┬──── émetteur Q1 (PNP) ──── émetteur Q2 (PNP)
                  ├──|<|── masse      D9 : anode à la masse, cathode sur E
                  └──[4,7k]── sortie de U9

   collecteur Q1 = K1 ──[560k]──[24k]── VEE          collecteur Q2 ──[10k]── IABC

   U9 (TL072) : (+) = masse, (−) = K1, 1 nF entre sa sortie et K1
```

Fonctionnement : U9 maintient K1 à 0 V, donc Q1 conduit I₀ = 12 V / 584 kΩ = 20,55 µA. La commande abaisse la tension base-émetteur de Q2 par rapport à Q1 :

```
I_ABC = I₀ · exp(V_b / V_T)        V_b = CV · 220 / (1 000 + 11 000 + 220) = 18,00 mV/V
```

Le courant double tous les V_T·ln 2 = 17,92 mV. Le diviseur donne donc 1,0047 octave par volt, soit **+5,7 cents par volt**. Le 1 kΩ du jack fait partie du calcul.

**Attention à D9.** Sans elle, U9 part en butée basse à la mise sous tension et les jonctions base-émetteur (6 V) grillent : le banc refuse le module.

Pour un deuxième courant identique (VCF), ajouter Q3 comme Q2 : base à la masse, émetteur sur E, collecteur par 10 kΩ. Dans le jeu, tous les transistors sont appariés et il n'y a pas de dérive en température.

## 2. VCO triangle

```
                  U1 (OTA)                      U2 (TL072, suiveur)
      P ────────│+         │
                │     OUT ─┼── CAP ──┬────────│+        │
      M ────────│−         │        ||3,9n    │      out├──┬── TRI ── jack audio
                    │IABC          masse    ┌─│−        │  │
              convertisseur                 └─────────────┘

      U3 (TL072, bascule) : (−) = TRI, (+) = H, sortie = CMP
      CMP ──[11k]── H ──[10k]── masse
      CMP ──[22k]── P ──[470]── masse        M ──[470]── masse
```

**Principe.** Quand CMP est haut, l'OTA charge le condensateur avec +I_ABC, et le triangle monte. Au seuil haut, U3 bascule, le courant s'inverse et le triangle descend. Ici l'OTA sert d'**interrupteur** : on lui envoie exprès ±0,22 V pour le saturer (la règle des 20 mV ne vaut qu'en linéaire).

**Équations.**

```
V_seuil = V_sat · 10 / 21 = 10,55 · 0,476 = 5,02 V        (V_sat = 12 − 1,33, chargée par les ponts)
f = I_ABC / (4 · C · V_seuil)                              C = 3,9 nF + 5 pF
```

**Retard de la bascule** : t_d ≈ 0,8 µs (vitesse de balayage de 20 V/µs, plus le temps de démarrer). La période devient T = 1/f + 4·t_d, ce qui rend les aigus un peu trop bas.

**Mesures** (justesse par rapport à la note à 0 V) :

| CV (V) | −5 | −4 | −3 | −2 | −1 | 0 | +1 | +2 | +3 | +4 | +5 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| f (Hz) | 8,49 | 16,61 | 32,91 | 65,62 | 131,21 | 262,73 | 526,24 | 1053 | 2106 | 4196 | 8312 |
| justesse (cents) | +58 | +20 | +4 | −2 | −2 | 0 | +3 | +4 | +3 | −3 | −20 |

- Plage : 9,9 octaves. De −3 à +4 V (7 octaves), la justesse reste sous 5 cents.
- Amplitude : 5,02 V de crête (jusqu'à 5,14 V à +5 V). Puissance : 0,17 W.
- À −5 V, les fuites (environ 32 nA sur 0,63 µA) rendent la note trop haute.

## 3. VCF passe-bas, 12 dB/octave

```
   IN ──[56k]── P1 ──[220]── masse          V1 ──[56k]── P2 ──[220]── masse
   V1 ──[56k]── M1 ──[220]── masse          OUT ─[56k]── M2 ──[220]── masse

   U1 (OTA) : +P1, −M1, sortie A            U2 (OTA) : +P2, −M2, sortie B
   A ──||470p── masse                       B ──||470p── masse
   U3 suiveur : A → V1                      U4 suiveur : B → OUT
   IABC de U1 et U2 : Q2 et Q3 du convertisseur
```

**Une cellule** est un passe-bas du premier ordre : l'OTA compare l'entrée et la sortie (toutes deux divisées par k) et charge C jusqu'à l'égalité.

```
k = 220 / 56 220 = 1/255          (un peu moins quand l'OTA charge le pont)
f_p = g_m · k / (2π·C) = I_ABC · k / (2·V_T · 2π·C)          C = 470 pF + 5 pF
deux cellules : coupure à −3 dB  f_c = f_p · √(√2 − 1) = 0,644 · f_p
```

L'écart entre les entrées vaut au plus 5 V / 255 = 19,6 mV.

**Mesures.**

| CV (V) | −5 | −3 | −1 | 0 | +1 | +3 | +5 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| f_c mesurée (Hz) | 11,2 | 42,7 | 170 | 339 | 680 | 2724 | 10 811 |
| f_c théorique (Hz) | 11,1 | 42,6 | 169 | 339 | 678 | 2718 | 10 760 |

- Gain : 0,966 en bande passante (le 1 kΩ du jack et la résistance de sortie de l'OTA). Il baisse à 0,93 à −5 V.
- Pente lue entre 4·f_c et 8·f_c : 11,15 dB/octave (l'asymptote est à 12).
- Distorsion à petit niveau dans la bande : moins de 0,001 %. Puissance : 0,21 W.

### Variante à suiveurs JFET (2N5457)

Remplacer U3 et U4 par deux JFET en suiveurs :

```
   drain = VCC      grille = A      source = V1 ──[12k]── VEE        (de même B → OUT)
```

Le suiveur a un gain g_m·R / (1 + (g_m + g_ds)·R) = **0,943** (R = 12 kΩ en parallèle avec 56 kΩ, courant de repos 1 mA). La coupure baisse d'autant : 318 Hz à 0 V au lieu de 339 Hz. La boucle corrige le décalage V_GS : la sortie reste centrée sur 0 V. Distorsion : 0,12 %. Puissance : 0,19 W.

### Version résonante

Mêmes pièces, avec trois changements :

```
   IN ──[270k]── P1          (au lieu de 56k)
   OUT ──[56k]── M1          (le retour vient de la sortie finale)
   V1 ──[270k]── M1          (retour d'amortissement)
   M2 ──[220]── masse seulement   (la 2e cellule devient un intégrateur pur)
```

```
f0 = g_m·k / (2π·C)         Q ≈ 270k / 56k = 4,8   (4,47 avec la résistance de sortie des OTA)
gain en bande passante ≈ 56/270 = 0,207        crête ≈ Q × gain ≈ 0,93
```

**Pourquoi 270 kΩ à l'entrée ?** À la résonance, l'écart entre les entrées des OTA est Q fois plus grand. Avec 270 kΩ il vaut 18 mV pour ±5 V. Avec 56 kΩ il monterait à près de 90 mV.

**Mesures.**

| CV (V) | −5 | −3 | −1 | 0 | +1 | +3 | +5 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| f_c (Hz) | 26,0 | 101 | 402 | 805 | 1613 | 6464 | 25 600 |
| crête / gain passant | 3,84 | 4,31 | 4,45 | 4,48 | 4,49 | 4,53 | 4,62 |

f_c est le point à −3 dB, au-delà du pic. Le pic lui-même est à f0, soit 520 Hz à 0 V : la bande passante y sort à 0,207 et le pic à 0,93, donc jamais plus fort que l'entrée.

Dans le grave, la crête baisse un peu : l'isolement de 1 GΩ de la carte charge les condensateurs, et il compte quand le courant de commande est très faible. Puissance : 0,21 W.

## 4. VCA (ampli commandé)

```
  Source de courant commandée
   CV (0 à 5 V) ── (+) U1 (−) ── EM
   sortie U1 ──[10k]── B ──── base Q1 (NPN)        D1 : anode à la masse, cathode sur B
   émetteur Q1 = EM ──[10k]── masse
   collecteur Q1 = K ── base et collecteur de Q2 (PNP, émetteur VCC) ── base de Q3 (PNP, émetteur VCC)
   collecteur Q3 ──[12k]── IABC

  Chemin du son
   IN ──[56k]── P ──[220]── masse          M ──[220]── masse
   U2 (OTA) : +P, −M, sortie O             O ──[27k]── masse
   U3 (TL072) suiveur : O → OUT ── jack audio
```

**Équations.**

```
I_ABC = (CV / 10k) · 100/101 / 1,02          (α de Q1, puis miroir à β = 100)
gain  = k · g_m · R_L                        k = 220 / 57 220 (pont, avec le 1 kΩ du jack)
R_L   = 27 kΩ en parallèle avec r_o = 1,6 kV / I_ABC
```

- D1 protège Q1 si U1 part en butée basse.
- La résistance de 12 kΩ limite I_ABC à 1,9 mA dans le pire cas.

**Mesures.**

| CV (V) | 0 | 1 | 2 | 3 | 4 | 5 |
| --- | --- | --- | --- | --- | --- | --- |
| gain mesuré | 0,00018 | 0,194 | 0,386 | 0,576 | 0,765 | 0,951 |
| gain théorique | 0,00018 | 0,194 | 0,386 | 0,576 | 0,765 | 0,951 |

- Loi linéaire. Fuite à 0 V : −74,9 dB (90 nA de fuites devant 485 µA).
- Entrée de l'OTA : 18,9 mV pour ±5 V.
- Distorsion : 1,06 %, presque toute en harmonique 3. h₃/h₁ = −1,06 % mesuré, −1,08 % pour tanh(x·cos θ) avec x = 18,9 mV / (2·V_T).
- La commande ne s'entend pas (moins de 0,4 mV en sortie). Puissance : 0,12 W.

## 5. Enveloppe attaque / relâchement

```
   porte G ── (+) U2 (−) ── X
   sortie U2 ──|>|── X            (D1 : anode vers U2, cathode sur X)
   X ──[10k]── C ──[470k]── G
   C ──||1µ── masse
   U1 suiveur : C → OUT ── jack commande
```

**La diode « idéale ».** Une diode seule perd environ 0,5 V : la fin de la charge passe alors par la résistance de relâchement, et l'attaque dure 115 ms au lieu de 29. Placée dans la boucle de U2, sa chute est compensée : X vaut exactement 5 V.

```
attaque      t_A = 3·τ_A      τ_A ≈ (10k // 470k) · 1 µF      → 29,4 ms
relâchement  t_R = 3·τ_R      τ_R = (470k + 1k) · 1 µF        → 1,41 s
```

(3·τ est le temps pour arriver à 5 % de la fin.)

| Grandeur | Mesure | Théorie |
| --- | --- | --- |
| attaque | 29,40 ms | 29,40 ms |
| relâchement | 1,398 s | 1,411 s |
| sommet | 5,000 V | 5 V |

Puissance : 0,07 W. Régler 10k change l'attaque, 470k le relâchement.

## 6. Enveloppe ADSR

```
   porte G ── (+) U2 (−) ── X           sortie U2 ──|>|── X
   X ──[4,7k]── B
   B ──[100k]── C    et    B ──+||10µ── C       (en parallèle)
   C ──[100k]── masse et    C ──||1µ── masse    (en parallèle)
   U1 suiveur : C → OUT
```

Le 10 µF est un condensateur **polarisé**, son + côté B : D1 ne laisse passer le courant que dans ce sens, donc il ne se charge jamais à l'envers.

**Fonctionnement.** Au début, le 10 µF est vide : il court-circuite les 100 kΩ, et la sortie monte vite. Puis il se charge, et la sortie redescend jusqu'au pont diviseur. Au relâchement la diode se bloque, et le 1 µF se vide seul.

```
maintien     S = 5 V · 100 / (4,7 + 100 + 100) = 2,44 V
attaque      ≈ 3 · 4,7k · (1µ en série avec 10µ)              ≈ 13 ms (ordre de grandeur)
déclin       ≈ 3 · (100k // 104,7k) · (1µ + 10µ)              ≈ 1,7 s
relâchement  = 3 · 100k · 1 µF                                = 0,30 s
```

| Grandeur | Mesure | Théorie (intégration numérique) |
| --- | --- | --- |
| attaque | 11,52 ms | 11,46 ms |
| sommet | 4,292 V | 4,293 V |
| déclin | 1,669 s | 1,677 s |
| maintien | 2,459 V | 2,443 V |
| relâchement | 0,298 s | 0,300 s |

Le maintien mesuré est un peu plus haut : le condensateur polarisé fuit, en parallèle avec R2. La théorie compte un condensateur parfait.

**Limites à dire au joueur.**

- Les réglages ne sont pas tout à fait indépendants : la résistance de masse change le maintien et le relâchement.
- Le 10 µF met environ 1 s (100k · 10µ) à se vider. Une note rejouée plus tôt a un sommet plus bas.

## 7. Oscillateur simple

Le premier module à construire : un seul AOP audio, sans entrée. Il donne un signal carré.

```
   (+) U1 ──┬──[R1 100k]── sortie U1            (−) U1 ──┬──[R3 10k]── sortie U1
            └──[R2 100k]── masse                         └──||C1 100n── masse

   sortie U1 ──[R4 10k]──┬── jack audio
                         └──[R5 10k]── masse
```

C1 se charge vers la sortie. Quand il atteint la moitié de V_sat (pont R1-R2), la sortie bascule et il repart dans l'autre sens. R4 et R5 divisent par deux, pour ramener la sortie aux ±5 V d'un signal audio.

```
T = 2 · R3 · C1 · ln(1 + 2·R2/R1) = 2 · 1 ms · ln 3 = 2,197 ms        f = 455 Hz
```

Mesures : 454,2 Hz, 5,02 V de crête, 0,05 W.

## 8. Convertisseur 8 bits

```
   D0 à D7 ──[200k]── une échelle R-2R (100k entre deux barreaux, 200k de fin) ── (+) U1
   (−) U1 ──┬──[RF 1k]── sortie U1 ── jack hauteur
            └──[RG 15k]── masse
```

```
V = N · (5 V / 256) · (1 + 1/15) = N / 48 V
```

Un demi-ton vaut 1/12 V, donc 4 pas (D149) : on envoie 4 fois le numéro de la note.

## 9. Grosse caisse

Une grosse caisse analogique : une impulsion frappe un filtre très résonant, dont la note descend pendant le coup. C'est le montage de référence du module percussion (D157).

```
 porte ─► C3, R7 ─► U2 ─► Q4, Q1 ─┬─► R3, R4 ─► résonateur U1 ─► R23, C6 ─► U4 à diodes ─► audio
        dérivateur  comp.  accent │                 ▲    ▲
                                  │                 │    └── U3 : rend une part des pertes (RV2)
                                  └─► C4 ─► Q2, Q5 ─┘
                                      chute de la note ; Q3 et la hauteur règlent sa durée
```

**Jacks** : J2 porte, J3 commande (l'accent), J4 hauteur, J1 audio en sortie. J3 et J4 peuvent rester débranchés : ils valent alors 0 V.

**Déclenchement.** C3 et R7 font du front une pointe de 0,4 ms. U2 la compare à V_ref = 12 · 33/(100 + 33) = 3,0 V et donne une impulsion d'environ 0,2 ms. Tenir la porte ne prolonge donc rien.

```
   porte ──[jack 1k]──||C3 10n──┬──► (+) U2          (−) U2 ◄── V_ref ──[R5 100k]── +12 V
                               [R7 39k]                         [R6 33k]
                                0 V                              0 V
```

**Accent.** Q4 (PNP) limite la hauteur de l'impulsion à la tension de J3, plus une jonction ; Q1 la donne avec du courant.

**Résonateur** en T ponté : C1 = C2 = 15 nF, R1 = 1 MΩ de la sortie à l'entrée −, et R_bas du milieu à la masse.

```
f = 1 / (2π · C · √(R_bas · R1))          R_bas = (RV1 + R2) ∥ R10
```

| RV1 | R_bas | f calculée | f mesurée |
| --- | --- | --- | --- |
| 0 | 10 kΩ ∥ 470 kΩ = 9,8 kΩ | 107,2 Hz | 107,1 Hz |
| 50 kΩ | 60 kΩ ∥ 470 kΩ = 53,2 kΩ | 46,0 Hz | 46,1 Hz |
| 100 kΩ | 110 kΩ ∥ 470 kΩ = 89,1 kΩ | 35,5 Hz | 35,7 Hz |

**Chute de la note.** L'impulsion charge C4. Tant qu'il reste chargé, Q5 conduit et met R11 + R24 (11 kΩ) en parallèle de R_bas, qui tombe à 9,1 kΩ : la note monte à 111 Hz. C4 se vide dans R13, R25 et Q3. Une hauteur positive bloque Q3 : la note reste en haut.

**Durée.** U3 renvoie une part de la sortie vers le milieu du T et compense les pertes. Avec RV2 à 1 MΩ, il en rend trop : le résonateur oscille seul, et le banc répond `OSCILLATES`.

**Protections.** D4, D7 et D8 vont de la masse vers les bases de Q3, Q4 et Q5. D8 est indispensable : à la mise sous tension, le point commun du T plonge vers −10 V et entraîne la base de Q5. Sans D8, la jonction base-émetteur de Q5 dépasse les 6 V admis à l'envers, et le banc répond `COMPONENT_BURNT` (6,6 V sur Q5). D4 et D7 sont une précaution : Q3 et Q4 sont des PNP, donc une tension négative sur J3 ou J4 les met en direct, pas à l'envers. Les diodes prennent une part de ce courant. Le banc accepte le module sans elles, avec les mêmes mesures.

| Composant | Valeur | Composant | Valeur |
| --- | --- | --- | --- |
| R22 | 100 kΩ, porte à la masse | R13, R25 | 10 kΩ, 100 kΩ, décharge de C4 |
| C3, R7 | 10 nF, 39 kΩ | C4 | 220 nF |
| R5, R6 | 100 kΩ, 33 kΩ | R16, R11, R24 | 100 kΩ, 1 kΩ, 10 kΩ |
| R15, R18, R17 | 100 kΩ, 22 kΩ, 100 kΩ | C5, R14 | 5,6 nF, 1 MΩ, impulsion de C4 vers le T |
| R12, R20 | 1 kΩ, en série avec J3 et J4 | R8, R9, R10 | 47 kΩ, 47 kΩ, 470 kΩ, autour de U3 |
| R3, R4 | 100 kΩ, 14 kΩ | R23, C6 | 50 kΩ, 15 nF : passe-bas à 212 Hz |
| R2, R1 | 10 kΩ, 1 MΩ | R21, C7 | 33 kΩ, 3,3 nF, autour de U4 |
| C1, C2 | 15 nF | R19 | 1 kΩ, en série avec la sortie |

Potentiomètres : RV1 100 kΩ (accord), RV2 1 MΩ (durée), RV5 100 kΩ (effet de la hauteur), RV7 100 kΩ (saturation). Un module n'en montre que quatre sur le rack. Le plan complet, fil par fil, est `Drums.kick` dans les tests.

**Mesuré**, tous les potentiomètres à mi-course sauf RV7 au maximum :

| Accent | Crête | Note de départ | Note finale | Durée (−20 dB) |
| --- | --- | --- | --- | --- |
| 0 V | 0,20 V | 86 Hz | 46 Hz | 1,3 s |
| 1,25 V | 1,03 V | 170 Hz | 46 Hz | 1,7 s |
| 2,5 V | 1,76 V | 182 Hz | 46 Hz | 1,8 s |
| 5 V | 2,41 V | 187 Hz | 46 Hz | 1,7 s |

RV5 au bout où la hauteur agit en entier, accent de 5 V : 46 Hz à 0 V, 107 Hz à 1,25 V, 114 Hz à 5 V. Ce n'est pas du 1 V/octave : l'entrée retient la note en haut, elle ne l'accorde pas.

Ces mesures viennent du banc. Le montage n'a pas été comparé à LTspice.
