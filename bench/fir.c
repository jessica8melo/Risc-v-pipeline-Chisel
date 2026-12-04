/* Filtro FIR de 8 coeficientes sobre 512 amostras: entrada de 2 KiB lida em
 * janela deslizante e saida de 2 KiB escrita em sequencia. */
#include "common.h"
#define NS 512
#define NT 8
static u32 in[NS + NT], out[NS], coef[NT];
u32 run(void) {
  u32 s = 11;
  for (int i = 0; i < NS + NT; i++) in[i] = lcg(&s) & 0xfff;
  for (int k = 0; k < NT; k++) coef[k] = 3u + (u32)k * 5u;
  for (int n = 0; n < NS; n++) {
    u32 acc = 0;
    for (int k = 0; k < NT; k++) acc += coef[k] * in[n + k];
    out[n] = acc >> 8;
  }
  u32 sum = 0;
  for (int n = 0; n < NS; n++) sum = sum * 33u + out[n];
  return sum;
}
