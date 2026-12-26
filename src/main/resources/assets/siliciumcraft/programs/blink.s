# Clignotant : la face DROITE du châssis s'allume et s'éteint une fois par seconde.
# Blinker: the RIGHT face of the chassis turns on and off once a second.
#
# Une lampe de redstone posée à droite, ou la broche 0 d'un bus, montre le signal.
# A redstone lamp on the right, or pin 0 of a bus, shows the signal.
# Plus vite, la lampe semblerait fixe : elle met un cinquième de seconde à s'éteindre.
# Any faster and the lamp would look steady: it takes a fifth of a second to go dark.
# Matériel / hardware : alimentation, processeur, ROM, entrées-sorties.

.equ ES,        0xF0000000    # carte d'entrées-sorties / I/O card
.equ OUT,       0x00          # niveau des broches / pin levels
.equ DIR,       0x08          # 1 = broche en sortie / 1 = output pin
.equ REDSTONE,  0x0C          # niveau de redstone émis, 0 à 15 / redstone level
.equ CYCLES,    0x20          # compteur de cycles / cycle counter
.equ FREQUENCE, 0x28          # horloge en hertz / clock in hertz

debut:
    li   s0, ES
    li   t0, 1
    sw   t0, DIR(s0)          # broche 0 en sortie / pin 0 is an output
    lw   s1, FREQUENCE(s0)
    srli s1, s1, 1            # une demi-seconde / half a second
    li   s2, 0                # état : 0 ou 1 / state

boucle:
    xori s2, s2, 1            # inverser / toggle
    sw   s2, OUT(s0)
    neg  t0, s2               # 0 -> 0, 1 -> -1
    andi t0, t0, 15           # 0 ou 15
    sw   t0, REDSTONE(s0)

    lw   t1, CYCLES(s0)       # départ de l'attente / start of the wait
attendre:
    lw   t2, CYCLES(s0)
    sub  t2, t2, t1           # temps passé, juste même si le compteur déborde
    bltu t2, s1, attendre     # elapsed time, right even when the counter wraps
    j    boucle
