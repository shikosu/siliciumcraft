        .file "directives.c"
        .text
        .section .text, "ax", @progbits
        .option push
        .option norvc
        .option norelax
        .attribute 4, 16
        .type main, @function
main:
        .equ COUNT, 0x1234
        .set SHIFTED, COUNT << 4
        lui   a0, %hi(COUNT)
        addi  a0, a0, %lo(COUNT)
        lw    a1, %lo(COUNT)(a0)
        sw    a1, %lo(COUNT + 4)(a0)
        lui   a2, %hi(0xdeadbeef)
        addi  a2, a2, %lo(0xdeadbeef)
        li    a3, %lo(COUNT)
        li    a4, SHIFTED
        li    a5, COUNT * 3 - 1
        addi  a6, a6, COUNT & 0x3ff
earlier_start:
        nop
        nop
earlier_end:
        li    t0, earlier_end - earlier_start
        # priorités de gas : différentes de celles du C
        .word 1+2<<3, 1|2+4, 6&3+1, -7/2, -7%2, ~0^5, 5-2-1, 2*-3, -(3+4)*2, +5, - -6
        .word 0xFFFFFFFF>>28, 1<<31, 010, 0b11, 0X1F, 0B101, 'A', '\n', '\t', '\\', '\'', 'a'+1
        .word 3 | 1 ^ 2 & 7, 100 / 7 * 3 % 5, 1 << 2 << 3
        .word . - main, . - main
        .half 65535, -32768, . - main
        .short 1
        .2byte 2
        .4byte 3
        .long 4
        .byte -128, 255, 0, COUNT & 0xff, . - main
        .balign 4
        .ascii "ab" "cd", "e"
        .asciz "a#b // c /* d */ ;", "\x41\101\t\n\r\b\f\"\\\0\7"
        .string "é€", "xy"
        .balign 4
        .byte 1
        .align 3
        nop
        .byte 1, 2
        .p2align 2
        nop
        .byte 1, 2, 3
        .p2align 2
        nop
        .p2align 4, , 3
        nop
        .p2align 4, , 12
        ret
        .balign 8, 0x55
        nop
        .p2align 4, 0
        .space 3, 7
        .zero 2
        .skip 1, -1
        .balign 4
        .org 0x200, 0xAA
        .org . + 8
        .space earlier_end - main + 4
        .balign 16
        nop
        .size main, . - main
end:
        .set VERSION, 1
        .word VERSION
        .set VERSION, VERSION + 1
        .word VERSION
        .option pop
        .ident "test"
