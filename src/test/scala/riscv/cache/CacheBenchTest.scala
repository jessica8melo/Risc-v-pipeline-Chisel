package riscv.cache

import chisel3._
import chiseltest._
import org.scalatest.flatspec.AnyFlatSpec
import riscv.pipeline.Pipeline3
import java.io.{File, PrintWriter}
import java.util.Locale
import scala.io.Source

/** Mede as caches executando PROGRAMAS REAIS (programas C em bench/, compilados
  * para RV32IM) no Pipeline3, em vez de um trace sintetico de enderecos.
  *
  * Protocolo (ver bench/crt0.S): cada programa roda duas vezes seguidas. O crt0
  * emite um marcador no writeback (x31 = 0xCAFE1000 no meio, 0xCAFE2000 no
  * fim), seguido de x30 = minstret e x29 = checksum. O teste tira um retrato
  * dos contadores iPerf/dPerf em cada marcador:
  *   - fase fria = retrato do meio (inclui os misses compulsorios);
  *   - fase quente = fim - meio (cache ja aquecida, o regime permanente).
  * O checksum das duas execucoes e comparado com o valor calculado no host
  * (`<nome>.expected`), de modo que a medicao so vale se o programa executou
  * corretamente atraves das caches.
  *
  * Perfil por SWEEP_PROFILE: `ci` (padrao) roda 2 programas na geometria
  * padrao; `tese` roda os 5 programas variando capacidade, associatividade e
  * linha; `tese2k` roda os 5 programas com 2 KiB variando associatividade e
  * politica. `grande` roda so os programas grandes (matmul32, 12 KiB;
  * quicksort2048, 8 KiB) com 4, 8 e 16 KiB; os demais perfis nao os executam.
  * Cada perfil grava target/cache-bench-<perfil>-<programa>.csv.
  */
object CacheBench {
  val Programs = Seq("matmul", "quicksort", "crc32", "listwalk", "fir")
  val Big = Set("matmul32", "quicksort2048")
  val MemoryWords = 8192 // 32 KiB, como em bench/link.ld
  val MarkMid = BigInt(0xcafe1000L)
  val MarkEnd = BigInt(0xcafe2000L)
  val Profile: String = sys.env.getOrElse("SWEEP_PROFILE", "ci")
  val Header =
    "programa,capacidade,vias,linha,politica,fase,instrucoes,ciclos," +
      "i_acertos,i_faltas,d_acertos,d_faltas,d_despejos,ciclos_falta"

  case class Snap(
      iHits: BigInt,
      iMisses: BigInt,
      dHits: BigInt,
      dMisses: BigInt,
      dWriteBacks: BigInt,
      missCycles: BigInt,
      instr: BigInt,
      cycle: Long,
      checksum: BigInt
  ) {
    def minus(o: Snap): Snap = Snap(
      iHits - o.iHits,
      iMisses - o.iMisses,
      dHits - o.dHits,
      dMisses - o.dMisses,
      dWriteBacks - o.dWriteBacks,
      missCycles - o.missCycles,
      instr - o.instr,
      cycle - o.cycle,
      checksum
    )
  }
  case class Result(cold: Snap, warm: Snap)

  def hex(name: String): Seq[Long] = {
    val src = Source.fromFile(s"src/test/resources/bench/$name.hex")
    try
      src
        .getLines()
        .map(_.trim)
        .filter(_.nonEmpty)
        .map(java.lang.Long.parseLong(_, 16))
        .toSeq
    finally src.close()
  }

  def expected(name: String): BigInt = {
    val src = Source.fromFile(s"src/test/resources/bench/$name.expected")
    try BigInt(src.getLines().next().trim, 16)
    finally src.close()
  }

  def row(name: String, cfg: CacheConfig, phase: String, s: Snap): String =
    Seq(
      name,
      cfg.capacityBytes,
      cfg.ways,
      cfg.lineBytes,
      cfg.policy.toString,
      phase,
      s.instr,
      s.cycle,
      s.iHits,
      s.iMisses,
      s.dHits,
      s.dMisses,
      s.dWriteBacks,
      s.missCycles
    ).mkString(",")

  def rate(h: BigInt, m: BigInt): Double =
    if (h + m == 0) 1.0 else (h.toDouble / (h + m).toDouble)
}

