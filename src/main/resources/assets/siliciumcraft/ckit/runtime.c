/* RV32I n'a ni multiplication ni division : le compilateur appelle ces fonctions, écrites ici avec des
 * décalages et des additions. Il appelle aussi memcpy, memset… même sans bibliothèque C.
 * RV32I has no multiply or divide: the compiler calls these functions. Not provided: 64-bit division and
 * floating point. */
#include <stddef.h>
#include <stdint.h>

uint32_t __mulsi3(uint32_t a, uint32_t b)
{
    uint32_t product = 0;
    while (b) {
        if (b & 1u) {
            product += a;
        }
        a <<= 1;
        b >>= 1;
    }
    return product;
}

uint64_t __muldi3(uint64_t a, uint64_t b)
{
    uint64_t product = 0;
    while (b) {
        if (b & 1u) {
            product += a;
        }
        a <<= 1;
        b >>= 1;
    }
    return product;
}

/* Division posée, bit par bit / long division. Diviser par zéro donne -1, comme l'extension M. */
static uint32_t divide(uint32_t value, uint32_t divisor, uint32_t *remainder)
{
    uint32_t quotient = 0;
    uint32_t rest = 0;
    int bit;
    if (divisor == 0) {
        *remainder = value;
        return 0xFFFFFFFFu;
    }
    for (bit = 31; bit >= 0; bit--) {
        uint32_t carry = rest >> 31;
        rest = rest << 1 | ((value >> bit) & 1u);
        if (carry || rest >= divisor) {
            rest -= divisor;
            quotient |= 1u << bit;
        }
    }
    *remainder = rest;
    return quotient;
}

uint32_t __udivsi3(uint32_t a, uint32_t b)
{
    uint32_t rest;
    return divide(a, b, &rest);
}

uint32_t __umodsi3(uint32_t a, uint32_t b)
{
    uint32_t rest;
    divide(a, b, &rest);
    return rest;
}

int32_t __divsi3(int32_t a, int32_t b)
{
    uint32_t rest;
    uint32_t quotient;
    if (b == 0) {
        return -1;
    }
    quotient = divide(a < 0 ? 0u - (uint32_t)a : (uint32_t)a, b < 0 ? 0u - (uint32_t)b : (uint32_t)b, &rest);
    return (int32_t)((a < 0) != (b < 0) ? 0u - quotient : quotient);
}

int32_t __modsi3(int32_t a, int32_t b)
{
    uint32_t rest;
    divide(a < 0 ? 0u - (uint32_t)a : (uint32_t)a, b < 0 ? 0u - (uint32_t)b : (uint32_t)b, &rest);
    return (int32_t)(a < 0 ? 0u - rest : rest);
}

void *memcpy(void *to, const void *from, size_t count)
{
    unsigned char *out = to;
    const unsigned char *in = from;
    while (count--) {
        *out++ = *in++;
    }
    return to;
}

void *memmove(void *to, const void *from, size_t count)
{
    unsigned char *out = to;
    const unsigned char *in = from;
    if (out < in) {
        return memcpy(to, from, count);
    }
    while (count--) {
        out[count] = in[count];
    }
    return to;
}

void *memset(void *to, int value, size_t count)
{
    unsigned char *out = to;
    while (count--) {
        *out++ = (unsigned char)value;
    }
    return to;
}

int memcmp(const void *a, const void *b, size_t count)
{
    const unsigned char *x = a;
    const unsigned char *y = b;
    for (; count--; x++, y++) {
        if (*x != *y) {
            return *x - *y;
        }
    }
    return 0;
}
