/* Quicksort recursivo de 384 inteiros (1,5 KiB), com pilha de chamadas. */
#include "common.h"
#define NQ 384
static u32 arr[NQ];
static void qs(int lo, int hi) {
  while (lo < hi) {
    u32 p = arr[(lo + hi) >> 1];
    int i = lo, j = hi;
    while (i <= j) {
      while (arr[i] < p) i++;
      while (arr[j] > p) j--;
      if (i <= j) { u32 t = arr[i]; arr[i] = arr[j]; arr[j] = t; i++; j--; }
    }
    if (j - lo < hi - i) { qs(lo, j); lo = i; } else { qs(i, hi); hi = j; }
  }
}
u32 run(void) {
  u32 s = 7;
  for (int i = 0; i < NQ; i++) arr[i] = lcg(&s) >> 8;
  qs(0, NQ - 1);
  u32 ok = 1, sum = 0;
  for (int i = 0; i < NQ; i++) {
    if (i > 0 && arr[i - 1] > arr[i]) ok = 0;
    sum += arr[i] * (u32)(i + 1);
  }
  return sum ^ ok;
}
