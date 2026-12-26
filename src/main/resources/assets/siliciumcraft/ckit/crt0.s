# Démarrage d'un programme C sur l'ordinateur SiliciumCraft / C startup code.
# Ordre : gp et pile, copie de .data de la ROM vers la RAM, mise à zéro de .bss, main, puis EBREAK.
# Order: gp and stack, copy .data from ROM to RAM, clear .bss, main, then EBREAK.

    .section .text.start, "ax"
    .globl _start
_start:
    .option push
    .option norelax               # sinon « la gp » s'écrirait à partir de gp lui-même
    la   gp, __global_pointer$
    .option pop
    la   sp, __stack_top

    la   t0, __data_load          # en ROM / in ROM
    la   t1, __data_start         # en RAM / in RAM
    la   t2, __data_end
1:  bgeu t1, t2, 2f
    lw   t3, 0(t0)
    sw   t3, 0(t1)
    addi t0, t0, 4
    addi t1, t1, 4
    j    1b

2:  la   t1, __bss_start
    la   t2, __bss_end
3:  bgeu t1, t2, 4f
    sw   zero, 0(t1)
    addi t1, t1, 4
    j    3b

4:  call main
    ebreak                        # fin : le terminal s'arrête ici, la valeur de retour est dans a0
5:  j    5b                       # end: the return value is in a0