abstract class CacheBenchBase(only: String)
    extends AnyFlatSpec
    with ChiselScalatestTester {
  import CacheBench._

  behavior of s"Programa real: $only"

  /** Executa o programa e devolve os retratos (frio = meio, quente = fim -
    * meio).
    */
  private def run(
      name: String,
      cfg: CacheConfig,
      maxCycles: Long = 8000000L
  ): Result = {
    var result: Option[Result] = None
    test(
      new Pipeline3(hex(name), memoryWords = MemoryWords, cacheConfig = cfg)
    ) { dut =>
      dut.clock.setTimeout(0)
      var cycle = 0L
      var mid: Option[Snap] = None
      var isEnd = false
      var minstret: Option[BigInt] = None
      var markerAt = 0L
      var counters =
        (BigInt(0), BigInt(0), BigInt(0), BigInt(0), BigInt(0), BigInt(0))
      var done = false
      var traceLeft = 0
      val trace = scala.collection.mutable.ArrayBuffer.empty[String]
      val t0 = System.nanoTime()
      while (!done && cycle < maxCycles) {
        if (dut.io.writebackEnable.peekBoolean()) {
          val rd = dut.io.writebackRd.peekInt().toInt
          val data = dut.io.writebackData.peekInt()
          if (rd != 0 && traceLeft > 0) {
            trace += f"c$cycle rd=x$rd 0x$data%x"
            traceLeft -= 1
            if (traceLeft == 0)
              info(s"$name writebacks apos marcador: " + trace.mkString(" | "))
          }
          if (rd == 31 && (data == MarkMid || data == MarkEnd)) {
            isEnd = data == MarkEnd
            traceLeft = 8
            trace.clear()
            markerAt = cycle
            minstret = None
            counters = (
              dut.io.iPerf.hits.peekInt(),
              dut.io.iPerf.misses.peekInt(),
              dut.io.dPerf.hits.peekInt(),
              dut.io.dPerf.misses.peekInt(),
              dut.io.dPerf.writeBacks.peekInt(),
              dut.io.dPerf.missCycles.peekInt()
            )
          } else if (rd == 30 && minstret.isEmpty && markerAt > 0) {
            minstret = Some(data)
          } else if (rd == 29 && minstret.isDefined) {
            val snap = Snap(
              counters._1,
              counters._2,
              counters._3,
              counters._4,
              counters._5,
              counters._6,
              minstret.get,
              markerAt,
              data
            )
            if (isEnd) {
              val m = mid.getOrElse(
                throw new IllegalStateException(
                  s"$name: fim sem marcador do meio"
                )
              )
              result =
                Some(Result(m, snap.minus(m).copy(checksum = snap.checksum)))
              done = true
            } else mid = Some(snap)
            markerAt = 0
            minstret = None
          }
        }
        dut.clock.step(1)
        cycle += 1
      }
      info(
        f"$name: ${(System.nanoTime() - t0) / 1e9}%.0f s simulando, $cycle%d ciclos"
      )
      assert(done, s"$name: nao terminou em $maxCycles ciclos")
    }
    result.get
  }

  it should "executar os programas corretamente e medir as caches" in {
    val tese = Profile != "ci"
    val grande = Profile == "grande"
    val programs =
      if (Big.contains(only)) { if (grande) Seq(only) else Seq.empty[String] }
      else if (grande) Seq.empty[String]
      else if (tese || Seq("listwalk", "fir").contains(only)) Seq(only)
      else Seq.empty[String]
    val base = CacheConfig.default
    val configs: Seq[CacheConfig] =
      if (!tese) Seq(base)
      else if (grande)
        Seq(4096, 8192, 16384).map(c => base.copy(capacityBytes = c))
      else if (Profile == "tese2k") {
        // Capacidade abaixo do conjunto de trabalho dos programas: aqui ha conflito e
        // substituicao, entao associatividade e politica passam a fazer diferenca.
        val b2k = base.copy(capacityBytes = 2048)
        val ways2k = Seq(1, 2, 8).map(w => b2k.copy(ways = w))
        val pols = Seq(ReplacementPolicy.Fifo, ReplacementPolicy.Random).map(
          q => b2k.copy(policy = q)
        )
        (Seq(b2k) ++ ways2k ++ pols).distinct
      } else {
        val caps = Seq(256, 512, 1024, 2048, 4096, 8192, 16384).map(c =>
          base.copy(capacityBytes = c)
        )
        val ways = Seq(1, 2, 8).map(w => base.copy(ways = w))
        val lines = Seq(8, 32, 64).map(l => base.copy(lineBytes = l))
        (caps ++ ways ++ lines).distinct
      }

    val rows = scala.collection.mutable.ArrayBuffer.empty[String]
    for (cfg <- configs; name <- programs) {
      val r = run(name, cfg)
      val want = expected(name)
      assert(
        r.cold.checksum == want,
        f"$name%s fria: checksum ${r.cold.checksum}%x != $want%x ($cfg)"
      )
      assert(
        r.warm.checksum == want,
        f"$name%s quente: checksum ${r.warm.checksum}%x != $want%x ($cfg)"
      )
      assert(
        r.warm.instr > 0 && r.warm.dHits + r.warm.dMisses > 0,
        s"$name: sem acessos medidos"
      )
      rows += row(name, cfg, "fria", r.cold)
      rows += row(name, cfg, "quente", r.warm)
      info(
        "%-9s %5d B %dv %2d B  quente: I %.4f D %.4f  CPI %.2f".formatLocal(
          Locale.ROOT,
          name,
          cfg.capacityBytes,
          cfg.ways,
          cfg.lineBytes,
          rate(r.warm.iHits, r.warm.iMisses),
          rate(r.warm.dHits, r.warm.dMisses),
          r.warm.cycle.toDouble / r.warm.instr.toDouble
        )
      )
    }

    val out =
      new File(s"target/cache-bench-${if (tese) Profile else "ci"}-$only.csv")
    out.getParentFile.mkdirs()
    val w = new PrintWriter(out)
    try { w.println(Header); rows.foreach(w.println) }
    finally w.close()
  }
}

// Uma suite por programa: o sbt as executa em paralelo (Test / testForkedParallel).
class CacheBenchMatmulTest extends CacheBenchBase("matmul")
class CacheBenchQuicksortTest extends CacheBenchBase("quicksort")
class CacheBenchCrc32Test extends CacheBenchBase("crc32")
class CacheBenchListwalkTest extends CacheBenchBase("listwalk")
class CacheBenchFirTest extends CacheBenchBase("fir")
class CacheBenchMatmul32Test extends CacheBenchBase("matmul32")
class CacheBenchQuicksort2048Test extends CacheBenchBase("quicksort2048")
