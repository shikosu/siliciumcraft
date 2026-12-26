# Thermomètre : lit une sonde CTN à GAUCHE et affiche des degrés Celsius à DROITE.
#
# À gauche : une carte analogique, CTN de 10 kΩ vers VCC et 4,7 kΩ vers la masse, sortie numérisée sur 8 bits.
# À droite : quatre afficheurs 7 segments côte à côte, réglés sur les conducteurs 0, 8, 16 et 24.
# Matériel : alimentation, processeur, ROM, RAM, entrées-sorties. Aucun terminal.

.equ DROITE,  0xF0000000      # port des afficheurs
.equ GAUCHE,  0xF0000040      # port de la sonde
.equ OUT,     0x00            # niveau des broches de sortie
.equ IN,      0x04            # niveau des broches d'entrée
.equ DIR,     0x08            # 1 = broche en sortie
.equ MOINS,   0x40            # segment g seul
.equ UNITE,   0x3963          # « ° » (a b f g) puis « C » (a d e f)
.equ MINI,    -9              # sur deux chiffres, signe compris
.equ MAXI,    99

debut:
    li   s0, DROITE
    li   s1, GAUCHE
    li   t0, -1
    sw   t0, DIR(s0)          # les 32 broches de droite en sortie
    li   s2, -1               # dernier code affiché : aucun

mesure:
    lw   a0, IN(s1)
    andi a0, a0, 0xFF         # le code du convertisseur, 0 à 255
    beq  a0, s2, mesure       # rien de neuf
    mv   s2, a0

    la   t0, degres           # la table donne la température de chaque code
    add  t0, t0, a0
    lb   a1, 0(t0)            # octet signé
    li   a2, MOINS            # hors de l'échelle, sonde coupée : « --°C »
    li   a3, MOINS
    li   t1, MINI
    blt  a1, t1, afficher
    li   t1, MAXI
    bgt  a1, t1, afficher

    la   t3, chiffres
    bltz a1, negatif
    li   a2, 0                # chiffre des dizaines : éteint s'il vaut 0
    li   t1, 10
    li   t2, 0
dizaines:                     # RV32I ne divise pas : on retire 10 tant qu'on peut
    blt  a1, t1, reste
    addi a1, a1, -10
    addi t2, t2, 1
    j    dizaines
reste:
    beqz t2, unites
    add  t2, t2, t3
    lbu  a2, 0(t2)
    j    unites
negatif:
    neg  a1, a1               # a2 garde le signe moins
unites:
    add  t2, a1, t3
    lbu  a3, 0(t2)

afficher:                     # a2 : premier chiffre, a3 : deuxième
    slli a3, a3, 8
    or   a2, a2, a3
    li   t0, UNITE
    slli t0, t0, 16
    or   a2, a2, t0
    sw   a2, OUT(s0)          # les quatre chiffres changent ensemble
    j    mesure

.rodata
chiffres:                     # segments g f e d c b a, de 0 à 9
    .byte 0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F

# Température au milieu de chaque code n, arrondie au degré :
#   R = 4,7 kΩ · (256 / (n + 0,5) − 1)      T = 1 / (1/298,15 + ln(R / 10 kΩ) / 3950) − 273,15
degres:
    .byte  -62,  -49,  -42,  -38,  -34,  -31,  -28,  -26,  -24,  -22,  -21,  -19,  -18,  -16,  -15,  -14   # 0
    .byte  -13,  -12,  -11,  -10,   -9,   -8,   -7,   -6,   -5,   -4,   -4,   -3,   -2,   -1,   -1,    0   # 16
    .byte    1,    1,    2,    3,    3,    4,    5,    5,    6,    6,    7,    7,    8,    8,    9,   10   # 32
    .byte   10,   11,   11,   12,   12,   13,   13,   14,   14,   14,   15,   15,   16,   16,   17,   17   # 48
    .byte   18,   18,   19,   19,   19,   20,   20,   21,   21,   22,   22,   22,   23,   23,   24,   24   # 64
    .byte   24,   25,   25,   26,   26,   26,   27,   27,   28,   28,   28,   29,   29,   30,   30,   30   # 80
    .byte   31,   31,   32,   32,   32,   33,   33,   34,   34,   34,   35,   35,   35,   36,   36,   37   # 96
    .byte   37,   37,   38,   38,   39,   39,   39,   40,   40,   40,   41,   41,   42,   42,   42,   43   # 112
    .byte   43,   44,   44,   44,   45,   45,   46,   46,   46,   47,   47,   48,   48,   48,   49,   49   # 128
    .byte   50,   50,   51,   51,   51,   52,   52,   53,   53,   54,   54,   54,   55,   55,   56,   56   # 144
    .byte   57,   57,   58,   58,   59,   59,   60,   60,   61,   61,   62,   62,   63,   63,   64,   64   # 160
    .byte   65,   65,   66,   66,   67,   67,   68,   68,   69,   70,   70,   71,   71,   72,   73,   73   # 176
    .byte   74,   74,   75,   76,   76,   77,   78,   79,   79,   80,   81,   81,   82,   83,   84,   85   # 192
    .byte   85,   86,   87,   88,   89,   90,   91,   92,   93,   94,   95,   96,   97,   98,   99,  101   # 208
    .byte  102,  103,  105,  106,  108,  109,  111,  112,  114,  116,  118,  120,  122,  124,  127,  127   # 224
    .byte  127,  127,  127,  127,  127,  127,  127,  127,  127,  127,  127,  127,  127,  127,  127,  127   # 240
