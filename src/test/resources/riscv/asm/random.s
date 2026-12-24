# Engendré par tools/riscv/gen_asm_corpus.py
L0:
slt x6, x16, s7
L1:
lb s3, 1(x0)
L2:
jr -2048(s7)
L3:
jalr a0, a0, -2048
L4:
mv s10, s11
L5:
lui x26, 1048575
L6:
jal L0
L7:
sltz a4, t0
L8:
mv x16, t0
L9:
sra a1, x10, x29
L10:
lui s2, 0
L11:
auipc x4, 1048575
L12:
sgtz x17, t5
L13:
lhu s2, L208
L14:
jalr s7, t2, 1639
L15:
xori t2, x16, 2047
L16:
sgtz a4, x15
L17:
lui x10, 1048575
L18:
jalr a1
L19:
sb a3, L0, t6
L20:
bgtu x16, zero, L0
L21:
jal L0
L22:
sgtz x4, s8
L23:
not t1, x12
L24:
bgeu t0, tp, L0
L25:
auipc x6, 1048575
L26:
sgtz x30, x20
L27:
lh ra, L5
L28:
slli s11, t1, 11
L29:
sb s4, 1539(x5)
L30:
neg t0, s9
L31:
jr x20
L32:
lui s8, 0
L33:
xor t2, s0, a6
L34:
j L221
L35:
lui ra, 0
L36:
slt sp, x31, a2
L37:
blez x29, L2
L38:
lb s6, 2047(t2)
L39:
lw s1, 1(ra)
L40:
jalr x29, s11, 1369
L41:
sw t6, -1(x13)
L42:
jalr a5, x0
L43:
sltiu x28, x31, 1
L44:
snez a5, t4
L45:
and s9, x4, s3
L46:
andi a2, s0, 1
L47:
lbu a2, 105(ra)
L48:
jalr sp, s1
L49:
bltz s8, L291
L50:
seqz t2, s5
L51:
call L0
L52:
jal s3, L0
L53:
andi a3, x16, -1
L54:
srai ra, t1, 2
L55:
sra a2, s8, s0
L56:
jalr x11
L57:
sgtz a1, t1
L58:
not zero, a3
L59:
ble s6, a7, L6
L60:
la s0, L255
L61:
not ra, gp
L62:
sb t5, -2048(x14)
L63:
lbu t2, 2047(t4)
L64:
lbu ra, L179
L65:
sltiu x13, gp, 1
L66:
lb a0, -290(a3)
L67:
la a2, L279
L68:
add x22, s9, x17
L69:
sltu a1, s4, a7
L70:
lhu a1, 1(a0)
L71:
sh a2, 1(gp)
L72:
sgtz t4, s0
L73:
slti s4, s6, -1461
L74:
bgtz zero, L177
L75:
lhu s9, 1(a1)
L76:
lb t2, -1(tp)
L77:
j L0
L78:
lw zero, -2048(s11)
L79:
jal L0
L80:
sh t4, -2048(t4)
L81:
j L0
L82:
neg s10, tp
L83:
lhu s5, 0(s0)
L84:
sltz s1, gp
L85:
slli s3, zero, 1
L86:
srli x21, s9, 6
L87:
add t6, x16, sp
L88:
sll zero, x4, t3
L89:
lui x9, 0
L90:
xori x14, s8, -2048
L91:
sll a5, a7, x25
L92:
jalr t0, 1(s7)
L93:
andi a1, s2, 0
L94:
srai t3, t5, 24
L95:
sh a0, 1(x5)
L96:
srli t4, s5, 18
L97:
sub s3, s9, x6
L98:
snez s8, s2
L99:
jalr t5, x30, -2048
L100:
addi x13, s7, 2047
L101:
jalr a1, -2048(ra)
L102:
j L153
L103:
tail L330
L104:
bgtz s7, L133
L105:
bgez x24, L0
L106:
lb x17, 0(t1)
L107:
bltu x1, x30, L336
L108:
jal s2, L0
L109:
bgeu s11, s2, L0
L110:
srli ra, s0, 4
L111:
auipc s6, 0
L112:
lbu s9, 2047(ra)
L113:
jalr x20, 1(t0)
L114:
sltiu a0, s9, 2047
L115:
call L33
L116:
ble ra, x12, L270
L117:
sltu s8, a5, a7
L118:
jr zero
L119:
andi x26, s7, -2048
L120:
blt tp, s11, L119
L121:
srai gp, t3, 10
L122:
lw zero, 2047(a1)
L123:
bltz s8, L318
L124:
beqz s8, L381
L125:
bgtz a0, L123
L126:
lh t6, 2047(x26)
L127:
addi ra, x25, -2048
L128:
mv s10, x0
L129:
srai ra, x4, 16
L130:
slti x24, x4, -1
L131:
la s9, L228
L132:
bltz a7, L182
L133:
lw x29, 1538(x30)
L134:
sb s10, L346, a1
L135:
call L144
L136:
jr ra
L137:
sw s2, -338(t4)
L138:
jal L0
L139:
jalr -775(a4)
L140:
lui x31, 392871
L141:
lhu s7, 0(t6)
L142:
jalr -1(s6)
L143:
bgez s6, L408
L144:
slli x7, a2, 31
L145:
srli x31, gp, 0
L146:
lw x31, -2048(s5)
L147:
sb x25, -1(sp)
L148:
srai x22, t1, 31
L149:
jal s9, L255
L150:
sb x19, -2048(a0)
L151:
lh x11, -1(x10)
L152:
jr -1(s0)
L153:
sb x20, L274, s9
L154:
slli tp, x26, 30
L155:
sltu a4, x19, a1
L156:
srli x27, t1, 7
L157:
jr -634(x23)
L158:
sltiu x0, t4, -1
L159:
auipc s3, 0
L160:
tail L302
L161:
seqz t5, x28
L162:
lw a6, 2047(ra)
L163:
auipc t3, 454318
L164:
slti s5, s4, -1005
L165:
lh s3, -2048(t2)
L166:
mv x12, x7
L167:
srli x20, x17, 3
L168:
sw s5, L326, t6
L169:
jalr 2047(s1)
L170:
sw t1, 2047(s9)
L171:
lui x16, 207894
L172:
sltz x21, a4
L173:
bleu s4, s3, L318
L174:
jr 1(t2)
L175:
jal s5, L0
L176:
bgtz sp, L385
L177:
auipc sp, 1048575
L178:
ori s2, s8, -2048
L179:
auipc x21, 898088
L180:
lbu t2, -2048(x1)
L181:
xor x14, s3, x6
L182:
srai t0, a2, 30
L183:
sb a6, -1(s9)
L184:
lb t5, -2048(x15)
L185:
mv s8, a2
L186:
sb t0, L0, s4
L187:
sgtz ra, t3
L188:
neg s9, a0
L189:
sltiu x14, t1, 1
L190:
lb a6, L444
L191:
addi a0, gp, 104
L192:
lui x27, 1048575
L193:
sub a6, t6, t1
L194:
snez t0, s11
L195:
lbu s10, L148
L196:
sltz x19, x2
L197:
srai t3, x9, 27
L198:
sb a7, -2048(s7)
L199:
jr x23
L200:
lhu a3, -1(s4)
L201:
lw x11, 0(s2)
L202:
slti a0, x11, 1
L203:
la x29, L363
L204:
sb a5, 1732(s10)
L205:
bne zero, a1, L21
L206:
sb t0, L311, a3
L207:
sltu x15, a3, x18
L208:
jal gp, L332
L209:
xor s7, a7, s3
L210:
jalr s7
L211:
sltz x15, t6
L212:
jalr a1, t1, -2048
L213:
bnez t2, L236
L214:
snez x21, a7
L215:
lui x0, 0
L216:
sltu s10, s2, s9
L217:
lbu s7, -2048(s4)
L218:
lbu x3, L489
L219:
sub s9, s2, x28
L220:
call L218
L221:
call L0
L222:
jr zero
L223:
ble t3, gp, L254
L224:
tail L384
L225:
jal L432
L226:
and x16, s11, t1
L227:
sb a2, 2047(x23)
L228:
sltiu x6, x0, 0
L229:
jalr a4, s8
L230:
tail L440
L231:
sltu x22, t4, s11
L232:
andi a3, x18, -2048
L233:
bnez zero, L524
L234:
call L70
L235:
beq x9, sp, L124
L236:
andi s11, x28, 1
L237:
or t5, a6, t3
L238:
beq s5, s4, L251
L239:
beqz s5, L254
L240:
sb x3, -1(a4)
L241:
sb t3, 2047(t3)
L242:
jr 1(s10)
L243:
mv x27, x23
L244:
ble t5, s7, L361
L245:
lhu t2, -1(sp)
L246:
lhu t1, -1(s2)
L247:
bne x19, x28, L187
L248:
sw x10, 184(x26)
L249:
lw s0, 0(a2)
L250:
beqz gp, L347
L251:
blez s2, L113
L252:
jal s8, L439
L253:
sltiu x0, s1, -1
L254:
la x6, L135
L255:
bne x25, x17, L76
L256:
bgt zero, x24, L105
L257:
jalr x14, 292(s1)
L258:
jalr t2, ra
L259:
xori s8, t1, 2047
L260:
lbu s10, -1(t2)
L261:
call L319
L262:
lbu s11, L149
L263:
lui s5, 1048575
L264:
lb t0, -2048(tp)
L265:
lui s10, 480197
L266:
sh s0, L551, s10
L267:
lw s11, 2047(ra)
L268:
slt x10, t4, a6
L269:
bnez x22, L7
L270:
slli s10, s7, 24
L271:
bgtu sp, s10, L44
L272:
and x31, x10, t4
L273:
bgeu t3, t3, L455
L274:
bltz x3, L539
L275:
mv tp, a4
L276:
sb gp, -1(a4)
L277:
mv a4, s0
L278:
bgez a6, L475
L279:
slli s1, tp, 22
L280:
sh x0, L375, s7
L281:
lui x8, 925706
L282:
lh a1, 2047(x28)
L283:
snez s8, t4
L284:
tail L88
L285:
slli x11, x1, 15
L286:
call L551
L287:
srai a7, tp, 31
L288:
add a7, x31, x14
L289:
call L295
L290:
sw s3, -2048(s10)
L291:
la sp, L540
L292:
jalr s4, sp, 0
L293:
bgt t6, a3, L0
L294:
jal s4, L158
L295:
not s10, x10
L296:
slti gp, x14, 2047
L297:
sb t3, -2048(t6)
L298:
j L247
L299:
j L560
L300:
sw s11, L155, t2
L301:
sra s1, tp, sp
L302:
auipc s1, 212189
L303:
bgtu t5, x8, L368
L304:
jal x4, L76
L305:
srl x22, t1, x9
L306:
jal L509
L307:
jalr t5, t1, -869
L308:
jal s9, L437
L309:
srli sp, x13, 17
L310:
beqz s2, L123
L311:
srli sp, x18, 16
L312:
sw x30, 0(a0)
L313:
lui a2, 1048575
L314:
auipc t2, 0
L315:
lui gp, 993606
L316:
jal L405
L317:
sb a1, 2047(a0)
L318:
sltu a0, s1, t4
L319:
lh sp, 0(t4)
L320:
la x31, L449
L321:
lw s0, -140(x3)
L322:
ori x10, a6, 861
L323:
j L287
L324:
sra s6, t1, a7
L325:
lb s1, L532
L326:
slti s11, s3, 0
L327:
sgtz x3, x28
L328:
sh x8, -1(x12)
L329:
snez x21, s0
L330:
srli t0, a5, 3
L331:
jal L83
L332:
la t3, L53
L333:
sltu a3, x9, x22
L334:
slli a2, a0, 29
L335:
blez a4, L228
L336:
srli x23, a4, 0
L337:
sh a7, 1(x3)
L338:
lh x4, 1(ra)
L339:
lui x16, 0
L340:
j L518
L341:
sltu x3, x15, x10
L342:
lb t4, 1657(s6)
L343:
bgeu x11, x16, L509
L344:
jalr s9
L345:
sh x9, -2048(x9)
L346:
lui s6, 253339
L347:
jr x19
L348:
bltu x31, s0, L130
L349:
jal L277
L350:
lb s2, -2048(gp)
L351:
lui s5, 1048575
L352:
jr a3
L353:
lhu s2, 2047(x13)
L354:
sub a7, x15, x5
L355:
la s4, L526
L356:
auipc x15, 352455
L357:
srli x13, a6, 1
L358:
sh t0, -825(a1)
L359:
slti ra, s6, -1
L360:
auipc a6, 0
L361:
jalr a3, x26
L362:
bleu x23, x5, L263
L363:
slti a7, x6, 440
L364:
sltu a7, x28, x5
L365:
slli ra, s10, 18
L366:
srai t4, a3, 13
L367:
lhu s10, -2048(x16)
L368:
ori a6, x8, -2048
L369:
xori a1, a1, -1
L370:
lh x5, -1(t4)
L371:
lui x30, 4613
L372:
jalr s6, gp
L373:
sltz s0, s11
L374:
sh t0, 1(a7)
L375:
sltiu zero, t6, 1
L376:
la x21, L371
L377:
lbu x26, 2047(x6)
L378:
seqz x21, a7
L379:
auipc a3, 1048575
L380:
add s5, sp, x25
L381:
srli s5, a2, 8
L382:
j L538
L383:
slli a5, s5, 31
L384:
sb a1, 0(s11)
L385:
bgez a0, L464
L386:
sltz a7, x30
L387:
jr 0(t1)
L388:
lui s9, 85076
L389:
lui x8, 961201
L390:
la x22, L477
L391:
add x8, t2, x8
L392:
sb x15, -877(ra)
L393:
bgtz tp, L120
L394:
sb x7, -1(x7)
L395:
lh s4, L463
L396:
lh sp, L509
L397:
auipc a3, 682247
L398:
sb s4, 768(t4)
L399:
bnez s8, L482
L400:
lb t6, 0(s0)
L401:
mv x0, x17
L402:
addi s11, x2, -1
L403:
lw x2, 1(x23)
L404:
lhu a2, 1(a2)
L405:
beqz s5, L239
L406:
snez x13, x29
L407:
lh a0, 2047(a4)
L408:
or gp, a6, s3
L409:
auipc a7, 1048575
L410:
sltiu t2, t3, 1
L411:
sh t5, 1(a2)
L412:
sh x14, L426, x23
L413:
sll x19, s5, t5
L414:
lb t3, 2047(x6)
L415:
lui s0, 141952
L416:
lhu s8, 2047(s2)
L417:
jalr s2, a2
L418:
snez x23, t4
L419:
jalr t3, gp, 0
L420:
beq ra, s4, L278
L421:
lui x4, 1048575
L422:
ble t6, gp, L703
L423:
addi t4, t4, 0
L424:
bge x2, t3, L263
L425:
slti x13, t1, -2048
L426:
jr -703(t4)
L427:
jal L369
L428:
sub x8, s7, s10
L429:
la s11, L291
L430:
mv s4, a1
L431:
ble t5, a0, L432
L432:
auipc x26, 846545
L433:
sh t4, -7(x26)
L434:
xori a2, s10, 0
L435:
jr 729(x28)
L436:
or s11, x4, a5
L437:
slli s7, t4, 9
L438:
jalr -2048(x14)
L439:
blt a1, gp, L440
L440:
jal a4, L733
L441:
mv gp, t5
L442:
or a5, s5, s7
L443:
tail L520
L444:
auipc s2, 0
L445:
bltz t2, L735
L446:
sb x22, 0(a6)
L447:
blez x19, L472
L448:
add s11, x29, t6
L449:
slt s10, s10, s4
L450:
jr 0(s6)
L451:
sltiu s7, x25, -1
L452:
sltz x8, s2
L453:
bgez a7, L350
L454:
blez gp, L558
L455:
ori s4, s7, -1895
L456:
jr s7
L457:
slli a6, a1, 8
L458:
bleu x23, s5, L721
L459:
lh x10, -1510(a1)
L460:
lui a4, 670274
L461:
sh s8, 648(x30)
L462:
sltu gp, x3, x5
L463:
add s10, s5, s4
L464:
beqz s9, L261
L465:
not s7, x24
L466:
auipc x28, 1048575
L467:
tail L400
L468:
xor x10, s5, s5
L469:
lb t2, -842(s7)
L470:
la s6, L379
L471:
bgt x29, a5, L716
L472:
jal L204
L473:
lui a7, 850138
L474:
lbu gp, 1(t0)
L475:
ble x19, x5, L425
L476:
not t4, ra
L477:
jal L492
L478:
blt a4, tp, L389
L479:
la a5, L578
L480:
lui s2, 570270
L481:
la x30, L320
L482:
slti x22, s6, -1
L483:
srai a0, a1, 9
L484:
bnez x28, L344
L485:
sh x7, 1(t2)
L486:
sb x0, 1(tp)
L487:
jalr 2047(tp)
L488:
not x1, t2
L489:
j L646
L490:
xori a0, sp, -2048
L491:
sgtz s5, x7
L492:
bgtz t2, L609
L493:
jal ra, L591
L494:
j L594
L495:
bge sp, t3, L260
L496:
andi a4, a1, -1334
L497:
lw s3, L446
L498:
jr -1(s9)
L499:
beq x1, s9, L637
L500:
andi x25, s6, 0
L501:
ble a3, x18, L408
L502:
sub s4, a0, t4
L503:
lw s9, 2024(x0)
L504:
jr a6
L505:
ori s8, a2, -1
L506:
ori s2, a0, -2048
L507:
slli s7, t1, 8
L508:
srli s11, x12, 31
L509:
j L403
L510:
sh s1, 2047(s9)
L511:
snez x19, a4
L512:
bgt x6, a7, L400
L513:
add a4, s2, x25
L514:
lb s6, 1(s10)
L515:
srli x21, t3, 11
L516:
bgeu gp, x8, L281
L517:
srai t2, x8, 23
L518:
srli s10, a1, 16
L519:
lh a3, -2048(a2)
L520:
tail L777
L521:
sh s6, 1(x5)
L522:
add x6, s7, tp
L523:
auipc t3, 73808
L524:
lh t3, L408
L525:
srai a7, tp, 0
L526:
slli s3, a6, 25
L527:
auipc ra, 414403
L528:
lw x2, 1993(s8)
L529:
srai x18, x7, 14
L530:
seqz x12, zero
L531:
lui s8, 0
L532:
snez s0, gp
L533:
sltiu x19, a4, 1
L534:
jalr a3, s0, 1
L535:
bnez a6, L505
L536:
srli t0, x0, 30
L537:
lui t3, 491157
L538:
not ra, a6
L539:
seqz t6, a0
L540:
lui x17, 1040935
L541:
slti x27, ra, 2047
L542:
add x13, s3, t5
L543:
jalr s3
L544:
sh x0, -1(x14)
L545:
bgtz s3, L456
L546:
sh s2, L820, t5
L547:
jal s6, L662
L548:
lhu s4, L820
L549:
auipc a3, 1021450
L550:
bnez t3, L843
L551:
bnez ra, L489
L552:
call L678
L553:
bge x0, s7, L554
L554:
lb s0, 1(t3)
L555:
sw a6, 2047(t4)
L556:
jalr -1(s10)
L557:
snez s0, tp
L558:
sgtz t5, t5
L559:
not a3, x10
L560:
not s0, s2
L561:
auipc s1, 733609
L562:
slli a0, x30, 21
L563:
sb x16, L747, a7
L564:
sh s10, -2048(t5)
L565:
lhu a2, 1(a6)
L566:
tail L787
L567:
la a1, L529
L568:
lui x29, 453895
L569:
jalr x3, a3
L570:
lb x20, L679
L571:
jal tp, L271
L572:
auipc a5, 0
L573:
ble t1, x15, L494
L574:
lui tp, 1048575
L575:
srl x17, x30, x17
L576:
sb zero, -1(s4)
L577:
auipc t0, 1048575
L578:
jalr x25
L579:
auipc s11, 1048575
L580:
auipc t2, 796368
L581:
neg t0, x11
L582:
bge gp, x17, L626
L583:
sw x14, 0(x16)
L584:
slli x0, gp, 3
L585:
sra x1, x19, gp
L586:
sh s1, -1(zero)
L587:
bnez x13, L720
L588:
srai x23, x24, 20
L589:
seqz a6, s5
L590:
sw a7, 1638(t0)
L591:
addi a7, sp, 0
L592:
sh a0, 0(s4)
L593:
srai x12, a7, 19
L594:
sw ra, 2047(ra)
L595:
andi a0, a5, 0
L596:
slli x3, s2, 18
L597:
lb x20, -2048(a5)
L598:
bleu s7, x23, L853
L599:
lui x24, 410357
L600:
j L377
L601:
slti t3, x27, 2047
L602:
mv x4, x22
L603:
blez s11, L762
L604:
sltiu t3, s8, -1
L605:
xori s2, a7, 1
L606:
srli s7, s0, 8
L607:
bgtz s7, L362
L608:
blt a3, s8, L781
L609:
srai s2, x14, 8
L610:
srai s6, t3, 19
L611:
lw a4, 978(s2)
L612:
lb x8, 2047(a0)
L613:
addi x4, a7, 0
L614:
la tp, L721
L615:
lb t5, 223(a7)
L616:
sra tp, t0, s8
L617:
bltz t3, L408
L618:
sw t6, 0(x19)
L619:
beqz x31, L908
L620:
srli t6, t6, 10
L621:
add t3, t0, s11
L622:
j L529
L623:
lb s1, 0(x27)
L624:
jalr 1(x30)
L625:
la s3, L571
L626:
jr t6
L627:
bge tp, a4, L774
L628:
sh s3, -459(s8)
L629:
srli x2, s5, 9
L630:
slli x26, s9, 23
L631:
lw a5, 2047(s5)
L632:
bgez s4, L556
L633:
jalr 2047(s4)
L634:
sb a6, 2047(s6)
L635:
blez s9, L654
L636:
bltz t1, L499
L637:
sb t3, -1(s9)
L638:
bgez gp, L924
L639:
srli x11, s6, 31
L640:
not s3, x25
L641:
sb s10, 2047(s6)
L642:
slli x10, t1, 12
L643:
bge t4, a2, L528
L644:
lbu zero, -583(s5)
L645:
auipc a1, 0
L646:
tail L766
L647:
sra x16, x28, t0
L648:
slli a5, x26, 21
L649:
jalr x19, x22, -1
L650:
auipc s11, 0
L651:
bleu s2, a3, L363
L652:
auipc t1, 549141
L653:
auipc x19, 0
L654:
jal s0, L397
L655:
lbu s7, -679(x9)
L656:
bleu sp, t5, L423
L657:
sgtz t3, x4
L658:
bgtz s7, L494
L659:
sh gp, -1(x24)
L660:
bgt gp, t0, L707
L661:
jalr a3, x13
L662:
sb s0, L666, x8
L663:
srli s8, x0, 27
L664:
srli x11, x1, 18
L665:
lb gp, 0(t3)
L666:
sh a3, 922(tp)
L667:
ble t2, a1, L618
L668:
srai a6, t2, 6
L669:
lw x7, L642
L670:
jal s6, L698
L671:
sh a6, L616, x22
L672:
jalr x2, s2
L673:
addi s2, x10, -1
L674:
sh t1, 1(x19)
L675:
or x18, s10, x2
L676:
auipc t2, 665399
L677:
slli s8, a2, 15
L678:
sltiu x9, ra, -1
L679:
j L862
L680:
bltz s1, L636
L681:
lw s10, 2047(a2)
L682:
sw x13, L521, x25
L683:
sw a4, 2047(s4)
L684:
ble a6, s10, L514
L685:
auipc s9, 0
L686:
bgez t0, L416
L687:
auipc x13, 645768
L688:
sw t5, 2047(s2)
L689:
bne t2, a6, L970
L690:
lh x13, -210(s3)
L691:
slli x15, s7, 17
L692:
srai s2, s8, 23
L693:
ori x12, x2, 2047
L694:
auipc x15, 0
L695:
slli x15, s7, 30
L696:
bne s2, x21, L931
L697:
jalr gp, gp
L698:
sw s0, -2048(a7)
L699:
jalr x15, 1(t5)
L700:
jalr t1
L701:
xori t6, a7, 0
L702:
blt a7, t6, L664
L703:
lb tp, 0(x4)
L704:
blez s4, L466
L705:
slt t4, x7, x2
L706:
bnez s4, L617
L707:
tail L741
L708:
j L641
L709:
sgtz x2, t0
L710:
bnez a0, L869
L711:
bgtz t5, L660
L712:
sb t5, 1(s9)
L713:
slli x3, t1, 29
L714:
andi x18, a7, -2048
L715:
lhu x10, 2047(a0)
L716:
la s7, L616
L717:
bltz gp, L685
L718:
blez a7, L423
L719:
bgez x29, L693
L720:
beq x31, tp, L635
L721:
slli x3, t4, 8
L722:
auipc x15, 313612
L723:
bgtz s5, L890
L724:
lb x26, -414(x31)
L725:
neg a6, a4
L726:
lb x21, -1(x9)
L727:
beqz a7, L440
L728:
jalr 1(t4)
L729:
la x25, L497
L730:
srai t4, s0, 13
L731:
auipc x18, 11437
L732:
srai t2, x15, 14
L733:
sb a7, L864, s4
L734:
lw zero, -1(x29)
L735:
slli t1, a4, 27
L736:
ori t1, s3, 1060
L737:
and x4, x3, s1
L738:
mv gp, s7
L739:
beqz a3, L796
L740:
andi x29, t0, -2048
L741:
lb s1, L571
L742:
or s0, a5, t2
L743:
bltu x10, s8, L888
L744:
jr -1457(x20)
L745:
bgez sp, L550
L746:
lh x11, L526
L747:
sh a4, -1(a3)
L748:
srai s9, s11, 25
L749:
lhu t3, L703
L750:
call L661
L751:
la s6, L853
L752:
lh s0, -2048(t1)
L753:
andi x26, t3, -1
L754:
srai x21, t0, 1
L755:
andi x12, x15, 1
L756:
sb x25, 1(s1)
L757:
jalr s10, -1(s6)
L758:
sb a4, 0(x6)
L759:
sb x31, 2047(x13)
L760:
sw ra, -1(s11)
L761:
snez s4, x24
L762:
seqz zero, s4
L763:
add s8, a2, tp
L764:
beqz t1, L679
L765:
or zero, a0, gp
L766:
not x12, x24
L767:
sh s6, -1(x10)
L768:
la s10, L639
L769:
blt ra, x3, L989
L770:
srli s2, a3, 27
L771:
call L1012
L772:
add t6, zero, t6
L773:
slt t5, s7, sp
L774:
jr s2
L775:
or s9, x7, s0
L776:
andi a4, zero, -879
L777:
lhu s1, L701
L778:
beq t5, x13, L696
L779:
bgeu x28, s1, L992
L780:
bgez s11, L941
L781:
j L680
L782:
addi t6, s11, -1
L783:
lh a6, -2048(s7)
L784:
srli t4, x6, 2
L785:
lh a1, L655
L786:
mv s10, s1
L787:
slti t4, a5, 0
L788:
bltz gp, L741
L789:
beq x19, s11, L1039
L790:
addi tp, x29, 1
L791:
sub x31, a4, x1
L792:
j L917
L793:
sb x19, -1354(x25)
L794:
lb s6, 1(a6)
L795:
jal L513
L796:
bgt gp, s0, L915
L797:
lbu gp, 1(t1)
L798:
jalr x11
L799:
sll a6, x2, s5
L800:
snez x31, x26
L801:
jalr x24
L802:
sh a7, 2047(ra)
L803:
lw x31, 1(x25)
L804:
jal s10, L1077
L805:
srli t5, zero, 13
L806:
ble a6, ra, L797
L807:
snez x4, a4
L808:
j L581
L809:
not s1, x14
L810:
sw sp, -744(x16)
L811:
slli t0, zero, 3
L812:
sh a1, L608, t5
L813:
auipc s11, 1048575
L814:
jal t5, L1088
L815:
blez x8, L663
L816:
auipc t0, 592117
L817:
sh s1, -1(s2)
L818:
beq x28, t0, L1111
L819:
auipc a7, 0
L820:
lw x4, 1(a6)
L821:
sub ra, x23, a4
L822:
bgeu x9, a5, L960
L823:
bne s6, a4, L929
L824:
snez a2, sp
L825:
or s9, x5, s8
L826:
srai x15, a1, 10
L827:
bgtz s3, L597
L828:
jalr s6, x29, -515
L829:
beqz s4, L648
L830:
and a1, s5, a7
L831:
slli t1, a1, 17
L832:
and a1, x7, gp
L833:
sh a7, L1011, x5
L834:
sra x20, a1, s11
L835:
slti s4, t2, 0
L836:
jalr x29, gp, -842
L837:
bnez t0, L581
L838:
bgtz s5, L544
L839:
jr -1(t6)
L840:
jal L567
L841:
lui t6, 99485
L842:
srai a7, x6, 13
L843:
srai t6, t6, 7
L844:
sgtz t3, a7
L845:
srl t6, zero, sp
L846:
sh a2, L990, x2
L847:
auipc a1, 1048575
L848:
srli a1, a2, 8
L849:
sb x29, 0(s2)
L850:
lbu s8, L655
L851:
sh a5, L1136, a5
L852:
j L842
L853:
sw gp, 0(a5)
L854:
sw x26, 818(x12)
L855:
auipc t6, 0
L856:
jal x12, L947
L857:
sll x25, s10, sp
L858:
xori x27, s8, 0
L859:
slti s8, x23, -2048
L860:
sw sp, 2047(s5)
L861:
sgtz s9, a4
L862:
slli tp, a4, 27
L863:
lh t5, -2048(a6)
L864:
j L677
L865:
jalr s5, x0, 1753
L866:
sra a3, t3, a5
L867:
snez s5, ra
L868:
srai t5, x23, 16
L869:
lhu x0, 1(x21)
L870:
addi a1, x20, -1
L871:
andi a5, s1, -1
L872:
srl t5, x28, x21
L873:
slli t0, s2, 5
L874:
blez t5, L945
L875:
lui sp, 674293
L876:
srai t1, a1, 20
L877:
srli x14, s2, 28
L878:
sltz x7, x29
L879:
ble x19, s3, L703
L880:
blez x12, L690
L881:
ble x29, t5, L745
L882:
srli t3, s5, 13
L883:
jalr t0, -983(x31)
L884:
auipc a6, 1048575
L885:
sltu s7, s9, t0
L886:
add t0, s6, gp
L887:
bne s8, x3, L939
L888:
j L1086
L889:
lh x10, 1(a2)
L890:
bgtu a0, a4, L852
L891:
auipc sp, 0
L892:
lbu s5, 2047(t2)
L893:
lui x11, 1048575
L894:
blez s2, L1170
L895:
jalr a7, t5, 1
L896:
lh x8, -1(s9)
L897:
srai a3, x13, 5
L898:
sub s6, zero, x5
L899:
bgtz x28, L762
L900:
blt a1, a0, L1110
L901:
slt x0, x11, x3
L902:
sw t2, L719, gp
L903:
slt x11, x22, s11
L904:
lb s7, 1(t6)
L905:
andi a1, s8, -1
L906:
call L1181
L907:
snez x23, x8
L908:
bgtu x7, x1, L816
L909:
call L768
L910:
mv t4, s8
L911:
sra a7, s1, sp
L912:
lbu s3, 1(x19)
L913:
srai t3, a1, 9
L914:
lw a5, L795
L915:
sw x11, 0(t2)
L916:
jalr x29
L917:
srai gp, t2, 25
L918:
lbu x27, -446(x0)
L919:
bltu x19, a4, L736
L920:
beqz t6, L971
L921:
lui s11, 241667
L922:
bltu a2, a5, L1165
L923:
srli x26, a5, 10
L924:
lhu x24, 1275(s7)
L925:
ori s2, t4, 0
L926:
lhu x13, -2048(a5)
L927:
srli zero, s0, 15
L928:
lui a2, 0
L929:
neg x13, x14
L930:
lui t6, 0
L931:
jal a5, L770
L932:
slti x16, x17, -2048
L933:
neg a7, s0
L934:
jal L1136
L935:
bgez s9, L777
L936:
lh s2, L841
L937:
bgtz s9, L1117
L938:
ble ra, t0, L676
L939:
lhu s4, L1150
L940:
addi a0, t3, 0
L941:
lhu x24, 0(t5)
L942:
sb ra, L984, gp
L943:
bltz a5, L733
L944:
sb x15, -2048(s1)
L945:
seqz ra, x5
L946:
j L808
L947:
jalr a3, s4
L948:
srli a3, t0, 18
L949:
xori s10, t3, -2048
L950:
srl s9, x18, s3
L951:
jalr -1(x20)
L952:
bgeu s11, sp, L1222
L953:
beqz s3, L856
L954:
srli x3, s3, 8
L955:
jal a0, L927
L956:
lui s8, 1048575
L957:
auipc a5, 492619
L958:
sb x1, -2048(x2)
L959:
slli s10, zero, 27
L960:
ori s9, s6, -1
L961:
blez s3, L945
L962:
ble x20, a2, L1176
L963:
lui s11, 0
L964:
beqz tp, L710
L965:
bgtu sp, t6, L923
L966:
blt x9, a3, L1052
L967:
sw t5, L798, x3
L968:
blez s2, L879
L969:
mv x21, s3
L970:
lhu tp, 0(x22)
L971:
sltz a5, s0
L972:
bnez s8, L1262
L973:
sgtz x17, a5
L974:
mv sp, t1
L975:
sw x25, L820, ra
L976:
beqz a5, L845
L977:
sll x10, t2, s10
L978:
sltz t6, gp
L979:
lb s3, -1(a4)
L980:
sw a5, 2047(a4)
L981:
lhu zero, 1(sp)
L982:
lui t6, 1048575
L983:
snez x25, x21
L984:
sltiu t1, a1, 2047
L985:
jal L973
L986:
jalr x11, a0
L987:
srli x19, x17, 18
L988:
bgtz t6, L1238
L989:
sw t4, -1(s7)
L990:
slli s1, t5, 4
L991:
la t3, L1125
L992:
bge t5, t4, L893
L993:
srli x29, s6, 3
L994:
sgtz t4, x24
L995:
slli x30, s7, 7
L996:
sb gp, 2047(x8)
L997:
lhu x29, 2047(sp)
L998:
sh zero, 1(a6)
L999:
sltz a1, tp
L1000:
addi s6, x16, -2048
L1001:
lh a0, L940
L1002:
lui s6, 1048575
L1003:
bnez t4, L720
L1004:
bleu a4, a5, L830
L1005:
jalr sp
L1006:
beqz s7, L870
L1007:
beqz x15, L1162
L1008:
sltiu s9, a5, -2048
L1009:
lh x5, L1187
L1010:
lui a7, 0
L1011:
ori x31, s10, 0
L1012:
sgtz s7, x0
L1013:
sh s8, -2048(t5)
L1014:
tail L1165
L1015:
ori t1, s8, -2048
L1016:
or x4, s6, x26
L1017:
bltz x10, L988
L1018:
sltu t6, sp, t2
L1019:
j L1173
L1020:
blez sp, L1147
L1021:
xor s9, a6, a0
L1022:
sgtz a3, a5
L1023:
sgtz x29, t0
L1024:
auipc s0, 0
L1025:
tail L1284
L1026:
jal x27, L1200
L1027:
lw x24, L824
L1028:
blt t6, t1, L980
L1029:
sb x4, -838(t0)
L1030:
auipc a6, 0
L1031:
slli s10, s1, 27
L1032:
xori x12, x28, -2048
L1033:
sub s2, x3, s4
L1034:
lhu x24, 0(t4)
L1035:
sw s11, -1(a1)
L1036:
sw t2, 1976(tp)
L1037:
tail L1042
L1038:
sltu x16, zero, s4
L1039:
lui a6, 0
L1040:
jalr a7, t2, -717
L1041:
slt s2, gp, x7
L1042:
bgtz zero, L1256
L1043:
beq x30, x7, L760
L1044:
bgtu s3, t2, L803
L1045:
srli s9, a6, 19
L1046:
lhu s7, L979
L1047:
slti a1, s1, -1
L1048:
bgtu a7, a6, L863
L1049:
srai a5, a1, 24
L1050:
lui a2, 859159
L1051:
lw x16, 2047(x15)
L1052:
lh a1, -2048(s10)
L1053:
call L930
L1054:
addi t6, a2, -1
L1055:
beqz s0, L892
L1056:
srai a0, a5, 27
L1057:
jr -2048(s5)
L1058:
bleu x9, x10, L1024
L1059:
jalr t5, t6
L1060:
srli s7, x10, 0
L1061:
beqz a5, L1017
L1062:
lb a6, L1248
L1063:
blt s7, s8, L1089
L1064:
slli gp, t1, 24
L1065:
sra t4, a3, x30
L1066:
or x20, a1, t3
L1067:
neg zero, s0
L1068:
bgtz s4, L1244
L1069:
slli x4, gp, 5
L1070:
sltz gp, x27
L1071:
slli s9, a2, 16
L1072:
lhu t2, 2047(a7)
L1073:
sltu s9, a5, x25
L1074:
jal L904
L1075:
or a2, s5, sp
L1076:
andi s2, x14, -2048
L1077:
lui t3, 1048575
L1078:
beqz x19, L959
L1079:
jalr t1, s3
L1080:
jalr 2047(t1)
L1081:
la gp, L1115
L1082:
sb x14, L1085, s8
L1083:
lw x25, 2047(ra)
L1084:
lbu a5, 1(x6)
L1085:
sltiu a3, sp, -2048
L1086:
slt x18, t4, x0
L1087:
slt zero, zero, t2
L1088:
jal L1239
L1089:
jr s6
L1090:
jalr s11, ra, 683
L1091:
sw s0, 0(t3)
L1092:
call L844
L1093:
sh s6, 1(t2)
L1094:
bgeu s2, t3, L1318
L1095:
la a6, L1392
L1096:
bltz tp, L829
L1097:
sh s9, -1(x1)
L1098:
mv x26, s9
L1099:
addi tp, gp, -2048
L1100:
ble t6, x24, L1246
L1101:
bnez s8, L1139
L1102:
lh sp, 37(t3)
L1103:
sb x6, -682(x21)
L1104:
lhu zero, -1(t6)
L1105:
xori t2, s10, 1
L1106:
addi zero, a6, -1
L1107:
beq t6, a6, L1221
L1108:
bltu x27, s1, L810
L1109:
j L930
L1110:
sb t4, 2047(x18)
L1111:
bltz x15, L1105
L1112:
lw x25, L1071
L1113:
bgtz s8, L1014
L1114:
lb a7, 2047(a7)
L1115:
jalr a5, s4
L1116:
seqz s2, a4
L1117:
bgtz x18, L901
L1118:
sub t5, s11, x10
L1119:
jr x16
L1120:
ori zero, s2, 1
L1121:
slli a0, a3, 17
L1122:
auipc sp, 0
L1123:
auipc s3, 1048575
L1124:
jalr x10, tp, 0
L1125:
lw t5, -2048(sp)
L1126:
bleu s6, a2, L1354
L1127:
auipc t4, 1048575
L1128:
jr -1237(a6)
L1129:
sra s11, t3, x29
L1130:
j L1387
L1131:
la s7, L1349
L1132:
neg t1, s1
L1133:
bgeu s6, s1, L1110
L1134:
auipc x3, 1048575
L1135:
lui x0, 0
L1136:
slt s0, x27, x30
L1137:
srai t5, s0, 3
L1138:
call L983
L1139:
jal x11, L1333
L1140:
snez a0, a2
L1141:
srli t0, a6, 19
L1142:
srai s11, zero, 0
L1143:
bgtz t3, L1075
L1144:
jr -1(gp)
L1145:
sb t4, -2048(s6)
L1146:
slli a6, x31, 27
L1147:
lbu s6, -1(t0)
L1148:
seqz x0, s6
L1149:
lh x23, 0(x27)
L1150:
sgtz s10, a5
L1151:
j L1344
L1152:
jalr s0, -2048(tp)
L1153:
slli x25, x17, 19
L1154:
bltu s4, x24, L1255
L1155:
seqz s0, a5
L1156:
j L1245
L1157:
bltz x21, L1277
L1158:
jal L1307
L1159:
tail L1446
L1160:
sw s8, L1178, x24
L1161:
snez s5, a3
L1162:
lui s2, 0
L1163:
la a0, L1090
L1164:
sb s11, 1(a6)
L1165:
or s9, s1, x27
L1166:
jalr s9, 1(s1)
L1167:
j L1215
L1168:
slli s9, x22, 20
L1169:
jal L1261
L1170:
lh s4, 2047(t3)
L1171:
lb x25, -2048(sp)
L1172:
tail L1057
L1173:
auipc t0, 53166
L1174:
and a5, s3, x31
L1175:
la s3, L895
L1176:
lhu a1, -2048(s4)
L1177:
sll s11, s5, x31
L1178:
jr x22
L1179:
srli tp, s2, 5
L1180:
auipc a5, 7180
L1181:
lb a5, L1335
L1182:
blez x0, L941
L1183:
sltz s3, a5
L1184:
sw gp, L1303, s1
L1185:
lbu x27, 96(a0)
L1186:
andi s8, x20, -1
L1187:
srli x13, s4, 1
L1188:
srai x26, s0, 11
L1189:
j L1242
L1190:
xori x28, t6, -2048
L1191:
lbu s1, -2048(s3)
L1192:
j L1116
L1193:
bltz s8, L1279
L1194:
sll s11, t1, x4
L1195:
lhu a7, 1(a2)
L1196:
auipc x11, 1048575
L1197:
srai x13, s6, 25
L1198:
neg x29, t5
L1199:
sltiu a2, a5, -1691
L1200:
srli x8, t6, 15
L1201:
sltu x15, a3, s11
L1202:
srli x29, s3, 19
L1203:
ori s1, s4, -2048
L1204:
lhu x14, 253(s5)
L1205:
mv t6, s11
L1206:
lbu t5, -1(x13)
L1207:
sgtz s11, a3
L1208:
lui x24, 1048575
L1209:
srai t3, x17, 7
L1210:
call L985
L1211:
srli x24, x25, 7
L1212:
jal s7, L961
L1213:
not t0, sp
L1214:
auipc x14, 1048575
L1215:
bnez zero, L1283
L1216:
srai tp, a6, 7
L1217:
lhu sp, L1401
L1218:
auipc t6, 571463
L1219:
auipc a7, 0
L1220:
slli a5, t3, 26
L1221:
jalr -1(s6)
L1222:
sw t0, 2047(s7)
L1223:
srli a1, x1, 29
L1224:
ble s4, ra, L1355
L1225:
srai s0, a1, 5
L1226:
srli a5, a7, 1
L1227:
lui s8, 0
L1228:
ble a5, s9, L1507
L1229:
xor x13, s7, s8
L1230:
beq s9, t3, L1244
L1231:
sw ra, 1(x19)
L1232:
ble gp, t3, L1276
L1233:
sb x12, L965, x6
L1234:
srai x24, zero, 2
L1235:
sh t6, L1380, a1
L1236:
sll x21, s4, a2
L1237:
bgt a0, tp, L1030
L1238:
sw x23, 1175(a7)
L1239:
xori x3, x29, -1
L1240:
jr -2048(s6)
L1241:
la a7, L1088
L1242:
lui t5, 1048575
L1243:
srli tp, t2, 23
L1244:
xor s3, s8, x15
L1245:
j L1150
L1246:
lw a5, 0(s3)
L1247:
slti s10, t2, 1
L1248:
lui x10, 1048575
L1249:
xori s5, x15, 0
L1250:
call L1368
L1251:
bgt s3, a1, L1111
L1252:
lbu s7, -1(s5)
L1253:
neg t0, x31
L1254:
sh s6, -170(a7)
L1255:
sw t3, L1072, x15
L1256:
j L1177
L1257:
lhu x31, 0(s2)
L1258:
sh t3, 1(t5)
L1259:
or s2, zero, x12
L1260:
jal ra, L1188
L1261:
slti s2, t1, 0
L1262:
sub x25, x3, t3
L1263:
srli x8, sp, 31
L1264:
jal x26, L1293
L1265:
tail L1316
L1266:
mv x16, t6
L1267:
lui t1, 806798
L1268:
bltz t4, L1222
L1269:
blez t0, L1360
L1270:
jr -2048(x13)
L1271:
slt x2, x3, s4
L1272:
lhu s11, -2048(s1)
L1273:
seqz s5, s6
L1274:
jal x0, L1134
L1275:
xori s10, x6, 1
L1276:
bgt a7, x22, L1253
L1277:
j L1028
L1278:
not x29, a4
L1279:
not s11, s0
L1280:
jal t4, L1100
L1281:
jal a3, L1507
L1282:
sb s4, 2047(s9)
L1283:
slli s6, s9, 13
L1284:
mv x9, a0
L1285:
sh zero, 1(x5)
L1286:
srai a6, s3, 18
L1287:
lw s1, -2048(t2)
L1288:
sh s10, 2047(x28)
L1289:
add s10, a7, t3
L1290:
bgtz x23, L1147
L1291:
bltz x18, L1017
L1292:
bgtz zero, L1560
L1293:
sb sp, 2047(x2)
L1294:
lh s0, 761(a3)
L1295:
beq ra, a3, L1201
L1296:
or s5, zero, t6
L1297:
lh a1, L999
L1298:
andi s11, x2, -2048
L1299:
beqz x11, L1074
L1300:
sltiu tp, x9, 2047
L1301:
add x19, tp, x7
L1302:
blt t3, s9, L1378
L1303:
lb a0, 340(x22)
L1304:
sw s4, 1(x23)
L1305:
slt sp, x15, ra
L1306:
slli t2, a2, 9
L1307:
bne a4, x26, L1443
L1308:
srli s6, x13, 2
L1309:
slli zero, x7, 18
L1310:
sll t6, s0, x23
L1311:
seqz x12, x17
L1312:
not t1, x17
L1313:
jalr a5, zero, -2048
L1314:
srli s6, a6, 31
L1315:
lb s8, -864(a3)
L1316:
lh s3, 1(gp)
L1317:
lw x5, 0(s1)
L1318:
or s5, a3, a3
L1319:
sh ra, 2047(a4)
L1320:
sltiu x11, x17, 1
L1321:
sw s11, -2048(a4)
L1322:
jal a7, L1243
L1323:
slti s6, x11, 2047
L1324:
mv ra, x24
L1325:
addi s9, a3, -1
L1326:
sb s5, 2047(s11)
L1327:
slli s7, x13, 15
L1328:
call L1530
L1329:
lui s4, 0
L1330:
sltiu s7, s11, -2048
L1331:
snez t5, s4
L1332:
tail L1622
L1333:
sgtz s5, x31
L1334:
auipc s9, 0
L1335:
jalr t2, s2
L1336:
sw x8, -2048(a5)
L1337:
blez a6, L1067
L1338:
bgez x7, L1116
L1339:
lw x3, -1(s11)
L1340:
slli t5, t0, 15
L1341:
sw x29, 1(t0)
L1342:
mv x0, t0
L1343:
call L1539
L1344:
lui s0, 0
L1345:
lhu ra, -1(a3)
L1346:
xori x24, x7, -2048
L1347:
la s4, L1274
L1348:
lhu s11, 1(s6)
L1349:
sb a2, 0(gp)
L1350:
jal a3, L1077
L1351:
jalr s8, a1
L1352:
slti s6, x13, -1
L1353:
slti x28, a2, -2048
L1354:
slli t0, a7, 15
L1355:
bgez a0, L1299
L1356:
sltu s4, gp, x29
L1357:
lb sp, -2048(t3)
L1358:
bgeu x24, s11, L1184
L1359:
sltiu t1, a4, -1
L1360:
bge s0, t4, L1320
L1361:
bne s9, s6, L1123
L1362:
jalr -1(s5)
L1363:
srli s4, s7, 0
L1364:
bgtz a4, L1145
L1365:
andi s1, t4, 1695
L1366:
not a4, tp
L1367:
srai x5, s7, 28
L1368:
jal L1265
L1369:
xor x31, x14, t6
L1370:
sltiu tp, a0, 0
L1371:
jalr a4, -1(s9)
L1372:
auipc s2, 0
L1373:
jr 0(zero)
L1374:
auipc x18, 279671
L1375:
lhu zero, -1(x28)
L1376:
sra x4, x18, s2
L1377:
seqz x0, a6
L1378:
auipc a0, 1048575
L1379:
auipc t6, 0
L1380:
tail L1124
L1381:
slti x17, x30, -1821
L1382:
sub s10, x28, t0
L1383:
sra s11, t4, x8
L1384:
slli x27, a2, 19
L1385:
addi t6, t3, 2047
L1386:
lw s1, -1(x31)
L1387:
snez s10, x25
L1388:
bgt x19, t4, L1285
L1389:
lbu t5, 0(t6)
L1390:
xori t0, zero, 0
L1391:
lh x1, -2048(x15)
L1392:
neg a2, x1
L1393:
slli x12, a4, 28
L1394:
jal L1515
L1395:
bnez a1, L1443
L1396:
ble x29, gp, L1682
L1397:
j L1348
L1398:
sltiu sp, x12, 2047
L1399:
blez s3, L1445
L1400:
addi t1, x15, 0
L1401:
jalr x15, x2
L1402:
auipc s3, 0
L1403:
mv t2, s8
L1404:
lhu s11, L1583
L1405:
jalr gp, 1(s10)
L1406:
jalr -2048(t1)
L1407:
sb t3, L1606, a1
L1408:
srli t0, s2, 17
L1409:
la a6, L1260
L1410:
sw t0, 0(s1)
L1411:
srli a3, s11, 18
L1412:
seqz s1, s9
L1413:
sw s11, 0(s7)
L1414:
srai t6, zero, 14
L1415:
xor x15, t3, a2
L1416:
srl a0, t1, x15
L1417:
sb gp, 1(x21)
L1418:
srai s6, a2, 12
L1419:
mv t4, a3
L1420:
sw x8, L1296, t0
L1421:
sgtz x5, sp
L1422:
bgt s11, s10, L1521
L1423:
bge zero, zero, L1580
L1424:
auipc t3, 1048575
L1425:
auipc x18, 0
L1426:
auipc s7, 0
L1427:
sh s9, -1(t0)
L1428:
beqz x27, L1596
L1429:
sw s8, 1(a0)
L1430:
tail L1228
L1431:
slti x29, t5, -1
L1432:
ble s8, t5, L1567
L1433:
srli a5, a2, 26
L1434:
jr x21
L1435:
sb a3, 2047(s0)
L1436:
sw t6, 2047(t2)
L1437:
sh x19, L1209, a7
L1438:
slti ra, x15, -1
L1439:
sh t4, -1(t2)
L1440:
srai x24, x0, 13
L1441:
bge x17, s10, L1392
L1442:
sh tp, L1170, x19
L1443:
sw t6, 1(sp)
L1444:
bgtu sp, a6, L1179
L1445:
call L1610
L1446:
mv a0, a1
L1447:
lbu x16, -542(s0)
L1448:
slti a2, tp, -2048
L1449:
jal s10, L1518
L1450:
blez x8, L1548
L1451:
not s1, t0
L1452:
srl a5, x21, s0
L1453:
sgtz a3, a3
L1454:
sw t6, 1(x26)
L1455:
sub a4, x21, x9
L1456:
bgeu a3, x20, L1376
L1457:
call L1478
L1458:
slt x19, zero, t1
L1459:
j L1651
L1460:
lh t1, 1(a3)
L1461:
andi s3, x2, 2047
L1462:
and t1, t3, tp
L1463:
bnez t5, L1259
L1464:
sw s3, -1520(a5)
L1465:
la x13, L1405
L1466:
jal L1486
L1467:
srai x18, sp, 24
L1468:
beq x25, s9, L1424
L1469:
jr 0(t2)
L1470:
la a4, L1423
L1471:
auipc x14, 1048575
L1472:
srl x17, s0, a5
L1473:
lui a7, 1048575
L1474:
sb s9, 0(x7)
L1475:
jal L1564
L1476:
bge zero, a1, L1575
L1477:
auipc s11, 246237
L1478:
sub sp, x25, x19
L1479:
jal L1566
L1480:
jalr -2048(x31)
L1481:
lw gp, 1(a6)
L1482:
ori x5, x16, -1
L1483:
xor t3, s10, x10
L1484:
auipc x18, 1048575
L1485:
bgez x3, L1587
L1486:
auipc x31, 702654
L1487:
bltz s11, L1404
L1488:
andi a3, t5, -1
L1489:
bge t3, x30, L1384
L1490:
bleu x19, zero, L1777
L1491:
srai s1, x7, 5
L1492:
ori x17, x16, -1
L1493:
bgtz gp, L1247
L1494:
auipc x30, 1048575
L1495:
lui gp, 639906
L1496:
snez x22, s10
L1497:
bltz x17, L1491
L1498:
bgez s2, L1337
L1499:
bge x7, a3, L1578
L1500:
lbu x28, 2047(x13)
L1501:
lb x31, -2048(t4)
L1502:
snez x1, t4
L1503:
lw s8, -1(x31)
L1504:
tail L1710
L1505:
jalr 1(ra)
L1506:
auipc x7, 0
L1507:
beqz s4, L1655
L1508:
sh x1, 0(a7)
L1509:
lui s11, 303470
L1510:
seqz a5, x12
L1511:
jalr x8, -1(t1)
L1512:
sltiu a1, a7, -1
L1513:
bnez x17, L1683
L1514:
sh zero, 2047(tp)
L1515:
addi s0, a1, -1358
L1516:
lui x22, 0
L1517:
lui s9, 0
L1518:
sw t2, L1294, s11
L1519:
sb t1, -2048(t4)
L1520:
sb a4, -1(s4)
L1521:
sgtz x7, s3
L1522:
lui t2, 0
L1523:
lh t6, -2023(a6)
L1524:
bltz a3, L1570
L1525:
blez t5, L1499
L1526:
blt x20, x7, L1619
L1527:
blt s4, s0, L1280
L1528:
ble a3, x21, L1642
L1529:
auipc s11, 0
L1530:
la x15, L1780
L1531:
sw s9, -2048(x25)
L1532:
srl t6, x20, a4
L1533:
jalr s9, -1(a3)
L1534:
sltiu x27, t1, -2020
L1535:
sll s11, x30, ra
L1536:
jr s0
L1537:
mv t6, sp
L1538:
jr x27
L1539:
bnez t3, L1796
L1540:
mv t5, s7
L1541:
auipc t6, 586068
L1542:
lb a3, 1(a4)
L1543:
jal s5, L1675
L1544:
j L1647
L1545:
bgt s4, sp, L1621
L1546:
slli x19, x31, 14
L1547:
slt t0, x17, x27
L1548:
lhu a6, L1819
L1549:
slti s3, s2, -2048
L1550:
lui a3, 341944
L1551:
auipc zero, 0
L1552:
sh x14, 0(s8)
L1553:
sb a1, -1124(s5)
L1554:
not a3, t5
L1555:
sh s8, -894(s4)
L1556:
bgt gp, x0, L1793
L1557:
neg zero, a5
L1558:
jalr s9
L1559:
jalr tp, ra, 1
L1560:
sra x24, sp, a5
L1561:
bltu a7, s4, L1727
L1562:
jalr x3
L1563:
la x18, L1427
L1564:
lb s9, 2047(s8)
L1565:
sltiu t2, x9, 513
L1566:
sb a2, 0(t5)
L1567:
sh t3, 2047(x5)
L1568:
xori s3, t5, -2048
L1569:
sb x4, 1778(zero)
L1570:
sh x28, 2047(zero)
L1571:
ori t2, x30, 464
L1572:
sb x0, 2047(s0)
L1573:
neg s3, x16
L1574:
sltiu s4, s1, 0
L1575:
jalr t4, a3
L1576:
sh s5, -1(t0)
L1577:
lw a3, -1863(x17)
L1578:
lw ra, L1329
L1579:
sra s3, zero, s8
L1580:
xori a0, ra, 1
L1581:
srli s10, t1, 9
L1582:
call L1593
L1583:
lui x15, 1048575
L1584:
neg s4, a7
L1585:
sb t3, 1(s4)
L1586:
andi s4, s10, 2047
L1587:
sgtz x3, x6
L1588:
srai s10, x28, 13
L1589:
sub x11, s11, a6
L1590:
blez zero, L1745
L1591:
lh x31, -1(x9)
L1592:
jalr x0
L1593:
la x29, L1381
L1594:
sb s0, 1(x24)
L1595:
blez s10, L1415
L1596:
lui s10, 0
L1597:
seqz x3, x7
L1598:
lui a6, 0
L1599:
beqz s10, L1351
L1600:
srl a6, a3, a0
L1601:
bge gp, x17, L1658
L1602:
srai s4, a6, 20
L1603:
lw x12, -2048(s0)
L1604:
srli ra, s6, 30
L1605:
jalr t3, s1, -707
L1606:
bgeu a5, s4, L1674
L1607:
slti x5, tp, -1
L1608:
jalr 0(s8)
L1609:
lui x5, 237664
L1610:
sh sp, 2047(gp)
L1611:
beqz s8, L1327
L1612:
or s0, a0, x23
L1613:
sb s8, 2047(x20)
L1614:
sw a7, 1(x24)
L1615:
jal a0, L1839
L1616:
sltiu s7, x4, 1
L1617:
sltz sp, a1
L1618:
jal L1598
L1619:
sw x7, L1644, x9
L1620:
lui gp, 558892
L1621:
jalr gp, -2048(a4)
L1622:
sra x23, x28, x24
L1623:
xori s4, x4, -2048
L1624:
lbu s2, -1(x21)
L1625:
la x29, L1682
L1626:
mv a2, s1
L1627:
call L1589
L1628:
srl t6, zero, tp
L1629:
sb s7, 0(zero)
L1630:
call L1340
L1631:
bgtu a5, x1, L1745
L1632:
lui a4, 1048575
L1633:
snez a0, x0
L1634:
la a7, L1740
L1635:
jr 0(t4)
L1636:
ori s10, x2, 0
L1637:
sgtz s0, s8
L1638:
bltu zero, x11, L1689
L1639:
not sp, a4
L1640:
slti s0, s1, -2048
L1641:
sb x17, L1629, t3
L1642:
srai x7, x27, 11
L1643:
xori a5, s4, 0
L1644:
lhu t1, 0(s0)
L1645:
jr 2047(s9)
L1646:
sh a4, L1673, x11
L1647:
sltu x9, a0, s6
L1648:
sltz a1, x10
L1649:
slt a6, a1, ra
L1650:
sw x28, -331(a2)
L1651:
bltz t0, L1665
L1652:
bgtu x2, sp, L1352
L1653:
slli s4, s4, 3
L1654:
la s6, L1656
L1655:
call L1493
L1656:
bgt zero, t1, L1712
L1657:
lui x26, 948658
L1658:
beq x26, s0, L1489
L1659:
sb a1, 1(t0)
L1660:
sw x3, 2047(a7)
L1661:
lb ra, -1(tp)
L1662:
slli x26, x7, 20
L1663:
sb ra, 1(a6)
L1664:
lh t5, -1(a2)
L1665:
andi x11, zero, -2048
L1666:
not x29, x26
L1667:
lh a7, L1720
L1668:
lhu x28, 0(t6)
L1669:
sh s11, 2047(t2)
L1670:
neg t1, s7
L1671:
lui a7, 612021
L1672:
sb x27, 1(t6)
L1673:
jr s6
L1674:
auipc x23, 0
L1675:
not t4, x31
L1676:
lb x28, -632(s11)
L1677:
jr a1
L1678:
bgtz s11, L1667
L1679:
jalr x10, s0
L1680:
tail L1509
L1681:
xori s10, s11, 1
L1682:
lhu s5, L1974
L1683:
srai t4, x19, 26
L1684:
tail L1485
L1685:
slti t4, s4, 0
L1686:
ori gp, a1, 2047
L1687:
lbu t3, 1(s4)
L1688:
bge x2, a7, L1666
L1689:
mv x14, x27
L1690:
lhu tp, -1(x20)
L1691:
call L1393
L1692:
lh s5, 0(a3)
L1693:
slli t2, x16, 25
L1694:
sltz sp, a1
L1695:
jalr s9, 1(s8)
L1696:
and x0, a3, t5
L1697:
jal L1485
L1698:
la a7, L1530
L1699:
lui x27, 1048575
L1700:
seqz a3, a1
L1701:
sb x9, L1596, s3
L1702:
sw s3, -2048(a3)
L1703:
lh ra, -2048(t0)
L1704:
not s10, a1
L1705:
srai s6, a4, 18
L1706:
jal t3, L1437
L1707:
jalr ra, 2047(x15)
L1708:
not a7, s9
L1709:
lw s3, 518(a0)
L1710:
sb zero, 1(x20)
L1711:
andi a7, x22, 2047
L1712:
jal L1757
L1713:
srli a5, t2, 10
L1714:
xori x16, s7, -1
L1715:
srli tp, sp, 11
L1716:
slli s9, s3, 0
L1717:
sltu s11, x9, x27
L1718:
jalr -1853(tp)
L1719:
srli a5, x26, 1
L1720:
lbu t0, 779(x7)
L1721:
xor s7, x25, sp
L1722:
bltu s7, x16, L1612
L1723:
bnez t0, L1682
L1724:
lui x20, 1048575
L1725:
auipc tp, 1048575
L1726:
la t4, L1878
L1727:
bgez x28, L1744
L1728:
la a1, L1664
L1729:
beqz t6, L1916
L1730:
mv s0, x13
L1731:
lbu a1, -1(zero)
L1732:
srai a4, x23, 15
L1733:
bgt t4, x30, L1759
L1734:
j L1692
L1735:
srli a4, x27, 18
L1736:
j L1534
L1737:
jalr s6
L1738:
jalr s6
L1739:
snez x17, a1
L1740:
jr a7
L1741:
sgtz a6, s8
L1742:
srai s8, a6, 8
L1743:
lui a3, 0
L1744:
sh x19, -2048(ra)
L1745:
srai x9, x1, 2
L1746:
jal x5, L1695
L1747:
sltz s0, t0
L1748:
sltu a0, ra, x28
L1749:
bgtz zero, L1615
L1750:
sltiu gp, a6, -1
L1751:
neg s11, t6
L1752:
bltu x18, s8, L1634
L1753:
lh t6, 2047(t3)
L1754:
xor x2, x11, s9
L1755:
srai a2, sp, 10
L1756:
jal L1481
L1757:
snez zero, t1
L1758:
auipc t0, 696768
L1759:
jr -2048(x15)
L1760:
auipc x2, 1048575
L1761:
neg t3, x20
L1762:
lui a0, 0
L1763:
bgez ra, L1692
L1764:
bleu t3, s6, L1948
L1765:
srai t1, x20, 0
L1766:
jr 1(t5)
L1767:
srai s8, a2, 15
L1768:
srai t5, x22, 12
L1769:
srli sp, x19, 3
L1770:
slti a1, x15, 1
L1771:
auipc x22, 1048575
L1772:
sgtz s0, a7
L1773:
bgez t0, L1724
L1774:
bgtz s9, L1666
L1775:
auipc x14, 0
L1776:
not ra, zero
L1777:
sh s9, -1(s1)
L1778:
bgt t2, x11, L2070
L1779:
sh t0, 0(t3)
L1780:
srli x5, a6, 30
L1781:
sw x10, L1814, x26
L1782:
slti t6, a1, -1
L1783:
sw x14, L1486, x29
L1784:
sb x0, 1(sp)
L1785:
srli x23, t0, 30
L1786:
slti x28, a3, 0
L1787:
sw x8, 0(x29)
L1788:
jalr x23, 1(a5)
L1789:
jr 0(x9)
L1790:
slli t1, s0, 9
L1791:
seqz tp, s9
L1792:
sb x20, -1(x11)
L1793:
mv tp, x14
L1794:
lui s9, 0
L1795:
bge x8, s1, L1506
L1796:
sb t1, 2047(x11)
L1797:
bgtz a5, L1632
L1798:
sltiu tp, t0, -1655
L1799:
bltz a0, L1822
L1800:
jal a5, L1551
L1801:
bltu t3, a5, L1874
L1802:
sltu t1, s7, s8
L1803:
lb tp, 137(a1)
L1804:
seqz x15, t0
L1805:
lh s3, 2047(a4)
L1806:
sh s8, 2047(t1)
L1807:
lw x24, 0(t4)
L1808:
beqz a0, L2053
L1809:
la a0, L1739
L1810:
jal s3, L1706
L1811:
slt x16, s0, x13
L1812:
slli x27, s9, 1
L1813:
sltiu s4, t2, -1
L1814:
lhu sp, 1(x2)
L1815:
lbu t3, 0(x27)
L1816:
srli s4, a1, 15
L1817:
not t5, x0
L1818:
call L1824
L1819:
xori x21, x30, -2048
L1820:
j L1929
L1821:
lui t0, 1048575
L1822:
la x9, L1895
L1823:
jal tp, L1772
L1824:
sw a4, -1(x8)
L1825:
lui a1, 0
L1826:
lbu s1, -1(x5)
L1827:
add s11, x18, a0
L1828:
sw gp, L2124, s7
L1829:
auipc x31, 438724
L1830:
srli t1, a7, 25
L1831:
bge ra, a6, L1556
L1832:
sh x28, -2048(t3)
L1833:
sh s5, 1(s9)
L1834:
bgez x14, L2050
L1835:
ori t4, s5, -1
L1836:
jal x10, L1806
L1837:
beqz x6, L1988
L1838:
lhu s6, -164(x1)
L1839:
lhu a2, 0(x18)
L1840:
lhu s1, L1622
L1841:
sll ra, s7, s0
L1842:
bgtu x17, zero, L1829
L1843:
not x30, t5
L1844:
srli t4, s6, 9
L1845:
add x5, a0, sp
L1846:
sh s11, 0(gp)
L1847:
xor sp, x7, a2
L1848:
jalr 1(t1)
L1849:
sw t3, 1(a2)
L1850:
lui s8, 465997
L1851:
lh x6, 37(sp)
L1852:
mv x8, x28
L1853:
lh s6, -2048(sp)
L1854:
sub zero, gp, a7
L1855:
jr 0(gp)
L1856:
sh t1, 2047(x14)
L1857:
j L1862
L1858:
jalr gp, x10, -1
L1859:
srai a3, x18, 17
L1860:
jal s5, L1920
L1861:
bgtz s5, L2144
L1862:
sll a3, t3, a4
L1863:
xori s4, x16, -1284
L1864:
bgeu s4, a0, L2067
L1865:
andi tp, t4, 2047
L1866:
sgtz zero, a4
L1867:
bne x7, zero, L1846
L1868:
bgtz x4, L1792
L1869:
jr 0(a4)
L1870:
sb x2, -2048(a0)
L1871:
sgtz x15, x18
L1872:
jalr x27, x10, 0
L1873:
lui tp, 723928
L1874:
and t1, a5, t2
L1875:
sgtz a0, a4
L1876:
srli x25, a1, 22
L1877:
jalr x15, s1
L1878:
lhu x1, -1177(t4)
L1879:
la x3, L2017
L1880:
jalr t6
L1881:
bltu t2, tp, L1652
L1882:
lui a2, 118517
L1883:
blez t6, L1783
L1884:
bgtu s2, a6, L2030
L1885:
slti s7, t1, -1
L1886:
auipc t0, 1048575
L1887:
jal L2091
L1888:
sltiu s0, t2, -1
L1889:
bge t5, s3, L1730
L1890:
bgtu x31, a6, L2138
L1891:
lhu x13, -1(x3)
L1892:
srai s1, s1, 2
L1893:
lh a4, 1132(x23)
L1894:
lui x18, 0
L1895:
slt zero, gp, x10
L1896:
call L2145
L1897:
beqz gp, L2174
L1898:
tail L2042
L1899:
srli x4, x31, 16
L1900:
lui t3, 1048575
L1901:
auipc tp, 946934
L1902:
lhu x22, -1(t4)
L1903:
neg x0, x6
L1904:
auipc a2, 1048575
L1905:
srai a2, x19, 21
L1906:
jr s9
L1907:
lbu s7, 0(t1)
L1908:
sh x9, L2139, t6
L1909:
j L1892
L1910:
slli a5, s9, 8
L1911:
jalr s7, s1, 1
L1912:
srli a6, tp, 29
L1913:
bgeu t2, x1, L1995
L1914:
lh gp, 1(s10)
L1915:
beq x17, s0, L2023
L1916:
jal L1839
L1917:
lb x11, L1709
L1918:
sll x10, a5, t0
L1919:
auipc x30, 0
L1920:
jalr 0(x2)
L1921:
sb x24, -2048(x11)
L1922:
call L1622
L1923:
sw x1, 1726(s6)
L1924:
lb a0, 1(ra)
L1925:
lhu x20, 2047(s10)
L1926:
lui x5, 335423
L1927:
jalr s5, -2048(zero)
L1928:
sb sp, 890(tp)
L1929:
sb a1, -2048(ra)
L1930:
bgtz s0, L2119
L1931:
slti x16, s3, -1
L1932:
srai a5, x18, 9
L1933:
lh s2, -1(x23)
L1934:
bgtz x14, L1905
L1935:
slt t6, tp, a7
L1936:
sltz sp, zero
L1937:
seqz x24, s11
L1938:
sh gp, 2047(s11)
L1939:
lui x7, 533604
L1940:
srli zero, t5, 25
L1941:
sb x26, 2047(s10)
L1942:
neg a2, s11
L1943:
slti a5, s3, 1
L1944:
sb s9, -2048(a2)
L1945:
jalr s0, t2
L1946:
sw t2, 1(s7)
L1947:
jalr gp, 2047(s1)
L1948:
sh zero, -1797(s6)
L1949:
sltz a0, x2
L1950:
call L1896
L1951:
lb zero, L2230
L1952:
lb x22, 0(x29)
L1953:
srli sp, x17, 24
L1954:
lb s10, 0(a4)
L1955:
mv x26, ra
L1956:
ori x14, t3, -2048
L1957:
sltiu a6, x1, 0
L1958:
bgtz x25, L2218
L1959:
lui x24, 0
L1960:
sw s9, -1(x28)
L1961:
lui sp, 209713
L1962:
tail L2015
L1963:
jalr t0, -1(x0)
L1964:
sb a7, L1984, x11
L1965:
auipc x3, 667784
L1966:
snez s7, s0
L1967:
sh s6, L1859, x5
L1968:
lhu x28, 1(x26)
L1969:
lui a4, 0
L1970:
bltz x26, L2028
L1971:
ori x12, x4, 2047
L1972:
sh x18, L1802, x31
L1973:
sra gp, s6, s11
L1974:
jal x20, L1933
L1975:
srli x12, s1, 7
L1976:
sltiu x25, a4, 0
L1977:
auipc a6, 0
L1978:
la a6, L2147
L1979:
slti zero, x30, 1076
L1980:
snez zero, x31
L1981:
sb t3, L2145, x7
L1982:
bgtu t3, x22, L2174
L1983:
lw x1, -1(s8)
L1984:
jalr 2047(x25)
L1985:
jalr x20, x0, 1
L1986:
sw s3, L2098, x25
L1987:
srai a2, t1, 24
L1988:
slli x12, s11, 27
L1989:
slli x19, x8, 0
L1990:
jalr a5, 0(a7)
L1991:
bnez ra, L2226
L1992:
bgeu s6, t5, L1948
L1993:
mv t0, s7
L1994:
sltu t0, s1, t4
L1995:
sh s5, -621(x26)
L1996:
srli ra, s5, 5
L1997:
lui x23, 1048575
L1998:
jal s5, L2271
L1999:
bnez a1, L1919
L2000:
la x28, L2070
L2001:
bgeu t0, x5, L2021
L2002:
sw a6, 2047(t6)
L2003:
jal gp, L1962
L2004:
jalr a4, sp, 2047
L2005:
sltiu t0, a0, -1
L2006:
lui gp, 408650
L2007:
bgtz ra, L2189
L2008:
sw x3, 0(x14)
L2009:
jalr x30, -1(ra)
L2010:
bnez s1, L2233
L2011:
andi s9, s10, -1332
L2012:
auipc t2, 0
L2013:
sb ra, -2048(x27)
L2014:
bgez s3, L1934
L2015:
jr 2047(s5)
L2016:
sh t6, L2058, zero
L2017:
mv x28, s1
L2018:
lh zero, -2048(x2)
L2019:
xori a4, s1, 1157
L2020:
slt s7, s1, x12
L2021:
bgtz t0, L2281
L2022:
jalr t2, x9
L2023:
sb s5, -1(a4)
L2024:
lbu s0, -20(t4)
L2025:
auipc t6, 1048575
L2026:
j L2253
L2027:
lui x21, 832098
L2028:
auipc s9, 1048575
L2029:
sltz a0, a7
L2030:
seqz zero, sp
L2031:
sb s0, -2048(t6)
L2032:
auipc x11, 1048575
L2033:
not t2, a7
L2034:
jr -1(s8)
L2035:
sra x16, a0, a7
L2036:
auipc x10, 478711
L2037:
mv a4, s0
L2038:
jr x18
L2039:
sw a5, 2047(x7)
L2040:
lh s7, -1817(a2)
L2041:
jalr ra, x5, -256
L2042:
lb s6, 0(zero)
L2043:
auipc a5, 1048575
L2044:
jalr a5, s5
L2045:
jalr s7, x22, 1
L2046:
sw x3, 1(t4)
L2047:
mv s3, s4
L2048:
jalr t5, t3, 1
L2049:
blez x2, L2150
L2050:
xori s1, x8, -1
L2051:
auipc x22, 0
L2052:
lui x26, 65855
L2053:
bgtz a7, L1799
L2054:
lui zero, 633259
L2055:
auipc sp, 1048575
L2056:
sra s1, x1, sp
L2057:
sb a0, 0(s3)
L2058:
ori x31, a5, 2047
L2059:
tail L2022
L2060:
la s9, L2124
L2061:
snez t6, zero
L2062:
jal L2043
L2063:
or a4, t0, x23
L2064:
tail L2011
L2065:
lb x23, 1(x1)
L2066:
bnez x31, L1858
L2067:
xori s6, a5, 1
L2068:
auipc s5, 1048575
L2069:
jalr 1(zero)
L2070:
auipc a5, 0
L2071:
lh a2, 1(x7)
L2072:
lw ra, 0(x23)
L2073:
beqz t0, L2109
L2074:
srli x5, a2, 3
L2075:
xor gp, s0, s8
L2076:
auipc t5, 0
L2077:
bgt s4, a2, L2074
L2078:
andi x4, t0, -2048
L2079:
sh x4, 0(x24)
L2080:
srai x8, t2, 5
L2081:
bge s7, ra, L2240
L2082:
srli x14, x14, 18
L2083:
auipc a0, 1048575
L2084:
xori s7, s9, -2048
L2085:
slli s7, a2, 15
L2086:
lhu x27, -2048(s2)
L2087:
seqz t3, x14
L2088:
snez s9, x11
L2089:
sltu x0, s10, x31
L2090:
bge t0, s2, L1866
L2091:
sw s2, L1839, x11
L2092:
lw a3, 0(t3)
L2093:
lh x31, L2373
L2094:
la t3, L1906
L2095:
bgtu x22, x17, L1808
L2096:
jal L2183
L2097:
srai t0, s2, 0
L2098:
bltu a2, a7, L2213
L2099:
jalr x29, -2048(a6)
L2100:
not x21, x13
L2101:
sltu s5, a0, s11
L2102:
sh s9, -1915(t3)
L2103:
jal L1930
L2104:
sgtz s8, s10
L2105:
slti x19, t6, 0
L2106:
jal gp, L1836
L2107:
bgtz x29, L2114
L2108:
jalr -2048(t2)
L2109:
lh a7, 0(tp)
L2110:
seqz s2, s7
L2111:
auipc t2, 945715
L2112:
bnez x4, L1863
L2113:
beqz a5, L1948
L2114:
add s4, x16, x20
L2115:
xor t5, gp, x17
L2116:
slti s0, s6, 1
L2117:
lh s10, L2373
L2118:
lui x29, 1048575
L2119:
srli gp, s8, 3
L2120:
srli s7, a3, 14
L2121:
lhu s10, -1(x9)
L2122:
sltiu t0, x24, -2048
L2123:
xor s5, x3, x31
L2124:
jr -1(a6)
L2125:
bne t3, a3, L1892
L2126:
addi zero, x24, -2048
L2127:
ori x28, t6, 1
L2128:
slti a7, a7, -1
L2129:
auipc s0, 1048575
L2130:
and a1, x4, s0
L2131:
bltz s5, L2193
L2132:
j L2033
L2133:
la s11, L1898
L2134:
lui x14, 0
L2135:
ble x31, x17, L1935
L2136:
blt s4, x0, L2415
L2137:
auipc x6, 0
L2138:
ble a7, x29, L2175
L2139:
la x14, L2435
L2140:
and s9, x16, x29
L2141:
sltz s3, a7
L2142:
add x31, t1, s10
L2143:
sb s9, 2047(s8)
L2144:
lui s7, 1048575
L2145:
not t0, x4
L2146:
not s3, ra
L2147:
lui x24, 0
L2148:
bgez x31, L2310
L2149:
lb x0, -2048(sp)
L2150:
bgez s1, L2299
L2151:
slli x0, a7, 16
L2152:
sltu a4, x3, x9
L2153:
lb s3, -2048(zero)
L2154:
sw s3, L2064, x25
L2155:
or s7, x2, s1
L2156:
beqz sp, L2124
L2157:
sltu x7, s5, s4
L2158:
lbu s0, 2047(t2)
L2159:
lui x19, 0
L2160:
bnez s4, L1991
L2161:
lhu t6, 0(s3)
L2162:
call L1972
L2163:
lh x22, -2048(a1)
L2164:
beqz s7, L1877
L2165:
sltz t5, a4
L2166:
j L1900
L2167:
jr a0
L2168:
sb a2, 1(s9)
L2169:
lhu a4, 1306(s8)
L2170:
bnez x17, L2351
L2171:
lbu a0, L1952
L2172:
sb s8, -1(s6)
L2173:
jal L2394
L2174:
auipc x20, 1048575
L2175:
jalr t3, 0(x9)
L2176:
sh t1, 568(a2)
L2177:
jalr t2
L2178:
sw x30, 1(zero)
L2179:
xori t3, s10, -2048
L2180:
sra x14, x17, a4
L2181:
sw x0, L2132, t0
L2182:
sb s5, 2047(s1)
L2183:
sub t4, x25, a2
L2184:
j L2072
L2185:
seqz sp, x8
L2186:
auipc a4, 672628
L2187:
add x20, zero, s0
L2188:
bleu gp, a4, L1932
L2189:
sltu t4, x22, sp
L2190:
lbu s1, L2489
L2191:
srli t6, s2, 10
L2192:
or x7, a6, s6
L2193:
sb t5, -2048(a0)
L2194:
lhu s11, 1(s5)
L2195:
auipc a1, 590402
L2196:
la a3, L2464
L2197:
lui sp, 1048575
L2198:
bge s7, x0, L2041
L2199:
snez sp, x27
L2200:
neg s11, x29
L2201:
lbu a6, 1(s3)
L2202:
lw sp, 0(sp)
L2203:
and s7, a7, tp
L2204:
lh x21, 0(a5)
L2205:
beqz s4, L2465
L2206:
bgtz s11, L2452
L2207:
srli a1, a4, 10
L2208:
bgtz x9, L2064
L2209:
lbu x13, -2048(a5)
L2210:
bltz a3, L1973
L2211:
srai zero, s5, 11
L2212:
jalr ra
L2213:
lhu x18, 1(x2)
L2214:
slli s7, x22, 18
L2215:
srai a3, a5, 23
L2216:
slt s9, x27, a4
L2217:
auipc s1, 8844
L2218:
sra s9, x23, x23
L2219:
srli x21, s0, 28
L2220:
auipc x27, 311888
L2221:
snez a4, x18
L2222:
jalr -2048(t6)
L2223:
srai x17, s0, 9
L2224:
lui x13, 1048575
L2225:
lw x0, L2488
L2226:
srl t6, a4, s6
L2227:
sb x18, 0(t5)
L2228:
sh t6, 1(x5)
L2229:
andi tp, x10, -2048
L2230:
bgez s4, L1966
L2231:
bgtz a4, L1940
L2232:
sltiu x31, s7, -1
L2233:
sra s7, s7, x17
L2234:
bltu x15, t1, L2354
L2235:
lh x23, 2047(x8)
L2236:
bgtz x20, L2365
L2237:
jalr 2047(x19)
L2238:
lb zero, -1(zero)
L2239:
bgez s9, L2055
L2240:
lui t3, 0
L2241:
slli s2, x31, 13
L2242:
srli a0, s3, 4
L2243:
jal L2306
L2244:
sb x22, 0(s11)
L2245:
sra s6, x16, x6
L2246:
sub a4, a6, s1
L2247:
jr -2048(t3)
L2248:
slli a0, s9, 23
L2249:
slti t5, t0, 0
L2250:
lhu tp, -1673(zero)
L2251:
slti a7, x22, 2047
L2252:
sll a7, s1, s1
L2253:
srli x30, s10, 21
L2254:
lb a6, L1955
L2255:
jal t1, L2230
L2256:
sh s11, 2047(gp)
L2257:
jal s4, L2438
L2258:
tail L2119
L2259:
lw ra, L2494
L2260:
xori a4, t5, 2047
L2261:
beq x19, a7, L2379
L2262:
jalr x14, x13, 2012
L2263:
bne x11, a1, L2097
L2264:
snez tp, s2
L2265:
or t2, t5, s1
L2266:
not a1, s10
L2267:
sh s9, L2170, a2
L2268:
tail L2184
L2269:
jalr a0
L2270:
la s0, L2275
L2271:
lh s10, -1(t1)
L2272:
snez x8, t4
L2273:
sltu ra, x29, s1
L2274:
lbu t6, L2302
L2275:
j L2407
L2276:
jalr x28, 0(ra)
L2277:
srai x21, t1, 1
L2278:
auipc a3, 279480
L2279:
auipc x2, 368398
L2280:
bnez s6, L2394
L2281:
srai s9, x8, 12
L2282:
beqz t4, L2030
L2283:
xor t4, x19, a6
L2284:
sltz x25, s7
L2285:
lbu a4, -2048(a5)
L2286:
bgt s2, x29, L2518
L2287:
jalr s1, -2048(t2)
L2288:
jal x0, L2410
L2289:
andi t2, a0, -1546
L2290:
slli s3, gp, 31
L2291:
lhu x18, 0(x24)
L2292:
sw x13, -1(a7)
L2293:
lw x23, L2573
L2294:
sb x10, L2558, a7
L2295:
lw s4, 0(x2)
L2296:
and a7, x21, zero
L2297:
not t6, x27
L2298:
srl zero, a5, x19
L2299:
sltiu x9, s2, -1973
L2300:
slt a3, x6, x6
L2301:
srai t5, zero, 22
L2302:
sltz x18, x9
L2303:
lbu s9, L2290
L2304:
sltiu x9, s1, -1
L2305:
seqz sp, t1
L2306:
srli a1, s1, 20
L2307:
auipc t1, 1048575
L2308:
xori t5, s8, 2047
L2309:
slt t5, t5, x8
L2310:
lw s10, L2556
L2311:
auipc x7, 0
L2312:
auipc s10, 863939
L2313:
snez x28, x14
L2314:
bge s4, s0, L2309
L2315:
lui s5, 474386
L2316:
bgez x21, L2186
L2317:
ori s6, a1, 1
L2318:
sltiu t5, s9, -1
L2319:
j L2091
L2320:
addi x1, x21, 0
L2321:
sll s5, t4, a4
L2322:
lhu t4, 2047(sp)
L2323:
ble a2, t4, L2257
L2324:
addi s5, x21, -1
L2325:
bgtz gp, L2608
L2326:
mv x9, gp
L2327:
la x5, L2525
L2328:
lui a4, 301514
L2329:
bgtu a0, s7, L2623
L2330:
sb s5, -2048(tp)
L2331:
sltu s11, s11, s5
L2332:
mv a7, x16
L2333:
jr t4
L2334:
lui s8, 893485
L2335:
lh x6, 1968(a6)
L2336:
lui s7, 1048575
L2337:
beqz x17, L2117
L2338:
jr x1
L2339:
lb t3, 223(t4)
L2340:
beqz t4, L2201
L2341:
srli s11, tp, 30
L2342:
lw a3, -2048(tp)
L2343:
andi gp, a0, -781
L2344:
j L2476
L2345:
andi t4, a2, 961
L2346:
sw tp, 0(gp)
L2347:
lui x3, 1048575
L2348:
srai s8, a7, 4
L2349:
lui x19, 0
L2350:
sw x3, L2593, x4
L2351:
ori x20, x23, -1
L2352:
lbu t2, -1(a0)
L2353:
sw x10, L2422, x12
L2354:
lui t3, 32758
L2355:
not s1, x11
L2356:
sll a3, x24, t4
L2357:
lw gp, 1245(s1)
L2358:
jal L2607
L2359:
j L2352
L2360:
sb x15, L2199, tp
L2361:
sh t1, 1(a2)
L2362:
not a2, t4
L2363:
la x20, L2500
L2364:
slli t6, x16, 28
L2365:
sll tp, s2, s11
L2366:
sltu x2, x22, x30
L2367:
auipc tp, 0
L2368:
xori x9, x23, -2048
L2369:
bltu t4, s10, L2447
L2370:
bnez s3, L2179
L2371:
jalr x12, ra
L2372:
sb x21, 1(s3)
L2373:
ori a0, s9, 879
L2374:
andi s1, s4, 2047
L2375:
auipc s6, 1048575
L2376:
jalr s5, x30, -1
L2377:
jr x18
L2378:
andi t2, t0, 1
L2379:
srai x18, x8, 3
L2380:
jalr a0, a2, -1
L2381:
lh x7, 0(x20)
L2382:
lui s2, 0
L2383:
srli zero, gp, 6
L2384:
sb x25, 0(s5)
L2385:
lb x26, -2048(gp)
L2386:
auipc s1, 0
L2387:
sltz s7, a0
L2388:
beqz s2, L2535
L2389:
lh t5, -2048(a7)
L2390:
bge s3, s5, L2319
L2391:
sltiu t0, x28, -1343
L2392:
sltiu t6, gp, -761
L2393:
j L2338
L2394:
jr x31
L2395:
la x24, L2318
L2396:
lb t5, 2047(x19)
L2397:
or s11, s5, x2
L2398:
srli t4, s5, 3
L2399:
lh x22, -2048(x24)
L2400:
lh t2, L2430
L2401:
bgtz t0, L2648
L2402:
sh x24, 0(s9)
L2403:
lb a5, 543(s8)
L2404:
sb s8, 2047(tp)
L2405:
jal t6, L2445
L2406:
sw ra, -1026(x5)
L2407:
sltz t1, gp
L2408:
la tp, L2431
L2409:
lui x18, 147332
L2410:
snez a5, a6
L2411:
bgtz zero, L2254
L2412:
sw x25, -2048(a0)
L2413:
lui a1, 1048575
L2414:
sw t1, 0(t0)
L2415:
blez s2, L2121
L2416:
jal x3, L2468
L2417:
sll x23, s1, s5
L2418:
lb s7, -2048(zero)
L2419:
sh zero, 1(x26)
L2420:
jal L2367
L2421:
j L2701
L2422:
bgtz t1, L2379
L2423:
auipc x24, 0
L2424:
tail L2702
L2425:
add zero, x28, t5
L2426:
sw a1, 0(x2)
L2427:
srli ra, s8, 27
L2428:
bnez tp, L2417
L2429:
sw t5, -2048(gp)
L2430:
bltz a0, L2421
L2431:
sb a7, 2047(t1)
L2432:
bgtz t6, L2711
L2433:
tail L2505
L2434:
sra a6, s7, s1
L2435:
auipc x13, 1048575
L2436:
beqz s9, L2507
L2437:
snez s8, t3
L2438:
slti x21, a0, 2047
L2439:
sltz t3, x31
L2440:
beqz t0, L2378
L2441:
sb t3, -2048(x15)
L2442:
sw s4, L2639, s4
L2443:
beq x2, a7, L2298
L2444:
slt x22, a2, x13
L2445:
jal L2211
L2446:
jr 1(s5)
L2447:
tail L2239
L2448:
or t1, s6, t5
L2449:
andi a1, tp, 0
L2450:
bgeu s10, zero, L2340
L2451:
beq x22, x29, L2616
L2452:
lbu s9, 2047(s11)
L2453:
ori a3, x23, -2048
L2454:
sb tp, 240(a2)
L2455:
tail L2624
L2456:
auipc a6, 1048575
L2457:
jr s9
L2458:
srli t5, t3, 2
L2459:
srli x5, s8, 10
L2460:
bgez s10, L2472
L2461:
jalr t2, 1(x31)
L2462:
jalr t3, t2, 1
L2463:
j L2420
L2464:
jalr s4, x30
L2465:
slli a6, ra, 31
L2466:
bltu x22, a1, L2650
L2467:
auipc x27, 0
L2468:
srli s7, s3, 11
L2469:
xori a7, s7, -1
L2470:
slti s3, t0, 0
L2471:
lh x15, L2585
L2472:
sb a1, -1280(x4)
L2473:
sb s3, L2710, s0
L2474:
sw s10, -2048(t2)
L2475:
mv a6, t3
L2476:
bgt s2, s8, L2427
L2477:
tail L2478
L2478:
srl x17, zero, s2
L2479:
jr 1(x20)
L2480:
lb s5, 466(sp)
L2481:
slli a1, x4, 28
L2482:
j L2589
L2483:
lh s7, -1502(s2)
L2484:
bgez a1, L2737
L2485:
xori x22, s5, 1
L2486:
slt a3, x23, a4
L2487:
srai s10, x10, 6
L2488:
lbu ra, 1(gp)
L2489:
snez a2, zero
L2490:
xori t2, s0, 1
L2491:
lbu x12, L2277
L2492:
bleu s3, x13, L2731
L2493:
lhu s6, -2048(x13)
L2494:
sh x30, 0(t2)
L2495:
srai a5, t0, 25
L2496:
lbu x0, 2047(a2)
L2497:
srai a5, t3, 13
L2498:
or a0, ra, a3
L2499:
srai t2, s5, 23
L2500:
lui s9, 0
L2501:
sgtz zero, t1
L2502:
mv a7, a3
L2503:
ble t0, s3, L2708
L2504:
neg s1, x29
L2505:
tail L2321
L2506:
j L2541
L2507:
sltiu s2, a2, 559
L2508:
tail L2606
L2509:
snez t3, s11
L2510:
sltiu x9, a5, 0
L2511:
lw s11, L2800
L2512:
neg sp, x28
L2513:
slt s10, s6, s5
L2514:
bgez x10, L2779
L2515:
beq x0, s2, L2367
L2516:
jr s11
L2517:
sub ra, x22, s4
L2518:
lui x27, 1048575
L2519:
sh gp, L2701, s11
L2520:
la s4, L2684
L2521:
jal a1, L2784
L2522:
auipc x27, 421781
L2523:
lhu a2, 2047(x27)
L2524:
j L2688
L2525:
bleu tp, x0, L2599
L2526:
jal L2422
L2527:
jr 0(t2)
L2528:
la x8, L2551
L2529:
sgtz s8, t1
L2530:
sll x22, s2, tp
L2531:
jr 2047(ra)
L2532:
bnez x25, L2312
L2533:
lh t1, 1(t2)
L2534:
jalr 1(x11)
L2535:
sw gp, -1(x31)
L2536:
sgtz s4, a7
L2537:
and s8, s2, s8
L2538:
sh x14, L2564, s3
L2539:
jal L2429
L2540:
bgez s8, L2328
L2541:
bgez sp, L2489
L2542:
blez a2, L2595
L2543:
slli s3, s2, 12
L2544:
jalr a1, t1
L2545:
beqz x8, L2739
L2546:
jal s6, L2442
L2547:
lh x20, L2447
L2548:
sra t6, sp, s1
L2549:
bgeu x23, t6, L2704
L2550:
bne a0, x0, L2763
L2551:
jr x3
L2552:
sh x24, 0(x16)
L2553:
slt t5, a5, s2
L2554:
sra x10, x27, s8
L2555:
jr -218(s10)
L2556:
sh s5, 2047(a0)
L2557:
bgtz t3, L2576
L2558:
sltu x15, s0, s10
L2559:
slli s4, s0, 28
L2560:
slt t3, a4, t4
L2561:
bltz x17, L2274
L2562:
jalr x2, a3
L2563:
jalr t5, s6, 0
L2564:
jal L2469
L2565:
lb x18, 1(s8)
L2566:
bgt s2, a3, L2601
L2567:
srai x5, t4, 25
L2568:
snez a3, t5
L2569:
sltu x2, t0, x27
L2570:
call L2861
L2571:
lb zero, L2330
L2572:
slli x30, x12, 13
L2573:
srai x9, t0, 29
L2574:
jr t6
L2575:
sll t6, t3, x12
L2576:
call L2599
L2577:
jalr a0, -1551(x26)
L2578:
lh sp, L2424
L2579:
sltz a2, s1
L2580:
neg s8, t0
L2581:
jal gp, L2491
L2582:
sra t3, zero, t0
L2583:
sw s1, 0(x8)
L2584:
srai a1, x28, 26
L2585:
sltu s1, zero, a2
L2586:
la t5, L2537
L2587:
lbu x12, 2047(ra)
L2588:
jalr a4, a2, -1285
L2589:
srli s6, x20, 8
L2590:
srli t2, x23, 28
L2591:
bleu x5, s6, L2720
L2592:
bltu x26, t4, L2295
L2593:
neg x25, s1
L2594:
jr 0(t4)
L2595:
sw s8, 0(x23)
L2596:
slti s6, x23, 326
L2597:
sgtz s9, x7
L2598:
sgtz x11, sp
L2599:
lui a2, 0
L2600:
not s9, t4
L2601:
jalr s0
L2602:
xori tp, a1, 2046
L2603:
slti s6, s5, 1
L2604:
lh a5, -88(x6)
L2605:
slli sp, a7, 7
L2606:
slt t0, x15, x24
L2607:
call L2378
L2608:
not a2, a4
L2609:
srli s0, s4, 12
L2610:
auipc s8, 436952
L2611:
lui tp, 959142
L2612:
addi a0, s4, 0
L2613:
sltz a0, x8
L2614:
auipc s8, 676973
L2615:
sra t4, x26, s10
L2616:
call L2715
L2617:
auipc s0, 475262
L2618:
sw t6, 1(x28)
L2619:
bgez x27, L2631
L2620:
jr 0(t2)
L2621:
bleu tp, x18, L2603
L2622:
srai x3, a7, 15
L2623:
tail L2397
L2624:
jalr x9
L2625:
j L2572
L2626:
neg zero, t1
L2627:
sb s10, -1(x28)
L2628:
sw a4, L2782, a2
L2629:
la s7, L2558
L2630:
lw s10, L2658
L2631:
auipc s0, 1048575
L2632:
beqz tp, L2783
L2633:
beq x8, x9, L2852
L2634:
not x25, x21
L2635:
ori a5, t6, -1
L2636:
sh a0, -1(a0)
L2637:
andi s4, x7, 2047
L2638:
srai a2, zero, 20
L2639:
sb x2, 2047(tp)
L2640:
lb x21, L2604
L2641:
bge x15, s1, L2361
L2642:
lbu s10, 1(s11)
L2643:
sra s8, t3, a6
L2644:
srli s2, x6, 21
L2645:
and x6, x29, t0
L2646:
sw a3, 1776(t0)
L2647:
bne x4, a6, L2533
L2648:
lw s1, L2570
L2649:
lui t4, 0
L2650:
auipc t2, 0
L2651:
xori x31, s1, 2047
L2652:
seqz zero, a0
L2653:
bltu a6, t3, L2887
L2654:
sltu x10, t4, s5
L2655:
sw s9, L2463, t5
L2656:
xori x20, a6, 0
L2657:
sll t2, x12, s9
L2658:
bne sp, s0, L2502
L2659:
bge x23, a4, L2544
L2660:
xori x14, t0, 0
L2661:
bnez s1, L2638
L2662:
srai s4, x13, 24
L2663:
bgt s7, x6, L2822
L2664:
lbu x2, 1(s10)
L2665:
lbu x24, 1546(sp)
L2666:
srai sp, t3, 19
L2667:
lw x28, 0(s5)
L2668:
sw tp, -2048(x6)
L2669:
call L2732
L2670:
sb x1, 2047(a7)
L2671:
or t5, x23, ra
L2672:
add a5, s4, x30
L2673:
bgez s0, L2767
L2674:
srai t1, s9, 23
L2675:
and a4, s0, s5
L2676:
srli s0, s8, 15
L2677:
jal L2903
L2678:
sra zero, x27, s7
L2679:
andi x28, s4, -2048
L2680:
jalr s0, x8, 0
L2681:
sw s11, -1877(s9)
L2682:
lb t6, L2875
L2683:
add s2, zero, s8
L2684:
andi x19, x29, 2047
L2685:
lw gp, -2048(ra)
L2686:
bgt t2, x17, L2662
L2687:
srli x14, a6, 13
L2688:
slti ra, t4, -2048
L2689:
jr a6
L2690:
call L2677
L2691:
ori a4, t2, -2048
L2692:
sra s0, x5, a2
L2693:
sh x17, -2048(s11)
L2694:
ori x31, a3, 0
L2695:
sra t4, a0, x25
L2696:
ori a6, x16, 1
L2697:
call L2496
L2698:
slti a7, gp, -2048
L2699:
slli s7, s5, 18
L2700:
jalr 0(s3)
L2701:
lui s11, 900316
L2702:
lhu x21, L2682
L2703:
and t1, t5, x0
L2704:
jal L2917
L2705:
auipc x4, 0
L2706:
mv s2, s2
L2707:
sw t2, -463(s9)
L2708:
jal L2434
L2709:
xori x29, s6, 0
L2710:
jalr s11, t1
L2711:
sll t5, t2, ra
L2712:
jalr a3
L2713:
tail L2938
L2714:
lw t4, L2999
L2715:
jal L2756
L2716:
andi s1, s2, -1
L2717:
jalr a6
L2718:
sh sp, -2048(s7)
L2719:
lui a2, 176085
L2720:
jalr s10, x9
L2721:
tail L2605
L2722:
ori s4, s6, 1
L2723:
srli a4, x8, 27
L2724:
addi a4, t4, 1
L2725:
and a1, s0, a2
L2726:
srai x10, x27, 31
L2727:
sra s5, t6, zero
L2728:
snez x21, sp
L2729:
and x8, s1, ra
L2730:
bne x6, x17, L2871
L2731:
lbu x11, 0(ra)
L2732:
add x11, x10, t0
L2733:
bgtz s6, L2565
L2734:
sra t0, s6, a7
L2735:
slt x18, t0, x3
L2736:
snez s5, ra
L2737:
slli x27, x2, 6
L2738:
lh s0, 2047(s1)
L2739:
jalr zero
L2740:
ble a5, x9, L2445
L2741:
sw t2, 2047(zero)
L2742:
sltiu t4, s10, -1
L2743:
bgez t4, L2649
L2744:
jalr t2
L2745:
blez x26, L2616
L2746:
beqz ra, L2515
L2747:
not x19, a7
L2748:
srl t3, s5, s2
L2749:
slti x10, x26, 1947
L2750:
neg a5, x21
L2751:
sgtz s6, x30
L2752:
tail L2802
L2753:
lui x5, 958667
L2754:
add x6, x3, x29
L2755:
bgtz s8, L2853
L2756:
sb t5, -2048(x1)
L2757:
sgtz s3, s1
L2758:
sgtz x2, a3
L2759:
bgeu a4, s4, L2747
L2760:
jal L2999
L2761:
srl a7, a4, t6
L2762:
bne x29, s7, L2516
L2763:
srli a6, s9, 7
L2764:
beqz s1, L2999
L2765:
lw x0, -1(x18)
L2766:
blez t6, L2877
L2767:
la x21, L2911
L2768:
beqz s5, L2546
L2769:
seqz s9, s5
L2770:
slti a6, s1, 1
L2771:
slt t0, zero, ra
L2772:
jalr 0(x6)
L2773:
bge x7, t5, L2933
L2774:
slli x11, x12, 22
L2775:
bleu s4, tp, L2756
L2776:
bge x22, s4, L2570
L2777:
slli a1, s9, 11
L2778:
call L2892
L2779:
jal x21, L2620
L2780:
slti s0, a6, -2048
L2781:
sb t3, -663(s9)
L2782:
snez s11, x16
L2783:
la gp, L2999
L2784:
lui x5, 1048575
L2785:
srli x13, t1, 29
L2786:
srli x23, s4, 12
L2787:
bgez s4, L2615
L2788:
beqz a5, L2853
L2789:
jr 1(s10)
L2790:
srli x2, a2, 13
L2791:
bgtu x10, s2, L2502
L2792:
sh tp, -1(x19)
L2793:
lw a6, -2048(a0)
L2794:
j L2848
L2795:
lb x22, -2048(x20)
L2796:
jal tp, L2822
L2797:
sub x23, a1, s5
L2798:
lhu x4, 2047(x20)
L2799:
bge t5, s7, L2742
L2800:
lh a6, 2047(x16)
L2801:
bne x16, s0, L2999
L2802:
xor s11, a4, x11
L2803:
la x6, L2675
L2804:
srli x15, a7, 29
L2805:
sh a2, -1(t4)
L2806:
bltz s1, L2624
L2807:
slti x0, a7, -2048
L2808:
jal s11, L2827
L2809:
lbu a0, 0(x30)
L2810:
addi s9, s10, -1
L2811:
call L2879
L2812:
tail L2983
L2813:
sw x19, 2047(s3)
L2814:
sh tp, 0(x15)
L2815:
sltiu tp, s10, -2048
L2816:
sh x10, 0(x27)
L2817:
jal s6, L2999
L2818:
bge a4, x2, L2921
L2819:
lw s10, 2047(x30)
L2820:
bgeu t0, x28, L2999
L2821:
lw a0, 0(x3)
L2822:
slt x0, s8, t1
L2823:
blez x21, L2603
L2824:
addi s4, ra, -1
L2825:
addi x26, s3, 2047
L2826:
bgt t6, tp, L2999
L2827:
blez ra, L2999
L2828:
snez s11, zero
L2829:
lui x24, 1048575
L2830:
jal s2, L2984
L2831:
sh s7, 1(x21)
L2832:
jalr x28
L2833:
seqz ra, a6
L2834:
mv t3, x22
L2835:
sh tp, 2047(x29)
L2836:
lh x28, -2048(a3)
L2837:
sll x1, s11, x28
L2838:
blt x8, s3, L2599
L2839:
blez s10, L2551
L2840:
lh zero, 1(x1)
L2841:
auipc t0, 0
L2842:
neg s3, s8
L2843:
lbu a6, 0(a6)
L2844:
lhu x31, 1095(a7)
L2845:
sgtz zero, x24
L2846:
addi s11, x17, 1069
L2847:
slli t4, s2, 23
L2848:
la x10, L2999
L2849:
bgez t6, L2808
L2850:
lui a7, 1048575
L2851:
slti t2, s10, 0
L2852:
slli x21, s5, 1
L2853:
sw x7, 2047(t3)
L2854:
jal x18, L2899
L2855:
bgeu a5, x12, L2784
L2856:
sb a6, 0(s4)
L2857:
j L2999
L2858:
call L2958
L2859:
slti s8, t5, -1633
L2860:
jalr 1746(a3)
L2861:
jr -2048(x6)
L2862:
jalr x21, 200(x10)
L2863:
sgtz x22, t0
L2864:
call L2999
L2865:
lb t1, L2999
L2866:
not x12, x4
L2867:
jalr zero, gp
L2868:
bltu s1, x13, L2810
L2869:
lhu t6, L2667
L2870:
lh s8, -1527(a0)
L2871:
bnez s8, L2647
L2872:
andi x30, s9, 0
L2873:
sh s2, -1(x28)
L2874:
jalr a6
L2875:
lhu x26, 0(s3)
L2876:
and a5, t5, t6
L2877:
lhu x1, 1051(a6)
L2878:
lhu s7, -1(a6)
L2879:
sltu a5, a3, s11
L2880:
sub x20, x21, x16
L2881:
snez a4, t0
L2882:
slli t6, a2, 19
L2883:
sltiu a5, zero, -2048
L2884:
sltu a3, a7, a6
L2885:
sltz a3, s9
L2886:
bgez a2, L2813
L2887:
lh x8, 197(x28)
L2888:
lui s8, 1048575
L2889:
sw ra, L2999, gp
L2890:
sw s0, 0(s11)
L2891:
sb t4, L2652, a6
L2892:
seqz a1, x1
L2893:
bnez s0, L2999
L2894:
lw s3, -2048(x18)
L2895:
sb s5, -300(a5)
L2896:
lb s5, 1(t5)
L2897:
sw x20, L2692, tp
L2898:
not x11, a4
L2899:
la a3, L2999
L2900:
jal L2999
L2901:
seqz a6, t2
L2902:
seqz x19, x14
L2903:
j L2999
L2904:
sw a2, 0(sp)
L2905:
jalr gp, t0
L2906:
la t4, L2663
L2907:
neg a1, s10
L2908:
xori x7, x23, 2047
L2909:
slti x14, a1, -2048
L2910:
or a5, a4, t1
L2911:
jr -1(a1)
L2912:
sw a5, L2999, s0
L2913:
beqz s10, L2725
L2914:
blez x29, L2982
L2915:
lw a5, -2048(x21)
L2916:
not s9, zero
L2917:
jalr t4, a7
L2918:
slli t3, t5, 12
L2919:
or t1, s10, t5
L2920:
sb x2, 0(s7)
L2921:
jal L2725
L2922:
srl s0, zero, t2
L2923:
xori x1, tp, 2047
L2924:
sll s6, t3, t5
L2925:
sgtz s8, s0
L2926:
bne s0, x9, L2659
L2927:
lhu t5, 0(s9)
L2928:
lb t3, 1(s3)
L2929:
lhu t6, -2048(t4)
L2930:
sh a5, 2047(a7)
L2931:
sw s5, -2048(s1)
L2932:
bleu s7, s2, L2706
L2933:
srl s10, s1, zero
L2934:
sb sp, 2047(s4)
L2935:
bgtz x3, L2999
L2936:
sgtz zero, a1
L2937:
lw sp, L2999
L2938:
srl s0, a5, a7
L2939:
slti x10, s10, -2048
L2940:
bnez s2, L2691
L2941:
snez x25, s5
L2942:
sb t1, 2047(t6)
L2943:
lb a4, -2048(t3)
L2944:
andi x31, x28, 1
L2945:
sh s9, 0(t0)
L2946:
sb s6, 2047(a6)
L2947:
jalr tp
L2948:
lbu gp, L2852
L2949:
jalr t5, -1(x25)
L2950:
sltiu s0, tp, 1
L2951:
bgtu t6, x30, L2999
L2952:
lbu s10, -1(a6)
L2953:
lui s7, 1048575
L2954:
bnez t0, L2999
L2955:
srli t2, a1, 13
L2956:
call L2705
L2957:
jalr t5, 0(a3)
L2958:
srli s8, x30, 27
L2959:
blez gp, L2997
L2960:
blez s7, L2768
L2961:
srli zero, x14, 13
L2962:
neg t2, s2
L2963:
blt a4, x16, L2999
L2964:
bgt s7, t5, L2735
L2965:
srl a4, gp, s4
L2966:
addi x3, s9, -1019
L2967:
bgeu a1, s2, L2999
L2968:
xori s10, x1, -444
L2969:
lb t5, 2047(s7)
L2970:
la x0, L2975
L2971:
lbu t4, 0(t5)
L2972:
not s0, a7
L2973:
sub a4, t2, x4
L2974:
seqz x24, s8
L2975:
lbu ra, -2048(t2)
L2976:
bgtu x15, gp, L2852
L2977:
sltu x1, a5, x19
L2978:
sw s5, 1(s6)
L2979:
lui gp, 1048575
L2980:
jalr -2048(s6)
L2981:
and s7, s9, gp
L2982:
jalr a3, 0(a1)
L2983:
jr s10
L2984:
lhu s8, -2048(s0)
L2985:
lbu x28, L2908
L2986:
andi t1, x13, -2048
L2987:
or t0, s2, x15
L2988:
bgtu s5, s3, L2706
L2989:
bltu s0, s1, L2974
L2990:
j L2999
L2991:
jr -2048(s5)
L2992:
lw t6, -1(x4)
L2993:
lui x20, 0
L2994:
andi x27, s11, -1
L2995:
beqz t1, L2999
L2996:
sltiu x12, a3, 0
L2997:
bgtz t2, L2999
L2998:
mv a7, s4
L2999:
jalr -2048(t1)
