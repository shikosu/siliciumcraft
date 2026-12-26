# Cube en fil de fer pour SiliciumCraft : portage en RV32I de cube_mv.asm (NASM x86-64, Linux),
# de l'auteur du mod.
#
# Touches : flèches haut/bas = rotation autour de X, gauche/droite = autour de Y,
#           W / S = autour de Z, Espace = arrêter, R = tout remettre à zéro.
# Comme dans l'original, chaque appui ajoute de la vitesse, et un frottement la mange peu à peu
# (2 % par image) : le cube finit donc toujours par s'arrêter.
#
# Matériel : cartes alimentation, processeur, ROM, RAM et entrées-sorties, plus un terminal.
#
# Ce qui change par rapport au PC :
#   - pas de flottants : tout est en virgule fixe (des entiers avec une échelle convenue) ;
#   - pas de multiplication ni de division matérielles : on les fait avec des décalages et des
#     additions, comme à la main ;
#   - l'image de 256x256 pixels devient une zone de 46x23 caractères (une case est deux fois plus
#     haute que large, d'où les deux fois plus de colonnes que de lignes) ;
#   - on n'envoie que les cases qui ont changé : la liaison série ne débite que 11 520 octets/s.
#
# Petit lexique RISC-V : lw/sw = lire/écrire un mot de 32 bits ; lbu/lh = un octet, un demi-mot ;
# addi a, b, n : a = b + n ; slli / srli / srai : décalages (à gauche, à droite, à droite signé) ;
# beqz r, x : aller en x si r vaut 0 ; call / ret : appel de fonction et retour.
# Les « 1: » sont des étiquettes locales : « 1b » = la précédente, « 1f » = la suivante.

# ---- Constantes ---------------------------------------------------------------

.equ HAUT_RAM,   0x10001000     # sommet de la pile : 4 Kio de RAM (une carte de tier 1)
.equ ES,         0xF0000000     # carte d'entrées-sorties
.equ TX,         0x10           # écrire un octet l'envoie au terminal
.equ RX,         0x14           # bits 0-7 : octet reçu ; bit 8 : donnée prête
.equ ETAT,       0x18           # bit 0 : place libre dans TX
.equ TEMPS,      0x20           # compteur de cycles (32 bits de poids faible)
.equ FREQUENCE,  0x28           # fréquence de l'horloge, en hertz
.equ RX_PRET,    0x100

.equ IMAGES_PAR_S, 10           # cadence visée

# Formats de virgule fixe :
#   - angles et vitesses : 2^32 = un tour complet. Le débordement d'un angle est alors gratuit
#     (après 360° on retombe à 0°) ;
#   - sinus, cosinus, coordonnées 3D : Q14, c'est-à-dire 16384 = 1,0. Un sommet reste à moins de
#     racine(3) = 1,74 du centre, soit 28 400 ; un produit fait au plus 2^29 : jamais de débordement.
.equ Q,           14
.equ DEMI_Q,      8192          # 0,5 en Q14, pour arrondir
.equ UN,          16384         # 1,0
.equ CAMERA,      57344         # CAMERA_Z_OFFSET = 3,5 : la profondeur reste entre 1,77 et 5,23
.equ QUART_TOUR,  0x40000000
.equ PAS,         3417783       # speed_increment = 0,005 rad = 0,005 / (2 pi) * 2^32
.equ VITESSE_Y0,  13671131      # speed_y initiale = 0,02 rad par image
# Garde-fou absent de l'original : à un quart de tour par image on ne voit plus rien tourner, et
# des appuis sans fin feraient déborder les 32 bits.
.equ VITESSE_MAX, 0x40000000

# Écran. La zone de travail a 48 colonnes (un multiple de 4, pour la lire mot par mot) à partir de
# la colonne 16 ; le cube n'occupe jamais que les colonnes 19 à 60 et les lignes 1 à 21.
.equ GAUCHE,     16
.equ LARGEUR,    48
.equ HAUTEUR,    23             # la 24e ligne est réservée à l'aide
.equ CASES,      1104           # LARGEUR * HAUTEUR
.equ SAUT_MAX,   4              # trou le plus large qu'on réécrit au lieu de déplacer le curseur

