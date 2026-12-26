/* Exemple : affiche des calculs, puis relit des lignes et allume la redstone à droite.
 * Example: prints a few results, then reads lines back and drives the redstone on the right. */
#include "siliciumcraft.h"

static int start = 40;         /* .data : copiée de la ROM par crt0 / copied from ROM */
static char line[32];          /* .bss : mise à zéro par crt0 / cleared */
static volatile int seven = 7; /* volatile : le calcul est fait par l'ordinateur / computed at run time */

static void result(const char *label, int value)
{
    sc_puts(label);
    sc_print_int(value);
    sc_putchar('\n');
}

int main(void)
{
    int length = 0;

    sc_puts("Bonjour depuis le C ! / Hello from C!\n");
    start += 2;
    result("start = ", start);
    result("7 x 6 = ", seven * 6);
    result("1000 / 7 = ", 1000 / seven);
    result("-1000 % 7 = ", -1000 % seven);

    for (;;) {
        char c = sc_getchar();
        if (c != '\n') {
            if (length < (int)sizeof line - 1) {
                line[length++] = c;
            }
            continue;
        }
        line[length] = '\0';
        SC_RIGHT->redstone = length > 15 ? 15 : (uint32_t)length;
        sc_puts(line);
        result(" : ", length);
        length = 0;
    }
}
