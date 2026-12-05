#!/usr/bin/env bash
# Compila os programas de medicao para RV32IM e gera, em src/test/resources/bench:
#   <nome>.hex       uma palavra de 32 bits em hexadecimal por linha (codigo e dados
#                    inicializados; .bss fica de fora e a memoria comeca zerada)
#   <nome>.expected  checksum esperado, calculado executando o MESMO C no host
# Requer riscv64-unknown-elf-gcc (apt install gcc-riscv64-unknown-elf) e gcc.
set -euo pipefail
cd "$(dirname "$0")"
OUT=../src/test/resources/bench
mkdir -p "$OUT" build
CC=riscv64-unknown-elf-gcc
CFLAGS="-march=rv32im_zicsr -mabi=ilp32 -O2 -ffreestanding -fno-builtin -fno-pic -mno-relax \
 -fno-stack-protector -fno-tree-loop-distribute-patterns -nostdlib -nostartfiles -static -Wall -Wextra"
for src in matmul quicksort crc32 listwalk fir matmul32 quicksort2048; do
  $CC $CFLAGS -Wl,-T,link.ld -Wl,-Map,build/$src.map -o build/$src.elf crt0.S $src.c
  riscv64-unknown-elf-objdump -d build/$src.elf > build/$src.dis
  if grep -qE '\s(div|divu|rem|remu|ecall|ebreak|fence|fence\.i|mulh|mulhu|mulhsu)\s' build/$src.dis; then
    echo "ERRO: $src usa instrucao nao suportada pelo pipeline"; grep -nE '\s(div|divu|rem|remu|ecall|ebreak|fence|mulh|mulhu|mulhsu)\s' build/$src.dis | head; exit 1
  fi
  riscv64-unknown-elf-objcopy -O binary build/$src.elf build/$src.bin
  python3 - "$src" <<'PY'
import sys,struct
n=sys.argv[1]; b=open(f"build/{n}.bin","rb").read()
b+=b"\0"*((-len(b))%4)
open(f"../src/test/resources/bench/{n}.hex","w").write("".join(f"{w:08x}\n" for w in struct.unpack("<%dI"%(len(b)//4),b)))
PY
  gcc -O2 -DHOST -o build/$src.host $src.c
  ./build/$src.host > "$OUT/$src.expected"
  echo "$src: $(wc -l < $OUT/$src.hex) palavras, esperado $(cat $OUT/$src.expected)"
done