# ---- Mémoire vive -------------------------------------------------------------
# La RAM contient n'importe quoi au démarrage (et après un reset) : le programme initialise tout.

.bss
cases:    .space CASES          # bit 0 : « # » affiché à l'écran ; bit 1 : « # » dans la nouvelle image
.balign 4
angles:   .space 12             # angle X, Y, Z
vitesses: .space 12             # vitesse X, Y, Z
trigo:    .space 24             # cos X, sin X, cos Y, sin Y, cos Z, sin Z (Q14)
axes:     .space 36             # les 3 axes du cube après rotation, 3 coordonnées chacun (Q14)
points:   .space 16             # 8 sommets à l'écran : octet colonne, octet ligne
periode:  .space 4              # durée d'une image, en cycles
etat_clavier: .space 4          # 0 : rien ; 1 : ESC reçu ; 2 : ESC [ reçu

# ---- Programme principal ------------------------------------------------------
#
# Registres gardés d'un bout à l'autre :
#   s0 : adresse de la carte d'E/S      s1 : adresse du tableau « cases »
#   s2 : instant du début de l'image en cours

.text
demarrage:
    li   sp, HAUT_RAM
    li   s0, ES
    la   s1, cases

    mv   t0, s1                     # vider le tableau des cases
    li   t1, CASES
1:  sw   zero, 0(t0)
    addi t0, t0, 4
    addi t1, t1, -4
    bnez t1, 1b

    la   t0, etat_clavier
    sw   zero, 0(t0)
    call remise_a_zero              # angles et vitesses à 0...
    la   t0, vitesses
    li   t1, VITESSE_Y0             # ... puis la rotation initiale autour de Y
    sw   t1, 4(t0)

    lw   a0, FREQUENCE(s0)          # période = fréquence / 10
    li   a1, IMAGES_PAR_S
    call diviser
    la   t0, periode
    sw   a0, 0(t0)

    la   a0, seq_debut              # un seul effacement, au démarrage : jamais entre deux images
    call ecrire_chaine

boucle:
    lw   s2, TEMPS(s0)
    call clavier                    # les touches changent les vitesses
    call animer                     # les vitesses changent les angles
    call tourner_axes               # rotation 3D
    call projeter                   # 3D vers l'écran
    call tracer_aretes              # les 12 arêtes, en mémoire
    call envoyer                    # seulement les différences

# Attendre la fin de la période. La soustraction reste juste quand le compteur repasse par zéro.
# Si l'image a pris plus de temps que prévu, on repart tout de suite : l'animation ralentit.
    la   t1, periode
    lw   t1, 0(t1)
attente:
    lw   t0, TEMPS(s0)
    sub  t0, t0, s2
    bltu t0, t1, attente
fin_attente:
    j    boucle

# ---- Clavier ------------------------------------------------------------------

# Traite tous les octets déjà reçus, sans jamais attendre. Une flèche envoie 3 octets (ESC [ A)
# qui peuvent arriver séparément : « etat_clavier » se souvient d'une image à l'autre.
clavier:
    addi sp, sp, -16
    sw   ra, 0(sp)
touche_suivante:
    lw   a0, RX(s0)
    andi t0, a0, RX_PRET
    beqz t0, fin_clavier
    sw   zero, RX(s0)               # passer à l'octet suivant
    andi a0, a0, 0xFF
    la   t1, etat_clavier
    lw   t2, 0(t1)
    li   t0, 27
    beq  a0, t0, echap
    li   t0, 1
    beq  t2, t0, apres_echap
    li   t0, 2
    beq  t2, t0, apres_crochet

simple:                             # une touche ordinaire
    sw   zero, 0(t1)
    li   t0, ' '
    beq  a0, t0, arreter
    ori  a0, a0, 0x20               # majuscule -> minuscule
    li   t0, 'r'
    beq  a0, t0, remettre
    li   a1, 8                      # a1 = axe (0 : X, 4 : Y, 8 : Z), a2 = variation de vitesse
    li   a2, PAS
    li   t0, 'w'
    beq  a0, t0, accelerer
    li   a2, -PAS
    li   t0, 's'
    beq  a0, t0, accelerer
    j    touche_suivante            # touche inconnue

