# Chenillard : la redstone tourne autour du châssis, droite, gauche, avant, dessus.
# Chaser: redstone runs around the chassis: right, left, front, top.
#
# Posez une lampe sur chacune de ces faces (le terminal prend la face du dessous ou une autre libre).
# Put a lamp on each of these faces (put the terminal under the chassis).
# Matériel / hardware : alimentation, processeur, ROM, entrées-sorties.

.equ ES,        0xF0000000    # carte d'entrées-sorties / I/O card
.equ REDSTONE,  0x0C          # décalage dans un port / offset inside a port
.equ CYCLES,    0x20
.equ FREQUENCE, 0x28
.equ NOMBRE,    4             # nombre de faces / number of faces

debut:
    li   s0, ES
    lw   s1, FREQUENCE(s0)
    srli s1, s1, 2            # un quart de seconde par face / per face
    li   s2, 0                # face allumée : 0 à 3 / lit face

boucle:
    la   t0, ports            # la table des adresses / address table
    slli t1, s2, 2            # 4 octets par case / 4 bytes per entry
    add  t0, t0, t1
    lw   s3, 0(t0)            # s3 = port de cette face / its port
    li   t2, 15
    sw   t2, REDSTONE(s3)     # allumer / on

    lw   t3, CYCLES(s0)
attendre:
    lw   t4, CYCLES(s0)
    sub  t4, t4, t3
    bltu t4, s1, attendre

    sw   zero, REDSTONE(s3)   # éteindre / off
    addi s2, s2, 1
    li   t0, NOMBRE
    bltu s2, t0, boucle
    li   s2, 0
    j    boucle

.rodata
ports:  .word ES, ES + 0x40, ES + 0x50, ES + 0x60   # droite, gauche, avant, dessus
