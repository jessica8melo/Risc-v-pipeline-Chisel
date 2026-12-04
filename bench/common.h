/* Utilidades comuns dos programas de medicao. Sem libc e sem divisao: o
 * pipeline implementa RV32IM sem DIV/REM. Cada programa expoe `run()`, que
 * devolve um checksum; o crt0 o deixa em a0 e le mcycle/minstret ao final. */
typedef unsigned int u32;
typedef unsigned char u8;

static inline u32 lcg(u32 *s) {
  *s = *s * 1664525u + 1013904223u;
  return *s;
}

u32 run(void);

#ifdef HOST
#include <stdio.h>
int main(void) {
  printf("%08x\n", run());
  return 0;
}
#else
u32 main(void) { return run(); }
#endif
