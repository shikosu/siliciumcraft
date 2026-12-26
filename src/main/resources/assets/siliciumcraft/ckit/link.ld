/*
 * Carte mémoire de l'ordinateur SiliciumCraft / memory map.
 * Les tailles sont celles de cartes de tier 1 (4 puces). Agrandissez-les si vos cartes sont plus grosses :
 * le châssis et le graveur de ROM affichent les capacités.
 * Sizes are those of tier 1 cards. Raise them to match bigger cards.
 */
OUTPUT_ARCH(riscv)
ENTRY(_start)

MEMORY
{
    ROM (rx) : ORIGIN = 0x00000000, LENGTH = 16K   /* non inscriptible / read only */
    RAM (rw) : ORIGIN = 0x10000000, LENGTH = 4K
}

/* Place réservée à la pile, en octets / bytes reserved for the stack. */
STACK_RESERVE = 512;

PHDRS
{
    code PT_LOAD FLAGS(5);
    data PT_LOAD FLAGS(6);
    bss  PT_LOAD FLAGS(6);
}

SECTIONS
{
    .text : { KEEP(*(.text.start)) *(.text .text.*) } > ROM : code
    .rodata : { *(.rodata .rodata.* .srodata .srodata.*) . = ALIGN(4); } > ROM : code

    /* Valeurs initiales : rangées en ROM, copiées en RAM par crt0. */
    .data : ALIGN(4)
    {
        __data_start = .;
        *(.data .data.*)
        __global_pointer$ = . + 0x800;
        *(.sdata .sdata.*)
        . = ALIGN(4);
        __data_end = .;
    } > RAM AT > ROM : data
    __data_load = LOADADDR(.data);

    .bss (NOLOAD) : ALIGN(4)
    {
        __bss_start = .;
        *(.sbss .sbss.* .bss .bss.* COMMON)
        . = ALIGN(4);
        __bss_end = .;
    } > RAM : bss

    __stack_top = ORIGIN(RAM) + LENGTH(RAM);
    ASSERT(__bss_end + STACK_RESERVE <= __stack_top, "RAM trop petite pour les variables et la pile / RAM too small")
}
