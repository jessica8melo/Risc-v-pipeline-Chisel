#!/usr/bin/env python3
"""Figura 4.2 da monografia: taxa de acerto em funcao da capacidade da cache.

Le o CSV da varredura (eixo "capacidade") e grava monografia/img/figura_4_2.png no
mesmo estilo da figura atual. Fluxo:

  SWEEP_PROFILE=tese sbt "testOnly riscv.cache.CacheGeometryTest"   # gera o CSV
  python3 scripts/plot_figura_4_2.py                                 # gera a figura

Uso: plot_figura_4_2.py [CSV] [PNG]
  CSV padrao: target/cache-sweep-tese.csv
  PNG padrao: monografia/img/figura_4_2.png
Requer matplotlib. Nao inventa dados: sem CSV, para com uma mensagem.
"""
import csv
import sys
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402

NAVY, RED = "#1F3A5F", "#B03A2E"
ADOPTED_KIB = 8  # configuracao adotada no projeto


def main():
    src = Path(sys.argv[1] if len(sys.argv) > 1 else "target/cache-sweep-tese.csv")
    dst = Path(sys.argv[2] if len(sys.argv) > 2 else "monografia/img/figura_4_2.png")
    if not src.exists():
        sys.exit(f"erro: {src} nao existe. Rode: SWEEP_PROFILE=tese sbt \"testOnly riscv.cache.CacheGeometryTest\"")
    rows = [r for r in csv.DictReader(src.open(encoding="utf-8")) if r["eixo"] == "capacidade"]
    if len(rows) < 2:
        sys.exit("erro: o CSV nao tem pontos do eixo 'capacidade'.")
    rows.sort(key=lambda r: int(r["capacidade_bytes"]))
    kib = [int(r["capacidade_bytes"]) // 1024 for r in rows]
    # Taxa = hits / (hits + misses). Nao usa a coluna taxa_acerto: CSVs gerados
    # em maquinas pt-BR trazem "0,5180" (virgula decimal) e quebram as colunas.
    rate = [100 * int(r["hits"]) / (int(r["hits"]) + int(r["misses"])) for r in rows]
    xs = list(range(len(rows)))  # eixo categorico: capacidades igualmente espacadas

    plt.rcParams.update({"font.size": 11, "axes.spines.top": False, "axes.spines.right": False})
    fig, ax = plt.subplots(figsize=(6.6, 4.5))
    ax.plot(xs, rate, color=NAVY, marker="o", markersize=7, linewidth=2)
    ax.yaxis.grid(True, linestyle=":", color="0.7")
    ax.set_axisbelow(True)

    if ADOPTED_KIB in kib:
        i = kib.index(ADOPTED_KIB)
        ax.plot([xs[i]], [rate[i]], marker="o", markersize=15, markerfacecolor="none",
                markeredgecolor=RED, markeredgewidth=2, linestyle="none")
        ax.annotate(f"{ADOPTED_KIB} KiB — configuração adotada", xy=(xs[i], rate[i]),
                    xytext=(xs[i] - 2.35, min(rate[i] + 10, 99)), color=RED, fontsize=10.5,
                    arrowprops=dict(arrowstyle="->", color=RED, lw=1.3, shrinkA=2, shrinkB=9))

    ax.set_xticks(xs)
    ax.set_xticklabels([f"{k} KiB" for k in kib])
    ax.set_xlabel("Capacidade da cache")
    ax.set_ylabel("Taxa de acerto (%)")
    lo = int(min(rate) // 5 * 5) - 5
    hi = min(100, int(max(rate) // 5 * 5) + 10)
    ax.set_ylim(lo, hi)
    ax.set_yticks(range(lo + 5 if lo % 5 else lo, hi + 1, 5))
    ax.set_xlim(-0.35, len(xs) - 0.65)
    fig.tight_layout()
    dst.parent.mkdir(parents=True, exist_ok=True)
    fig.savefig(dst, dpi=300)
    print(f"gravado {dst}")
    for k, r in zip(kib, rate):
        print(f"  {k:2d} KiB: {r:.1f}%".replace(".", ","))


if __name__ == "__main__":
    main()
