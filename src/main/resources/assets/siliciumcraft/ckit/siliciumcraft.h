/* Registres d'entrées-sorties de l'ordinateur SiliciumCraft, et quelques fonctions.
 * I/O registers of the SiliciumCraft computer, and a few helpers. Carte d'E/S requise / needs the I/O card. */
#ifndef SILICIUMCRAFT_H
#define SILICIUMCRAFT_H

#include <stdint.h>

#define SC_REG(address) (*(volatile uint32_t *)(address))

/* Un port par face du châssis / one port per chassis face. */
typedef struct {
    volatile uint32_t out;      /* niveau des broches / pin levels */
    volatile uint32_t in;       /* lecture seule / read only */
    volatile uint32_t dir;      /* 1 = sortie / output */
    volatile uint32_t redstone; /* 0 à 15 : lu = reçu, écrit = émis / read = input, write = output */
} sc_port_t;

#define SC_RIGHT  ((sc_port_t *)0xF0000000u)
#define SC_LEFT   ((sc_port_t *)0xF0000040u)
#define SC_FRONT  ((sc_port_t *)0xF0000050u)
#define SC_TOP    ((sc_port_t *)0xF0000060u)
#define SC_BOTTOM ((sc_port_t *)0xF0000070u)

#define SC_TX        SC_REG(0xF0000010u) /* écrire un octet l'envoie au terminal / send a byte */
#define SC_RX        SC_REG(0xF0000014u) /* bits 0-7 ; bit 8 = prêt ; écrire = suivant / next */
#define SC_STATUS    SC_REG(0xF0000018u) /* bit 0 : place dans TX ; bit 1 : octet reçu */
#define SC_CYCLES    SC_REG(0xF0000020u) /* cycles écoulés, 32 bits de poids faible */
#define SC_CYCLES_HI SC_REG(0xF0000024u)
#define SC_FREQUENCY SC_REG(0xF0000028u) /* hertz */

#define SC_RX_READY 0x100u

/* S'arrête ici ; Marche ou Pas à pas reprennent / stops here, Run or Step resume. */
static inline void sc_breakpoint(void)
{
    __asm__ volatile("ebreak");
}

static inline void sc_putchar(char c)
{
    while (!(SC_STATUS & 1u)) {
    }
    SC_TX = (uint8_t)c;
}

static inline void sc_puts(const char *text)
{
    while (*text) {
        sc_putchar(*text++);
    }
}

/* @return l'octet reçu, ou -1 s'il n'y en a pas / the received byte, or -1 */
static inline int sc_poll_char(void)
{
    uint32_t received = SC_RX;
    if (!(received & SC_RX_READY)) {
        return -1;
    }
    SC_RX = 0;
    return (int)(received & 0xFFu);
}

static inline char sc_getchar(void)
{
    int c;
    do {
        c = sc_poll_char();
    } while (c < 0);
    return (char)c;
}

static inline void sc_print_int(int value)
{
    char digits[11];
    unsigned int left = value < 0 ? 0u - (unsigned int)value : (unsigned int)value;
    int count = 0;
    if (value < 0) {
        sc_putchar('-');
    }
    do {
        digits[count++] = (char)('0' + left % 10u);
        left /= 10u;
    } while (left);
    while (count) {
        sc_putchar(digits[--count]);
    }
}

static inline void sc_delay_ms(uint32_t milliseconds)
{
    uint32_t per_ms = SC_FREQUENCY / 1000u;
    while (milliseconds--) {
        uint32_t start = SC_CYCLES;
        while (SC_CYCLES - start < per_ms) {
        }
    }
}

#endif
