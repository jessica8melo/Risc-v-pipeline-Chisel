#!/usr/bin/env python3
"""Figura da varredura com programas reais: taxa de acerto da D-cache (fase
quente) em funcao da capacidade, uma curva por programa.
Entrada: target/cache-bench-tese-<programa>.csv (SWEEP_PROFILE=tese). Saida: monografia/img/figura_4_2_programas.png"""
import csv, collections, matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import glob
rows = [r for f in sorted(glob.glob("target/cache-bench-tese-*.csv")) for r in csv.DictReader(open(f))]
def rate(r, p):
    h, m = int(r[p + "_acertos"]), int(r[p + "_faltas"])
    return 100.0 * h / (h + m) if h + m else 100.0
fig, axes = plt.subplots(1, 2, figsize=(10, 3.8), sharey=True)
for ax, p, t in ((axes[0], "d", "Cache de dados"), (axes[1], "i", "Cache de instruções")):
    cur = collections.defaultdict(list)
    for r in rows:
        if r["fase"] == "quente" and r["vias"] == "4" and r["linha"] == "16":
            cur[r["programa"]].append((int(r["capacidade"]) / 1024, rate(r, p)))
    for prog, pts in sorted(cur.items()):
        pts.sort(); ax.plot(*zip(*pts), marker="o", label=prog)
    ax.set_xscale("log", base=2); ax.set_title(t); ax.set_xlabel("Capacidade (KiB)"); ax.grid(alpha=.3)
axes[0].set_ylabel("Taxa de acerto (%)"); axes[1].legend(fontsize=8)
fig.tight_layout(); fig.savefig("monografia/img/figura_4_2_programas.png", dpi=200)