# Échecs pour SiliciumCraft : portage en RV32I de chess.asm (NASM x86-64, Linux).
# Original de g4m3boy666 : https://github.com/g4m3boy666/Assembly-Chess
# Licence MIT, comme l'original : texte complet à la fin de ce fichier, à garder dans toute copie.
#
# Jouer : taper un coup « e2e4 » puis Entrée. « q » propose une nouvelle partie.
# Réponses : « PB » (pièce, puis B = blanc ou N = noir) si le coup est joué, « !! » sinon.
# Majuscules = blancs, minuscules = noirs.
#
# Matériel : cartes alimentation, processeur, ROM, RAM et entrées-sorties, plus un terminal.
# Comme dans l'original : pas de tour de jeu, ni échec, ni roque, ni prise en passant, ni promotion.

# ---- Constantes ---------------------------------------------------------------

.equ HAUT_RAM,     0x10001000   # sommet de la pile : 4 Kio de RAM (une carte de tier 1)
.equ ES,           0xF0000000   # carte d'entrées-sorties
.equ TX,           0x10         # écrire un octet l'envoie au terminal
.equ RX,           0x14         # bits 0-7 : octet reçu ; bit 8 : donnée prête
.equ ETAT,         0x18         # bit 0 : place libre dans TX
.equ RX_PRET,      0x100
.equ TAILLE_LIGNE, 16           # saisie la plus longue gardée en mémoire

# ---- Mémoire vive -------------------------------------------------------------

.bss
echiquier:  .space 64              # case = rangée * 8 + colonne ; a1 = 0, h8 = 63
ligne:      .space TAILLE_LIGNE    # la saisie en cours
msg_coup:   .space 4               # « PB », « PN », … terminé par un zéro

# ---- Programme ----------------------------------------------------------------
#
# Registres gardés d'un bout à l'autre :
#   s0 : adresse de la carte d'E/S      s1 : adresse de l'échiquier
#   s2 : longueur de la saisie          s3 : message à afficher sous l'échiquier
#   s4 : case de départ                 s5 : case d'arrivée

.text
demarrage:
    li   sp, HAUT_RAM
    li   s0, ES
    la   s1, echiquier

nouvelle_partie:
    call copier_echiquier
    la   s3, msg_vide

boucle_jeu:
    call afficher
    call lire_ligne                 # s2 = nombre de caractères tapés

    beqz s2, refuser                # ligne vide : ne rien lire du tampon
    la   t0, ligne
    lbu  t1, 0(t0)
    li   t2, 'q'
    beq  t1, t2, quitter
    li   t2, 'Q'
    beq  t1, t2, quitter

    li   t2, 4                      # un coup fait exactement quatre caractères
    bne  s2, t2, refuser

    la   a0, ligne
    call analyser_case
    bltz a0, refuser
    mv   s4, a0
    la   a0, ligne + 2
    call analyser_case
    bltz a0, refuser
    mv   s5, a0

    call coup_legal
    beqz a0, refuser
    call jouer_coup
    la   s3, msg_coup
    j    boucle_jeu

refuser:
    la   s3, msg_illegal
    j    boucle_jeu

# « q » : un programme sans système ne peut pas se quitter.
quitter:
    la   a0, msg_quitter
    call ecrire_chaine
    call lire_ligne
    li   t0, 1
    bne  s2, t0, quitter
    la   t0, ligne
    lbu  t1, 0(t0)
    ori  t1, t1, 0x20               # en minuscule
    li   t2, 'o'
    beq  t1, t2, nouvelle_partie
    li   t2, 'n'
    bne  t1, t2, quitter
    la   s3, msg_vide               # on reprend la partie en cours
    j    boucle_jeu

# ---- Échiquier ----------------------------------------------------------------

# Copie la position de départ de la ROM vers la RAM.
copier_echiquier:
    la   t0, depart
    mv   t1, s1
    li   t2, 64
1:  lbu  t3, 0(t0)
    sb   t3, 0(t1)
    addi t0, t0, 1
    addi t1, t1, 1
    addi t2, t2, -1
    bnez t2, 1b
    ret

# Efface l'écran, puis dessine l'échiquier, l'aide, le message et l'invite.
afficher:
    addi sp, sp, -16
    sw   ra, 0(sp)
    sw   s6, 4(sp)
    sw   s7, 8(sp)

    la   a0, seq_effacer
    call ecrire_chaine

    li   s6, 56                     # première case de la 8e rangée
rangee:
    srli a0, s6, 3
    addi a0, a0, '1'
    call ecrire_car
    li   s7, 0                      # colonne
