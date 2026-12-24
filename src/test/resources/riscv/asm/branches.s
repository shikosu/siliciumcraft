# Branchements hors de portée : llvm-mc les remplace par le branchement contraire suivi d'un saut.
start:  beq  a0, a1, far
        bne  a0, a1, near
        blt  a0, a1, far
        bge  a0, a1, far
        bltu a0, a1, far
        bgeu a0, a1, far
        beqz a0, far
        bgtz a0, far
        bgt  a0, a1, far
        .space 3000
near:   nop
        # Allonger ces branchements-ci pousse les suivants hors de portée, en cascade.
        beq  a0, a1, edge1
        beq  a0, a1, edge2
        beq  a0, a1, far
        .space 4084
edge1:  nop
edge2:  nop
        .space 8192
far:    nop
        beq  a0, a1, start
        bnez a0, start
        j    start
limit:  .space 4092
        beq  a0, a1, limit + 4
        nop
forward_limit:
        beq  a0, a1, reach
        .space 4090
reach:  .balign 4
        nop
