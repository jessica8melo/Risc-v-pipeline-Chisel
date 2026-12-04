/* Percurso de lista encadeada de 256 nos de 16 bytes (4 KiB), em ordem
 * pseudoaleatoria (i -> 37 i + 11 mod 256, ciclo completo), oito vezes. */
#include "common.h"
#define NN 256
struct node { u32 next, val, pad0, pad1; };
static struct node nodes[NN];
u32 run(void) {
  u32 s = 5;
  for (u32 i = 0; i < NN; i++) { nodes[i].next = (i * 37u + 11u) & (NN - 1); nodes[i].val = lcg(&s) & 0xffffu; }
  u32 idx = 0, sum = 0;
  for (int pass = 0; pass < 8; pass++)
    for (int step = 0; step < NN; step++) { sum += nodes[idx].val; idx = nodes[idx].next; }
  return sum ^ idx;
}
