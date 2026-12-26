        .section .rodata
table:  .word 1, 2, 3
        .byte 1
        .align 3
        .word table_end - table
        .byte 2
        .balign 8
        .asciz "Bonjour"
        .p2align 4
        .half 5
        .balign 4, 0xEE
        .space 5, 9
table_end:
        .balign 4
