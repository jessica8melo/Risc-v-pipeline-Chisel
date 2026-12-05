# Programas de medicao das caches

Programas C compilados para RV32IM (sem DIV/REM, MULH*, ECALL, FENCE) e executados no
`Pipeline3` por `CacheBenchTest`. Cada um roda duas vezes (aquecimento + medicao); o
checksum e comparado com o do mesmo C executado no host.

    ./bench/build.sh      # requer riscv64-unknown-elf-gcc; regenera src/test/resources/bench/*.hex e *.expected
    sbt "testOnly riscv.cache.CacheBench*"                     # perfil ci: listwalk e fir, geometria padrao
    SWEEP_PROFILE=tese sbt "testOnly riscv.cache.CacheBench*"  # 5 programas (em paralelo) x 13 geometrias -> target/cache-bench-tese-<programa>.csv
    python3 scripts/plot_bench.py
