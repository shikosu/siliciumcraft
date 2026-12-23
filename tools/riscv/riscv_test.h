/*
 * Environnement minimal pour les tests rv32ui officiels (riscv-software-src/riscv-tests).
 * Il remplace le dépôt riscv-test-env : ni CSR, ni gestion d'exceptions, une seule section.
 * Fin d'un test : ecall avec a7 = 93 ; a0 = 0 si tout est bon, sinon le numéro du cas en échec.
 */
#define RVTEST_RV32U
#define TESTNUM gp
#define RVTEST_CODE_BEGIN .text; .option norelax; .globl _start; _start: li gp, 0;
#define RVTEST_CODE_END
#define RVTEST_PASS li a0, 0; li a7, 93; ecall
#define RVTEST_FAIL mv a0, gp; li a7, 93; ecall
#define RVTEST_DATA_BEGIN .balign 16;
#define RVTEST_DATA_END
#define EXTRA_DATA
