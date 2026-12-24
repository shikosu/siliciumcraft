# Les 40 instructions RV32I, bornes des immédiats, tous les noms de registres.
    lui x0, 0
    lui t6, 0xFFFFF
    auipc ra, 1
    auipc a0, 0x80000
back:
    jal x1, back
    jal zero, forward
    jalr ra, 0(a0)
    jalr a0, -2048(a1)
    jalr a0, 2047(a1)
    beq a0, a1, back
    bne a2, a3, forward
    blt a4, a5, back
    bge a6, a7, forward
    bltu s2, s3, back
    bgeu s4, s5, forward
    lb a0, -2048(sp)
    lh a1, 2047(gp)
    lw a2, 0(tp)
    lbu a3, (t0)
    lhu a4, -1(t1)
    sb a5, -2048(t2)
    sh a6, 2047(s0)
    sw a7, (fp)
    addi a0, a0, -2048
    addi a0, a0, 2047
    addi a0, a0, 0xFFFFFFFF
    addi a0, a0, 0xfffff800
    slti s1, s2, 5
    sltiu s3, s4, -1
    xori s5, s6, 0x7ff
    ori s7, s8, 0b1010
    andi s9, s10, 017
    slli s11, t3, 0
    srli t4, t5, 31
    srai t6, x31, 1
    add x1, x2, x3
    sub x4, x5, x6
    sll x7, x8, x9
    slt x10, x11, x12
    sltu x13, x14, x15
    xor x16, x17, x18
    srl x19, x20, x21
    sra x22, x23, x24
    or x25, x26, x27
    and x28, x29, x30
    fence
    fence rw, w
    fence i, o
    fence iorw, r
    ecall
    ebreak
forward:
    nop; nop   ; ADD x1, x2, x3