echap:
    li   t0, 1
    sw   t0, 0(t1)
    j    touche_suivante

apres_echap:
    li   t0, '['
    bne  a0, t0, simple             # ce n'était pas une flèche
    li   t0, 2
    sw   t0, 0(t1)
    j    touche_suivante

apres_crochet:
    li   t0, '@'                    # les chiffres et « ; » précèdent la fin de la séquence
    bltu a0, t0, touche_suivante
    sw   zero, 0(t1)
    li   a1, 0                      # A (haut) : X +
    li   a2, PAS
    li   t0, 'A'
    beq  a0, t0, accelerer
    li   a2, -PAS                   # B (bas) : X -
    li   t0, 'B'
    beq  a0, t0, accelerer
    li   a1, 4                      # C (droite) : Y +
    li   a2, PAS
    li   t0, 'C'
    beq  a0, t0, accelerer
    li   a2, -PAS                   # D (gauche) : Y -
    li   t0, 'D'
    beq  a0, t0, accelerer
    j    touche_suivante

accelerer:
    la   t0, vitesses
    add  t0, t0, a1
    lw   t1, 0(t0)
    add  t1, t1, a2
    li   t2, VITESSE_MAX
    ble  t1, t2, 1f
    mv   t1, t2
1:  neg  t2, t2
    bge  t1, t2, 2f
    mv   t1, t2
2:  sw   t1, 0(t0)
    j    touche_suivante

remettre:
    call remise_a_zero
    j    touche_suivante

arreter:
    la   t0, vitesses
    sw   zero, 0(t0)
    sw   zero, 4(t0)
    sw   zero, 8(t0)
    j    touche_suivante

fin_clavier:
    lw   ra, 0(sp)
    addi sp, sp, 16
    ret

remise_a_zero:
    la   t0, angles                 # « angles » et « vitesses » se suivent : 6 mots
    li   t1, 6
1:  sw   zero, 0(t0)
    addi t0, t0, 4
    addi t1, t1, -1
    bnez t1, 1b
    ret

# ---- Animation ----------------------------------------------------------------

# Pour chaque axe : angle += vitesse, calcul du cosinus et du sinus, puis frottement.
animer:
    addi sp, sp, -16
    sw   ra, 0(sp)
    sw   s3, 4(sp)
    li   s3, 0                      # 0, 4, 8 : axes X, Y, Z
1:  la   t0, angles
    add  t0, t0, s3
    lw   a0, 0(t0)
    lw   t1, 12(t0)                 # la vitesse du même axe est 12 octets plus loin
    add  a0, a0, t1
    sw   a0, 0(t0)

    # v = v * 0,98. Sans multiplication : 0,02 = 1/64 + 1/256 + 1/2048. On travaille sur la
    # valeur absolue pour que les deux sens freinent pareil.
    srai t2, t1, 31                 # t2 = 0 si v >= 0, -1 sinon
    xor  t3, t1, t2
    sub  t3, t3, t2                 # t3 = |v|
    srli t4, t3, 6
    srli t5, t3, 8
    add  t4, t4, t5
    srli t5, t3, 11
    add  t4, t4, t5
    sub  t3, t3, t4
    xor  t3, t3, t2
    sub  t3, t3, t2                 # on remet le signe
    sw   t3, 12(t0)

    call sinus                      # a1 = sin(a0), a0 conservé
    mv   a2, a1
    li   t0, QUART_TOUR
    add  a0, a0, t0                 # cos(a) = sin(a + 90°)
    call sinus
    la   t0, trigo
    slli t1, s3, 1
    add  t0, t0, t1
    sw   a1, 0(t0)                  # cosinus
    sw   a2, 4(t0)                  # sinus
    addi s3, s3, 4
    li   t0, 12
    blt  s3, t0, 1b
    lw   ra, 0(sp)
    lw   s3, 4(sp)
    addi sp, sp, 16
    ret

