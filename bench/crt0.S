/* Inicializacao minima e protocolo de medicao.
 *
 * O programa roda DUAS vezes: a primeira aquece as caches (misses compulsorios),
 * a segunda e a execucao "quente". Entre elas e ao final, o crt0 emite um
 * marcador que o teste reconhece no writeback:
 *     lui t6, 0xCAFE1 (meio) ou 0xCAFE2 (fim)    -> x31
 *     csrr t5, minstret                          -> x30 (instrucoes retiradas)
 *     mv   t4, a0                                -> x29 (checksum do programa)
 * O teste tira um retrato dos contadores das caches em cada marcador; a fase
 * quente e a diferenca entre o fim e o meio. Nenhuma instrucao especial
 * (ecall, fence) e usada. */
    .section .text.init,"ax"
    .globl _start
_start:
    la   sp, _stack_top
    call main
    lui  t6, 0xCAFE1
    csrr t5, minstret
    mv   t4, a0
    call main
    lui  t6, 0xCAFE2
    csrr t5, minstret
    mv   t4, a0
1:  j    1b
