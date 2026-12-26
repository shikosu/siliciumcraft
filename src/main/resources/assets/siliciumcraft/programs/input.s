# Lecture d'une entrée : le signal de redstone reçu à GAUCHE est recopié à DROITE et affiché.
# Reading an input: the redstone signal received on the LEFT is copied to the RIGHT and printed.
#
# Essayez avec un levier à gauche et une lampe à droite. / Try a lever and a lamp.
# Matériel / hardware : alimentation, processeur, ROM, RAM, entrées-sorties, terminal.

.equ ES,       0xF0000000     # carte d'entrées-sorties : port de droite / right port
.equ GAUCHE,   0xF0000040     # port de gauche / left port
.equ REDSTONE, 0x0C
.equ TX,       0x10
.equ ETAT,     0x18

debut:
    li   s0, ES
    li   s1, GAUCHE
    li   s2, -1               # dernier niveau affiché : aucun / none printed yet

boucle:
    lw   s3, REDSTONE(s1)     # lire l'entrée, 0 à 15 / read the input
    beq  s3, s2, boucle       # rien de neuf / nothing new
    mv   s2, s3
    sw   s3, REDSTONE(s0)     # recopier à droite / copy to the right

    li   a0, '0'              # deux chiffres / two digits
    li   t0, 10
    bltu s3, t0, unites
    li   a0, '1'
    addi s3, s3, -10
unites:
    call envoyer
    addi a0, s3, '0'
    call envoyer
    li   a0, '\n'
    call envoyer
    j    boucle

envoyer:
    lw   t0, ETAT(s0)
    andi t0, t0, 1
    beqz t0, envoyer
    sw   a0, TX(s0)
    ret