# a1 = sinus (Q14) de l'angle a0. La table en ROM ne contient que le premier quart de tour
# (256 pas, soit 1024 par tour) ; les trois autres s'en déduisent par symétrie.
sinus:
    li   t0, 0x200000               # un demi-pas, pour arrondir au plus proche
    add  t0, a0, t0
    srli t0, t0, 22                 # t0 = numéro du pas, 0 à 1023
    andi t1, t0, 255
    andi t2, t0, 256                # 2e et 4e quarts : la table se lit à l'envers
    beqz t2, 1f
    li   t2, 256
    sub  t1, t2, t1
1:  slli t1, t1, 1                  # 2 octets par valeur
    la   t2, table_sinus
    add  t2, t2, t1
    lh   a1, 0(t2)
    andi t0, t0, 512                # 2e moitié du tour : sinus négatif
    beqz t0, 2f
    neg  a1, a1
2:  ret

# ---- Rotation -----------------------------------------------------------------

# Plutôt que de tourner les 8 sommets un par un (96 multiplications), on tourne les 3 axes du
# cube (36 au plus) : chaque sommet vaut ensuite ±axeX ±axeY ±axeZ. Le résultat est le même,
# car une rotation est linéaire. Ordre conservé : Z, puis Y, puis X.
tourner_axes:
    addi sp, sp, -16
    sw   ra, 0(sp)
    sw   s3, 4(sp)
    sw   s4, 8(sp)

    la   s3, axes                   # départ : les axes (1,0,0), (0,1,0), (0,0,1)
    mv   t0, s3
    li   t1, 9
1:  sw   zero, 0(t0)
    addi t0, t0, 4
    addi t1, t1, -1
    bnez t1, 1b
    li   t0, UN
    sw   t0, 0(s3)
    sw   t0, 16(s3)
    sw   t0, 32(s3)

    li   s4, 3
2:  addi a0, s3, 0                  # autour de Z : le couple (x, y)
    addi a1, s3, 4
    li   a2, 16
    call rotation
    addi a0, s3, 0                  # autour de Y : le couple (x, z)
    addi a1, s3, 8
    li   a2, 8
    call rotation
    addi a0, s3, 4                  # autour de X : le couple (y, z)
    addi a1, s3, 8
    li   a2, 0
    call rotation
    addi s3, s3, 12
    addi s4, s4, -1
    bnez s4, 2b

    lw   ra, 0(sp)
    lw   s3, 4(sp)
    lw   s4, 8(sp)
    addi sp, sp, 16
    ret

# Les trois rotations de l'original ont la même forme :
#   a' = a*cos - b*sin ;  b' = a*sin + b*cos
# a0, a1 : adresses de a et b ; a2 : place du couple (cos, sin) dans « trigo ».
rotation:
    addi sp, sp, -32
    sw   ra, 0(sp)
    sw   a0, 4(sp)
    sw   a1, 8(sp)
    lw   t0, 0(a0)
    sw   t0, 12(sp)                 # a
    lw   t0, 0(a1)
    sw   t0, 16(sp)                 # b
    la   t0, trigo
    add  t0, t0, a2
    lw   t1, 0(t0)
    sw   t1, 20(sp)                 # cos
    lw   t1, 4(t0)
    sw   t1, 24(sp)                 # sin

    lw   a0, 12(sp)
    lw   a1, 20(sp)
    call multiplier                 # a*cos
    sw   a0, 28(sp)
    lw   a0, 16(sp)
    lw   a1, 24(sp)
    call multiplier                 # b*sin
    lw   t0, 28(sp)
    sub  t0, t0, a0
    li   t1, DEMI_Q
    add  t0, t0, t1
    srai t0, t0, Q                  # un produit Q14 x Q14 est en Q28 : retour en Q14
    lw   t1, 4(sp)
    sw   t0, 0(t1)

    lw   a0, 12(sp)
    lw   a1, 24(sp)
    call multiplier                 # a*sin
    sw   a0, 28(sp)
    lw   a0, 16(sp)
    lw   a1, 20(sp)
    call multiplier                 # b*cos
    lw   t0, 28(sp)
    add  t0, t0, a0
    li   t1, DEMI_Q
    add  t0, t0, t1
    srai t0, t0, Q
    lw   t1, 8(sp)
    sw   t0, 0(t1)

    lw   ra, 0(sp)
    addi sp, sp, 32
    ret

