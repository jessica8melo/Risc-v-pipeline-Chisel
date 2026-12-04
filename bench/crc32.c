/* CRC-32 com tabela (1 KiB) sobre um buffer de 4 KiB: acesso sequencial ao
 * buffer e aleatorio a tabela. */
#include "common.h"
#define NB 4096
static u32 table[256];
static u8 buf[NB];
u32 run(void) {
  for (u32 i = 0; i < 256; i++) {
    u32 c = i;
    for (int k = 0; k < 8; k++) c = (c & 1u) ? (c >> 1) ^ 0xEDB88320u : (c >> 1);
    table[i] = c;
  }
  u32 s = 3;
  for (int i = 0; i < NB; i++) buf[i] = (u8)(lcg(&s) >> 16);
  u32 crc = 0xFFFFFFFFu;
  for (int i = 0; i < NB; i++) crc = table[(crc ^ buf[i]) & 0xffu] ^ (crc >> 8);
  return ~crc;
}
