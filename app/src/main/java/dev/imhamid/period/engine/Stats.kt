package dev.imhamid.period.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Robust statistics on cycle lengths: outliers and unlogged periods must not wreck the prediction. */
object CycleStats {
    fun median(v: List<Int>): Double {
        if (v.isEmpty()) return 0.0
        val s = v.sorted()
        return if (s.size % 2 == 1) s[s.size / 2].toDouble() else (s[s.size / 2 - 1] + s[s.size / 2]) / 2.0
    }

    /** Median absolute deviation. */
    fun mad(v: List<Int>): Double {
        if (v.isEmpty()) return 0.0
        val m = median(v)
        val dev = v.map { abs(it - m) }.sorted()
        return if (dev.size % 2 == 1) dev[dev.size / 2] else (dev[dev.size / 2 - 1] + dev[dev.size / 2]) / 2.0
    }

    fun stdDev(v: List<Int>): Double {
        if (v.size < 2) return 0.0
        val mean = v.average()
        return Math.sqrt(v.sumOf { (it - mean) * (it - mean) } / (v.size - 1))
    }

    class Cleaned(val lengths: List<Int>, val removed: Int, val split: Int)

    /**
     * Needs 3+ cycles. A cycle of about twice the usual length is most likely one unlogged period, so it is split in two;
     * a cycle far from the median (more than 10 days and 3.5 robust deviations) is a one-off and is left out.
     */
    fun clean(raw: List<Int>): Cleaned {
        if (raw.size < 3) return Cleaned(raw, 0, 0)
        val m = median(raw)
        val sigma = max(2.0, 1.4826 * mad(raw))
        val out = ArrayList<Int>()
        var removed = 0
        var split = 0
        for (x in raw) {
            when {
                m >= 15 && x >= 1.7 * m && x <= 2.4 * m -> {
                    val a = (x / 2.0).roundToInt()
                    out += a; out += x - a; split++
                }
                abs(x - m) > max(10.0, 3.5 * sigma) -> removed++
                else -> out += x
            }
        }
        return if (out.size >= 2) Cleaned(out, removed, split) else Cleaned(raw, 0, 0)
    }
}

enum class PredModel { WEIGHTED, MEDIAN5, MEAN3, LAST }

object Predict {
    /** The next cycle length according to [model]; every model falls back to the weighted blend with the prior below 3 cycles. */
    fun with(model: PredModel, lens: List<Int>, prior: Int): Int {
        if (lens.size < 3 || model == PredModel.WEIGHTED) return CycleEngine.blend(lens, prior)
        return when (model) {
            PredModel.MEDIAN5 -> CycleStats.median(lens.takeLast(5)).roundToInt()
            PredModel.MEAN3 -> lens.takeLast(3).average().roundToInt()
            PredModel.LAST -> lens.last()
            PredModel.WEIGHTED -> CycleEngine.blend(lens, prior)
        }
    }
}

/** [mae] = mean error in days of the chosen model; [within1] / [within2] = percent of past cycles predicted within 1 / 2 days. */
class BacktestResult(val best: PredModel, val mae: Double, val maeWeighted: Double, val points: Int, val within1: Int, val within2: Int)

object Backtest {
    /**
     * Replays the person's own history: for each cycle from the 4th on, predict it from the cycles before it with every model.
     * A different model replaces the default weighted one only when it is clearly better (0.3 d), so noise cannot flip it.
     */
    fun run(lens: List<Int>, prior: Int): BacktestResult? {
        if (lens.size < 5) return null
        val errors = PredModel.values().associateWith { ArrayList<Int>() }
        for (i in 3 until lens.size) {
            val hist = lens.subList(0, i)
            PredModel.values().forEach { m -> errors.getValue(m) += abs(Predict.with(m, hist, prior) - lens[i]) }
        }
        val mae = errors.mapValues { it.value.average() }
        var best = PredModel.WEIGHTED
        PredModel.values().forEach { m -> if (mae.getValue(m) < mae.getValue(best) - 0.3) best = m }
        val e = errors.getValue(best)
        return BacktestResult(
            best, mae.getValue(best), mae.getValue(PredModel.WEIGHTED), e.size,
            (100.0 * e.count { it <= 1 } / e.size).roundToInt(), (100.0 * e.count { it <= 2 } / e.size).roundToInt(),
        )
    }
}