# a0 = a0 * a1 (signés), par décalages et additions : une addition par bit à 1 de |a1|.
# |a1| tient sur 15 bits ici (un sinus) : 15 tours au plus. Ne modifie que a0, a1, t0, t1.
multiplier:
    li   t0, 0
    bgez a1, 1f
    neg  a1, a1
    neg  a0, a0
1:  beqz a1, 3f
    andi t1, a1, 1
    beqz t1, 2f
    add  t0, t0, a0
2:  slli a0, a0, 1
    srli a1, a1, 1
    j    1b
3:  mv   a0, t0
    ret

# a0 = a0 / a1 (non signés, a1 non nul) : la division « posée », un bit par tour.
diviser:
    li   t0, 0                      # reste
    li   t1, 32
1:  slli t0, t0, 1
    srli t2, a0, 31
    or   t0, t0, t2
    slli a0, a0, 1                  # le quotient se construit dans les bits libérés
    bltu t0, a1, 2f
    sub  t0, t0, a1
    ori  a0, a0, 1
2:  addi t1, t1, -1
    bnez t1, 1b
    ret

# ---- Projection ---------------------------------------------------------------

# Original : pixel = 128 + 200 * x / z, image de 256. La zone affichée fait 46 colonnes et
# 23 lignes, d'où :
#   colonne = 40   + (x/z) * 200*46/256  = 40   + (x/z) * 575/16
#   ligne   = 11,5 + (x/z) * 200*23/256  = 11,5 + (y/z) * 575/32
# Multiplier par 575 = 512 + 64 - 1 ne demande que des décalages.
projeter:
    addi sp, sp, -16
    sw   ra, 0(sp)
    sw   s3, 4(sp)
    sw   s4, 8(sp)
    sw   s5, 12(sp)
    li   s3, 0                      # numéro du sommet
1:  la   t0, signes
    add  t0, t0, s3
    lbu  t0, 0(t0)                  # bit 0 : +axe X (sinon -), bit 1 : axe Y, bit 2 : axe Z
    la   t1, axes
    li   a3, 0                      # a3, a4, a5 = x, y, z du sommet
    li   a4, 0
    li   a5, 0
    li   t2, 3
2:  lw   t3, 0(t1)
    lw   t4, 4(t1)
    lw   t5, 8(t1)
    andi t6, t0, 1
    bnez t6, 3f
    neg  t3, t3
    neg  t4, t4
    neg  t5, t5
3:  add  a3, a3, t3
    add  a4, a4, t4
    add  a5, a5, t5
    srli t0, t0, 1
    addi t1, t1, 12
    addi t2, t2, -1
    bnez t2, 2b

    li   t0, CAMERA
    add  s4, a5, t0                 # s4 = profondeur, toujours > |x| et > |y|
    mv   s5, a4

    mv   a0, a3
    call quotient_perspective
    slli t0, a0, 9                  # t0 = a0 * 575 (Q18 une fois divisé par 16)
    slli t1, a0, 6
    add  t0, t0, t1
    sub  t0, t0, a0
    li   t1, 40 << 18
    add  t0, t0, t1
    srai a3, t0, 18                 # a3 = colonne

    mv   a0, s5
    call quotient_perspective
    slli t0, a0, 9
    slli t1, a0, 6
    add  t0, t0, t1
    sub  t0, t0, a0
    li   t1, 23 << 18               # 11,5 en Q19
    add  t0, t0, t1
    srai t0, t0, 19                 # t0 = ligne

    la   t1, points
    slli t2, s3, 1
    add  t1, t1, t2
    sb   a3, 0(t1)
    sb   t0, 1(t1)
    addi s3, s3, 1
    li   t0, 8
    blt  s3, t0, 1b

    lw   ra, 0(sp)
    lw   s3, 4(sp)
    lw   s4, 8(sp)
    lw   s5, 12(sp)
    addi sp, sp, 16
    ret

