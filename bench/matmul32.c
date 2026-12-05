/* Multiplicacao de matrizes 32x32 de inteiros (C = A x B). A e B sao lidas por
 * linha e por coluna (passo de 64 bytes), C e escrita: 12 KiB de dados. */
#include "common.h"
#define N 32
static u32 A[N][N], B[N][N], C[N][N];
u32 run(void) {
  u32 s = 1;
  for (int i = 0; i < N; i++)
    for (int j = 0; j < N; j++) { A[i][j] = lcg(&s) & 0xff; B[i][j] = lcg(&s) & 0xff; }
  for (int i = 0; i < N; i++)
    for (int j = 0; j < N; j++) {
      u32 acc = 0;
      for (int k = 0; k < N; k++) acc += A[i][k] * B[k][j];
      C[i][j] = acc;
    }
  u32 sum = 0;
  for (int i = 0; i < N; i++)
    for (int j = 0; j < N; j++) sum = sum * 31u + C[i][j];
  return sum;
}
