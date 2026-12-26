# Bonjour ! Écrit une phrase sur le terminal, puis répète ce qu'on tape.
# Hello! Prints a sentence on the terminal, then echoes what you type.
#
# Matériel / hardware : alimentation, processeur, ROM, RAM, entrées-sorties, terminal.

.equ ES,      0xF0000000      # carte d'entrées-sorties / I/O card
.equ TX,      0x10            # écrire un octet l'envoie / writing a byte sends it
.equ RX,      0x14            # bits 0-7 : octet ; bit 8 : un octet est là / a byte is ready
.equ ETAT,    0x18            # bit 0 : place dans la file d'envoi / room to send

debut:
    li   s0, ES
    la   s1, phrase           # s1 pointe sur la lettre suivante / next letter

ecrire:
    lbu  a0, 0(s1)            # lire une lettre / read a letter
    beqz a0, ecoute           # le 0 final : phrase finie / the final 0 ends it
    call envoyer
    addi s1, s1, 1
    j    ecrire

ecoute:
    lw   a0, RX(s0)
    andi t0, a0, 0x100        # un octet est-il arrivé ? / anything received?
    beqz t0, ecoute
    sw   zero, RX(s0)         # passer à l'octet suivant / take it from the queue
    andi a0, a0, 0xFF
    call envoyer
    j    ecoute

# Envoie l'octet de a0 / sends the byte in a0.
envoyer:
    lw   t0, ETAT(s0)
    andi t0, t0, 1
    beqz t0, envoyer          # file pleine : attendre / wait while full
    sw   a0, TX(s0)
    ret

.rodata
phrase: .asciz "Bonjour ! Hello!\nTapez quelque chose / type something :\n"