# a0 = a0 / s4 en Q14, avec |a0| < s4 : 14 bits de quotient suffisent, et le reste de départ
# est déjà |a0|. Aucun débordement : le reste reste sous 2 * s4.
quotient_perspective:
    srai t2, a0, 31
    xor  t0, a0, t2
    sub  t0, t0, t2                 # t0 = |a0|
    li   a0, 0
    li   t1, Q
1:  slli t0, t0, 1
    slli a0, a0, 1
    blt  t0, s4, 2f
    sub  t0, t0, s4
    ori  a0, a0, 1
2:  addi t1, t1, -1
    bnez t1, 1b
    xor  a0, a0, t2
    sub  a0, a0, t2                 # on remet le signe
    ret

# ---- Tracé --------------------------------------------------------------------

# Les 12 arêtes, par l'algorithme de Bresenham (le même qu'à l'origine), dans le tableau
# « cases » : on met le bit 1 de chaque case traversée.
#   a0, a1 : colonne et ligne courantes   a2, a3 : arrivée
#   a4 : |dx|   a5 : -|dy|   a6, a7 : pas horizontal et vertical   t0 : erreur
tracer_aretes:
    la   t6, aretes
    li   t5, 12
arete:
    lbu  t0, 0(t6)
    lbu  t1, 1(t6)
    la   t2, points
    slli t0, t0, 1
    add  t0, t0, t2
    slli t1, t1, 1
    add  t1, t1, t2
    lbu  a0, 0(t0)
    lbu  a1, 1(t0)
    lbu  a2, 0(t1)
    lbu  a3, 1(t1)

    sub  a4, a2, a0
    li   a6, 1
    bgtz a4, 1f
    neg  a4, a4
    li   a6, -1
1:  sub  a5, a1, a3                 # -|dy|
    li   a7, 1
    blt  a1, a3, 2f
    neg  a5, a5
    li   a7, -1
2:  add  t0, a4, a5                 # erreur = dx + dy

point:
    li   t1, HAUTEUR                # garde de l'original : rien hors de la zone
    bgeu a1, t1, 3f
    addi t2, a0, -GAUCHE
    li   t1, LARGEUR
    bgeu t2, t1, 3f
    slli t1, a1, 5                  # ligne * 48 = ligne * 32 + ligne * 16
    slli t3, a1, 4
    add  t1, t1, t3
    add  t1, t1, t2
    add  t1, t1, s1
    lbu  t2, 0(t1)
    ori  t2, t2, 2
    sb   t2, 0(t1)
3:  bne  a0, a2, 4f
    beq  a1, a3, arete_suivante
4:  slli t1, t0, 1                  # e2 = 2 * erreur
    blt  t1, a5, 5f
    add  t0, t0, a5
    add  a0, a0, a6
5:  bgt  t1, a4, point
    add  t0, t0, a4
    add  a1, a1, a7
    j    point

arete_suivante:
    addi t6, t6, 2
    addi t5, t5, -1
    bnez t5, arete
    ret

# ---- Envoi à l'écran ----------------------------------------------------------

# Compare la nouvelle image à l'image affichée et n'envoie que les différences. Chaque case vaut :
#   0 : vide, reste vide      1 : « # » à effacer
#   2 : « # » à écrire        3 : « # » qui reste
# puis le bit 1 (nouveau) descend en bit 0 (affiché).
#   s3 : indice de la case   s4 : ligne   s5 : colonne dans la zone   s6, s7 : position du curseur
envoyer:
    addi sp, sp, -32
    sw   ra, 0(sp)
    sw   s3, 4(sp)
    sw   s4, 8(sp)
    sw   s5, 12(sp)
    sw   s6, 16(sp)
    sw   s7, 20(sp)
    sw   s8, 24(sp)
    li   s3, 0
    li   s4, 0
    li   s5, 0
    li   s6, -1                     # position du curseur inconnue
    li   s7, 0

