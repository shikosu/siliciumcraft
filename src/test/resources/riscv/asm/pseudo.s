/* Pseudo-instructions ; étiquettes locales seulement, pour que llvm-mc ne laisse aucune
   relocalisation. */
start:  nop
        li   a0, 0
        li   a1, -1
        li   a2, 2047
        li   a3, -2048
        li   a4, 2048
        li   a5, 0x12345678
        li   a6, 0x80000000
        li   a7, 0xFFFFFFFF
        li   t0, -2147483648
        li   x0, 100000
        mv   s0, s1
        not  t0, t1
        neg  t2, t3
        seqz a0, a1
        snez a2, a3
        sltz a4, a5
        sgtz a6, a7
        beqz a0, start
        bnez a1, end
        blez a2, start
        bgez a3, end
        bltz a4, start
        bgtz a5, end
        bgt  a0, a1, start
        ble  a2, a3, end
        bgtu a4, a5, start
        bleu a6, a7, end
        j    start
        j    end
        jal  start
        jal  end
        jr   a0
        jr   8(a1)
        jalr t0
        jalr a0, a1
        jalr a0, a1, 4
        jalr 16(a2)
        ret
        call start
        call end
        tail start
        tail end
        la   a0, start
        la   sp, end
        lla  a1, message
        lb   a2, message
        lh   a3, message
        lw   a4, end
        lbu  a5, message
        lhu  a6, start
        sb   a0, message, t0
        sh   a1, message, t1
        sw   a2, start, t2
1:      j    1b
        j    1f
        beqz a0, 1b
1:      nop
2:      bne  a0, a1, 2f
        call end
2:      tail start
pair:   auipc a0, %pcrel_hi(message)
        addi  a0, a0, %pcrel_lo(pair)
load:   auipc a1, %pcrel_hi(start)
        lw    a2, %pcrel_lo(load)(a1)
        sw    a2, %pcrel_lo(load)(a1)
        jalr  ra, %pcrel_lo(load)(a1)
3:      auipc a0, %pcrel_hi(message + 4)
        addi  a0, a0, %pcrel_lo(3b)
message:
        .word 0
end:    ret