colonne:
    li   a0, ' '
    call ecrire_car
    add  t1, s1, s6
    add  t1, t1, s7
    lbu  a0, 0(t1)
    call ecrire_car
    addi s7, s7, 1
    li   t1, 8
    blt  s7, t1, colonne
    li   a0, '\n'
    call ecrire_car
    addi s6, s6, -8
    bgez s6, rangee

    la   a0, pied
    call ecrire_chaine
    mv   a0, s3
    call ecrire_chaine
    la   a0, invite
    call ecrire_chaine

    lw   ra, 0(sp)
    lw   s6, 4(sp)
    lw   s7, 8(sp)
    addi sp, sp, 16
    ret

# ---- Saisie -------------------------------------------------------------------

# Lit une ligne jusqu'à Entrée, avec écho et retour arrière.
# Sortie : ligne (tampon) et s2 (longueur, TAILLE_LIGNE au plus).
lire_ligne:
    addi sp, sp, -16
    sw   ra, 0(sp)
    li   s2, 0

touche:
    call lire_car
    li   t0, '\n'
    beq  a0, t0, fin_ligne
    li   t0, '\b'
    beq  a0, t0, effacer
    li   t0, 27                     # Échap : début d'une flèche, de Suppr, d'Origine…
    beq  a0, t0, sequence
    li   t0, ' '                    # seuls les caractères ASCII affichables sont gardés
    bltu a0, t0, touche
    li   t0, 127
    bgeu a0, t0, touche
    li   t0, TAILLE_LIGNE
    bge  s2, t0, tampon_plein
    la   t0, ligne
    add  t0, t0, s2
    sb   a0, 0(t0)
    addi s2, s2, 1
    call ecrire_car                 # écho : le terminal n'en fait pas
    j    touche

tampon_plein:
    li   a0, 7                      # bip
    call ecrire_car
    j    touche

effacer:
    beqz s2, touche
    addi s2, s2, -1
    la   a0, seq_retour
    call ecrire_chaine
    j    touche

# Avale « ESC [ … lettre ou ~ » pour que la fin de la séquence ne soit pas prise pour du texte.
sequence:
    call lire_car
    li   t0, '['
    bne  a0, t0, touche
1:  call lire_car
    li   t0, '@'                    # l'octet final est entre « @ » et « ~ »
    bltu a0, t0, 1b
    j    touche

fin_ligne:
    call ecrire_car
    lw   ra, 0(sp)
    addi sp, sp, 16
    ret

# a0 = l'octet suivant du clavier. La boucle d'attente n'écrit rien : l'émulateur la saute.
lire_car:
1:  lw   a0, RX(s0)
    andi t0, a0, RX_PRET
    beqz t0, 1b
    sw   zero, RX(s0)               # passer à l'octet suivant
    andi a0, a0, 0xFF
    ret

# ---- Sortie -------------------------------------------------------------------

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
    call ecrire_car                 # ne modifie que t0
    addi t2, t2, 1
    j    1b
2:  lw   ra, 0(sp)
    addi sp, sp, 16
    ret

# ---- Règles -------------------------------------------------------------------

# a0 = adresse de deux caractères (« e2 ») ; retour : numéro de case, ou -1 hors de l'échiquier.
analyser_case:
    li   t2, 8
    lbu  t0, 0(a0)
    addi t0, t0, -'a'
    bgeu t0, t2, 1f                 # comparaison non signée : refuse aussi ce qui est avant « a »
    lbu  t1, 1(a0)
    addi t1, t1, -'1'
    bgeu t1, t2, 1f
    slli t1, t1, 3
    add  a0, t1, t0
    ret
1:  li   a0, -1
    ret

# Le coup s4 -> s5 est-il permis ? a0 = 1 (oui) ou 0 (non).
#   t3 : pièce jouée        t4 : contenu de la case d'arrivée
#   t5 : écart de rangées   t6 : écart de colonnes
#   a1, a2 : leurs valeurs absolues
coup_legal:
    beq  s4, s5, interdit
    add  t0, s1, s4
    lbu  t3, 0(t0)
    li   t1, '.'
    beq  t3, t1, interdit
    add  t0, s1, s5
    lbu  t4, 0(t0)
    beq  t4, t1, ecarts
    li   t0, 'a'                    # on ne prend pas une pièce de sa couleur
    sltu t1, t3, t0
    sltu t2, t4, t0
    beq  t1, t2, interdit

ecarts:
    srli t0, s4, 3
    srli t1, s5, 3
    sub  t5, t1, t0
    andi t0, s4, 7
    andi t1, s5, 7
    sub  t6, t1, t0
    srai t0, t5, 31                 # valeur absolue : (x xor signe) - signe
    xor  a1, t5, t0
    sub  a1, a1, t0
    srai t0, t6, 31
    xor  a2, t6, t0
    sub  a2, a2, t0

    ori  t0, t3, 0x20               # type de la pièce, sans la couleur
    li   t1, 'p'
    beq  t0, t1, pion
    li   t1, 'n'
    beq  t0, t1, cavalier
    li   t1, 'k'
    beq  t0, t1, roi
    li   t1, 'r'
    beq  t0, t1, tour
    li   t1, 'b'
    beq  t0, t1, fou
    li   t1, 'q'
    beq  t0, t1, dame
    j    interdit