mot:
    add  t0, s1, s3
    lw   t1, 0(t0)
    bnez t1, case
    addi s3, s3, 4                  # 4 cases vides d'un coup : le cas le plus fréquent
    addi s5, s5, 4
    j    suite
case:
    add  t0, s1, s3
    lbu  s8, 0(t0)
    beqz s8, case_faite
    srli t1, s8, 1
    sb   t1, 0(t0)
    li   t1, 3
    beq  s8, t1, case_faite         # inchangée : rien à envoyer
    call placer_curseur
    li   a0, '#'
    li   t0, 2
    beq  s8, t0, 1f
    li   a0, ' '
1:  call ecrire_car
    addi s7, s5, 1
case_faite:
    addi s3, s3, 1
    addi s5, s5, 1
    andi t0, s3, 3
    bnez t0, case
suite:
    li   t0, LARGEUR
    blt  s5, t0, 2f
    li   s5, 0
    addi s4, s4, 1
2:  li   t0, CASES
    blt  s3, t0, mot

    la   a0, seq_repos              # curseur au repos en bas à droite : n'écrit rien
    call ecrire_chaine

    lw   ra, 0(sp)
    lw   s3, 4(sp)
    lw   s4, 8(sp)
    lw   s5, 12(sp)
    lw   s6, 16(sp)
    lw   s7, 20(sp)
    lw   s8, 24(sp)
    addi sp, sp, 32
    ret

# Amène le curseur sur la case (s4, s5). Trois cas : il y est déjà ; il est un peu avant sur la
# même ligne, et réécrire les cases intermédiaires coûte moins cher ; sinon ESC[ligne;colonneH.
placer_curseur:
    addi sp, sp, -16
    sw   ra, 0(sp)
    bne  s4, s6, deplacer
    sub  t0, s5, s7
    li   t1, SAUT_MAX
    bgtu t0, t1, deplacer
1:  beq  s7, s5, place
    sub  t0, s5, s7
    sub  t0, s3, t0                 # indice de la case sous le curseur
    add  t0, t0, s1
    lbu  t0, 0(t0)                  # déjà traitée : le bit 0 dit ce qu'elle montre
    li   a0, ' '
    beqz t0, 2f
    li   a0, '#'
2:  call ecrire_car
    addi s7, s7, 1
    j    1b
deplacer:
    li   a0, 27
    call ecrire_car
    li   a0, '['
    call ecrire_car
    addi a0, s4, 1                  # l'écran compte à partir de 1
    call ecrire_nombre
    li   a0, ';'
    call ecrire_car
    addi a0, s5, GAUCHE + 1
    call ecrire_nombre
    li   a0, 'H'
    call ecrire_car
    mv   s6, s4
    mv   s7, s5
place:
    lw   ra, 0(sp)
    addi sp, sp, 16
    ret

# Écrit a0 (0 à 99) en décimal : les dizaines se comptent par soustractions.
ecrire_nombre:
    addi sp, sp, -16
    sw   ra, 0(sp)
    mv   t2, a0
    li   a0, '0'
    li   t1, 10
1:  blt  t2, t1, 2f
    addi t2, t2, -10
    addi a0, a0, 1
    j    1b
2:  li   t0, '0'
    beq  a0, t0, 3f
    call ecrire_car                 # ne modifie que t0
3:  addi a0, t2, '0'
    call ecrire_car
    lw   ra, 0(sp)
    addi sp, sp, 16
    ret

# Envoie l'octet a0. Attend s'il n'y a plus de place : sinon l'octet serait perdu.
ecrire_car:
1:  lw   t0, ETAT(s0)
    andi t0, t0, 1
    beqz t0, 1b
    sb   a0, TX(s0)
    ret

# Envoie la chaîne d'adresse a0, terminée par un zéro.
ecrire_chaine:
    addi sp, sp, -16
    sw   ra, 0(sp)
    mv   t2, a0
