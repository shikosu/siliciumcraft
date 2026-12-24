"""Programme RV32I aléatoire de src/test/resources/riscv/random.bin.

Usage : random_program.py <sortie.bin>. Le programme écrit x0 à x30 à la suite de ses données, puis sur la
sortie standard : exécuté par qemu-riscv32 dans un ELF minimal, il a donné random.regs, la référence.
"""
import random,struct,sys
rnd=random.Random(32); out=[]
def R(f7,rs2,rs1,f3,rd,op): return f7<<25|rs2<<20|rs1<<15|f3<<12|rd<<7|op
def I(imm,rs1,f3,rd,op): return (imm&0xfff)<<20|rs1<<15|f3<<12|rd<<7|op
def S(imm,rs2,rs1,f3): return ((imm>>5)&0x7f)<<25|rs2<<20|rs1<<15|f3<<12|(imm&31)<<7|0x23
def B(imm,rs2,rs1,f3): return ((imm>>12)&1)<<31|((imm>>5)&0x3f)<<25|rs2<<20|rs1<<15|f3<<12|((imm>>1)&15)<<8|((imm>>11)&1)<<7|0x63
def J(imm,rd): return ((imm>>20)&1)<<31|((imm>>1)&0x3ff)<<21|((imm>>11)&1)<<20|((imm>>12)&0xff)<<12|rd<<7|0x6f
# x31 = base des donnees (jamais ecrit ensuite) ; AUIPC exclu car dependant de l'adresse de chargement
N=6000; DATA=1024
out.append(0x00000f97); out.append(0)  # auipc x31,0 ; addi x31,x31,<donnees>
reg=lambda:rnd.randrange(32); dst=lambda:rnd.randrange(31)
for r in range(1,31): out.append(rnd.getrandbits(20)<<12|r<<7|0x37); out.append(I(rnd.getrandbits(12),r,0,r,0x13))
while len(out)<N:
    k=rnd.random()
    # x31 vaut une adresse : on ne la lit que comme base memoire
    a,b=rnd.randrange(31),rnd.randrange(31)
    if k<.35:
        f3=rnd.randrange(8); f7=0x20 if f3 in(0,5) and rnd.random()<.5 else 0; out.append(R(f7,b,a,f3,dst(),0x33))
    elif k<.6:
        f3=rnd.randrange(8); imm=rnd.getrandbits(12)
        if f3==1: imm&=31
        if f3==5: imm=imm&31|(0x400 if rnd.random()<.5 else 0)
        out.append(I(imm,a,f3,dst(),0x13))
    elif k<.65: out.append(rnd.getrandbits(20)<<12|dst()<<7|0x37)
    elif k<.8:
        f3=rnd.choice([0,1,2,4,5]); al=1<<(f3&3); out.append(I(rnd.randrange(0,DATA//al)*al-0,31,f3,dst(),0x03))
    elif k<.92:
        f3=rnd.randrange(3); al=1<<f3; out.append(S(rnd.randrange(0,DATA//al)*al,b,31,f3))
    elif k<.98: out.append(B(4*rnd.randrange(1,6),b,a,rnd.choice([0,1,4,5,6,7])))
    else: out.append(J(4*rnd.randrange(1,6),0))
out+= [0x13]*6
end=len(out)*4
# sortie qemu : range x0..x30 apres les donnees puis write(1,buf,124) ; exit(0)
dump=[S(DATA+4*r,r,31,2) for r in range(31)]
tail=dump+[I(1,0,0,10,0x13),I(DATA,31,0,11,0x13),I(124,0,0,12,0x13),I(64,0,0,17,0x13),0x73,I(0,0,0,10,0x13),I(93,0,0,17,0x13),0x73]
data=end+4*len(tail); hi=(data+0x800)>>12; out[0]=hi<<12|31<<7|0x17; out[1]=I(data-(hi<<12),31,0,31,0x13)
prog=out+tail
blob=struct.pack("<%dI"%len(prog),*prog)+bytes(rnd.getrandbits(8) for _ in range(DATA))+b"\0"*128
open(sys.argv[1],"wb").write(blob); print("mots",len(prog),"fin au pc",hex(end+4*len(dump)))