# a3 = sens d'avance (+1 blanc, -1 noir), a4 = rangée de départ
pion:
    li   a3, 1
    li   a4, 1
    li   t0, 'a'
    bltu t3, t0, 1f
    li   a3, -1
    li   a4, 6
1:  li   t1, '.'
    bnez t6, pion_prise
    beq  t5, a3, pion_un
    slli t0, a3, 1
    bne  t5, t0, interdit
    srli t0, s4, 3
    bne  t0, a4, interdit
    bne  t4, t1, interdit
    slli t0, a3, 3                  # la case sautée doit être vide
    add  t0, t0, s4
    add  t0, t0, s1
    lbu  t0, 0(t0)
    bne  t0, t1, interdit
    j    permis
pion_un:
    bne  t4, t1, interdit
    j    permis
# L'original (l. 184-189, 218-223) laissait prendre à n'importe quelle colonne de distance.
pion_prise:
    bne  t5, a3, interdit
    li   t0, 1                      # une prise se fait sur la colonne voisine
    bne  a2, t0, interdit
    beq  t4, t1, interdit
    j    permis

cavalier:
    li   t0, 2                      # en L : (2, 1) ou (1, 2)
    li   t1, 1
    bne  a1, t0, 1f
    beq  a2, t1, permis
    j    interdit
1:  bne  a1, t1, interdit
    beq  a2, t0, permis
    j    interdit

roi:
    li   t0, 1
    bgtu a1, t0, interdit
    bgtu a2, t0, interdit
    j    permis

tour:
    beqz t5, chemin
    beqz t6, chemin
    j    interdit

fou:
    beq  a1, a2, chemin
    j    interdit

dame:
    beqz t5, chemin
    beqz t6, chemin
    beq  a1, a2, chemin
    j    interdit

# Toutes les cases entre le départ et l'arrivée sont-elles vides ? Le déplacement est déjà
# une ligne, une colonne ou une diagonale : on avance d'un pas sans sortir de l'échiquier.
chemin:
    sgtz t0, t5                     # signe(dr) = (dr > 0) - (dr < 0)
    sltz t1, t5
    sub  t0, t0, t1
    slli t0, t0, 3
    sgtz t1, t6
    sltz t2, t6
    sub  t1, t1, t2
    add  t0, t0, t1                 # t0 = pas
    add  t1, s4, t0                 # t1 = case parcourue
    li   t2, '.'
1:  beq  t1, s5, permis
    add  a3, s1, t1
    lbu  a3, 0(a3)
    bne  a3, t2, interdit
    add  t1, t1, t0
    j    1b

permis:
    li   a0, 1
    ret
interdit:
    li   a0, 0
    ret

# Déplace la pièce et prépare la réponse « PB » ou « PN ».
jouer_coup:
    add  t0, s1, s4
    add  t1, s1, s5
    lbu  t2, 0(t0)
    sb   t2, 0(t1)
    li   t3, '.'
    sb   t3, 0(t0)
    la   t0, msg_coup
    sb   t2, 0(t0)
    li   t3, 'B'
    li   t4, 'a'
    bltu t2, t4, 1f
    li   t3, 'N'
1:  sb   t3, 1(t0)
    sb   zero, 2(t0)
    ret

# ---- Données en mémoire morte -------------------------------------------------

.rodata
depart:
    .ascii "RNBQKBNR"               # rangée 1 (blancs)
    .ascii "PPPPPPPP"
    .ascii "........"
    .ascii "........"
    .ascii "........"
    .ascii "........"
    .ascii "pppppppp"
    .ascii "rnbqkbnr"               # rangée 8 (noirs)

seq_effacer: .asciz "\033[H\033[2J"
seq_retour:  .asciz "\b \b"
pied:        .asciz "  a b c d e f g h\n\nCoup : e2e4 puis Entrée.  q : quitter.\n"
msg_vide:    .asciz ""
msg_illegal: .asciz "!!"
msg_quitter: .asciz "Impossible de quitter : il n'y a pas de système. Nouvelle partie ? (o/n) "
invite:      .asciz "\n> "

# ---- Licence ------------------------------------------------------------------
#
# MIT License
#
# Copyright (c) 2026 Assembly-Chess contributors
#
# Permission is hereby granted, free of charge, to any person obtaining a copy
# of this software and associated documentation files (the "Software"), to deal
# in the Software without restriction, including without limitation the rights
# to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
# copies of the Software, and to permit persons to whom the Software is
# furnished to do so, subject to the following conditions:
#
# The above copyright notice and this permission notice shall be included in all
# copies or substantial portions of the Software.
#
# THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
# IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
# FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
# AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
# LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
# OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
# SOFTWARE.