1:  lbu  a0, 0(t2)
    beqz a0, 2f
    call ecrire_car
    addi t2, t2, 1
    j    1b
2:  lw   ra, 0(sp)
    addi sp, sp, 16
    ret

# ---- Données en mémoire morte -------------------------------------------------

.rodata
# Effacer, écrire l'aide sur la 24e ligne (moins de 80 caractères : pas de défilement), puis
# passer en vert, la couleur des traits de l'original.
seq_debut: .asciz "\033[m\033[H\033[J\033[24;3HFlèches : tourner X/Y   W/S : axe Z   Espace : stop   R : remise à zéro\033[32m"
seq_repos: .asciz "\033[24;80H"

# Les 8 sommets, dans l'ordre de l'original : bit 0 = x positif, bit 1 = y, bit 2 = z.
signes:    .byte 0, 1, 3, 2, 4, 5, 7, 6
# Les 12 arêtes, telles quelles.
aretes:
    .byte 0,1, 1,2, 2,3, 3,0        # face z = -1
    .byte 4,5, 5,6, 6,7, 7,4        # face z = +1
    .byte 0,4, 1,5, 2,6, 3,7        # liaisons

# sin(i * 90° / 256) * 16384, pour i de 0 à 256.
.balign 4
table_sinus:
    .half 0, 101, 201, 302, 402, 503, 603, 704
    .half 804, 904, 1005, 1105, 1205, 1306, 1406, 1506
    .half 1606, 1706, 1806, 1906, 2006, 2105, 2205, 2305
    .half 2404, 2503, 2603, 2702, 2801, 2900, 2999, 3098
    .half 3196, 3295, 3393, 3492, 3590, 3688, 3786, 3883
    .half 3981, 4078, 4176, 4273, 4370, 4467, 4563, 4660
    .half 4756, 4852, 4948, 5044, 5139, 5235, 5330, 5425
    .half 5520, 5614, 5708, 5803, 5897, 5990, 6084, 6177
    .half 6270, 6363, 6455, 6547, 6639, 6731, 6823, 6914
    .half 7005, 7096, 7186, 7276, 7366, 7456, 7545, 7635
    .half 7723, 7812, 7900, 7988, 8076, 8163, 8250, 8337
    .half 8423, 8509, 8595, 8680, 8765, 8850, 8935, 9019
    .half 9102, 9186, 9269, 9352, 9434, 9516, 9598, 9679
    .half 9760, 9841, 9921, 10001, 10080, 10159, 10238, 10316
    .half 10394, 10471, 10549, 10625, 10702, 10778, 10853, 10928
    .half 11003, 11077, 11151, 11224, 11297, 11370, 11442, 11514
    .half 11585, 11656, 11727, 11797, 11866, 11935, 12004, 12072
    .half 12140, 12207, 12274, 12340, 12406, 12472, 12537, 12601
    .half 12665, 12729, 12792, 12854, 12916, 12978, 13039, 13100
    .half 13160, 13219, 13279, 13337, 13395, 13453, 13510, 13567
    .half 13623, 13678, 13733, 13788, 13842, 13896, 13949, 14001
    .half 14053, 14104, 14155, 14206, 14256, 14305, 14354, 14402
    .half 14449, 14497, 14543, 14589, 14635, 14680, 14724, 14768
    .half 14811, 14854, 14896, 14937, 14978, 15019, 15059, 15098
    .half 15137, 15175, 15213, 15250, 15286, 15322, 15357, 15392
    .half 15426, 15460, 15493, 15525, 15557, 15588, 15619, 15649
    .half 15679, 15707, 15736, 15763, 15791, 15817, 15843, 15868
    .half 15893, 15917, 15941, 15964, 15986, 16008, 16029, 16049
    .half 16069, 16088, 16107, 16125, 16143, 16160, 16176, 16192
    .half 16207, 16221, 16235, 16248, 16261, 16273, 16284, 16295
    .half 16305, 16315, 16324, 16332, 16340, 16347, 16353, 16359
    .half 16364, 16369, 16373, 16376, 16379, 16381, 16383, 16384
    .half 16384
