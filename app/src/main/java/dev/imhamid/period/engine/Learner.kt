package dev.imhamid.period.engine

import dev.imhamid.period.data.DayLog
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** What is learned from one person's own history. Everything runs on the phone; nothing leaves it. */
object Learner {
    // ---------------------------------------------------------------- body temperature -> ovulation -> luteal length
    class OvEstimate(val cycleStart: LocalDate, val ovulation: LocalDate, /** days from ovulation to the next period; null while the cycle is still open */ val luteal: Int?)

    /**
     * "Three over six": three readings in a row above the highest of the six before them, one of them at least 0.2 °C higher.
     * Returns the estimated ovulation day (the day before the rise) inside [from, endExclusive), or null.
     */
    fun detectOvulation(temps: Map<LocalDate, Double>, from: LocalDate, endExclusive: LocalDate): LocalDate? {
        val r = temps.entries
            .filter { !it.key.isBefore(from.plusDays(5)) && it.key.isBefore(endExclusive) && it.value in 35.0..38.5 }
            .sortedBy { it.key }
            .map { it.key to it.value }
        if (r.size < 9) return null
        for (j in 6..r.size - 3) {
            val cover = r.subList(j - 6, j).maxOf { it.second }
            val a = r[j].second
            val b = r[j + 1].second
            val c = r[j + 2].second
            val tight = ChronoUnit.DAYS.between(r[j].first, r[j + 2].first) <= 5 && ChronoUnit.DAYS.between(r[j - 6].first, r[j].first) <= 14
            if (tight && a > cover && b > cover && c > cover && maxOf(a, b, c) >= cover + 0.2) {
                val ov = r[j].first.minusDays(1)
                if (!ov.isBefore(from.plusDays(7))) return ov
            }
        }
        return null
    }

    fun ovulations(starts: List<LocalDate>, temps: Map<LocalDate, Double>, today: LocalDate): List<OvEstimate> {
        val out = ArrayList<OvEstimate>()
        starts.forEachIndexed { i, st ->
            val next = starts.getOrNull(i + 1)
            val ov = detectOvulation(temps, st, next ?: today.plusDays(1)) ?: return@forEachIndexed
            val luteal = next?.let { ChronoUnit.DAYS.between(ov, it).toInt() }
            if (next == null || luteal in 8..18) out += OvEstimate(st, ov, luteal)
        }
        return out
    }

    class Learned(val days: Int, val cycles: Int)

    /** Her own luteal length: needs 2+ cycles with a detected rise; smoothed towards the textbook 14 days. */
    fun personalLuteal(est: List<OvEstimate>, textbook: Int = 14): Learned? {
        val v = est.mapNotNull { it.luteal }.takeLast(4)
        if (v.size < 2) return null
        return Learned(((v.sum() + textbook).toDouble() / (v.size + 1)).roundToInt().coerceIn(9, 17), v.size)
    }

    // ---------------------------------------------------------------- personal PMS length
    private val pmsSymptoms = setOf("mood_changes", "tender", "bloating", "fatigue", "cravings", "irritable", "sad", "cramps")
    private val pmsMoods = setOf("angry", "sad", "exhausted", "anxious", "depressed")

    private fun realSymptoms(d: DayLog) = d.symptoms.filter { !it.startsWith("flow_") }
    private fun hasEntry(d: DayLog?) = d != null && (realSymptoms(d).isNotEmpty() || d.moods.isNotEmpty())
    private fun flagged(d: DayLog?) = d != null && (realSymptoms(d).any { it in pmsSymptoms } || d.moods.any { it in pmsMoods })

    /**
     * For each finished cycle: the longest stretch before the period (2..10 days) that starts with a PMS-type symptom or low mood
     * and in which at least half of the logged days were like that. Needs 3+ cycles with enough logging.
     */
    fun personalPms(starts: List<LocalDate>, days: Map<LocalDate, DayLog>): Learned? {
        val ks = ArrayList<Int>()
        for ((_, next) in starts.zipWithNext().takeLast(6)) {
            fun at(k: Int) = days[next.minusDays(k.toLong())]
            if ((1..14).count { hasEntry(at(it)) } < 4) continue
            for (k in 10 downTo 2) {
                if (!flagged(at(k))) continue
                val span = (1..k)
                val f = span.count { flagged(at(it)) }
                val l = span.count { hasEntry(at(it)) }
                if (f >= 2 && f * 2 >= l) { ks += k; break }
            }
        }
        if (ks.size < 3) return null
        return Learned(CycleStats.median(ks).roundToInt().coerceIn(2, 10), ks.size)
    }

    // ---------------------------------------------------------------- what usually happens on a given day of the cycle
    class Pattern(val kind: String, val id: String, val pct: Int, val cycles: Int)

    /**
     * What she usually logs [target] is a given number of days before the next period, looked up in her last 8 finished cycles
     * (a +-1 day window). Only reported with 3+ comparable cycles and when it happened in at least 60% of them.
     */
    fun patterns(starts: List<LocalDate>, days: Map<LocalDate, DayLog>, target: LocalDate, nextStart: LocalDate): List<Pattern> {
        val r = ChronoUnit.DAYS.between(target, nextStart).toInt()
        if (r !in 1..16) return emptyList()
        var counted = 0
        val hits = HashMap<Pair<String, String>, Int>()
        for ((a, b) in starts.zipWithNext().takeLast(8)) {
            val t = b.minusDays(r.toLong())
            if (t <= a.plusDays(1)) continue
            val win = (-1L..1L).mapNotNull { days[t.plusDays(it)] }.filter { hasEntry(it) }
            if (win.isEmpty()) continue
            counted++
            win.flatMap { realSymptoms(it) }.toSet().forEach { hits.merge("symptom" to it, 1, Int::plus) }
            win.flatMap { it.moods }.toSet().filter { it != "normal" }.forEach { hits.merge("mood" to it, 1, Int::plus) }
        }
        if (counted < 3) return emptyList()
        return hits.map { (k, h) -> Pattern(k.first, k.second, (100.0 * h / counted).roundToInt(), counted) }
            .filter { it.pct >= 60 }.sortedByDescending { it.pct }.take(3)
    }

    // ---------------------------------------------------------------- smart start for new users
    class AgePrior(val cycle: Int, val regularity: Int)

    /** Typical cycle by age (teens and the years before menopause are longer and less regular). */
    fun agePrior(age: Int?): AgePrior? = when {
        age == null || age < 10 || age > 70 -> null
        age < 16 -> AgePrior(32, 2)
        age < 20 -> AgePrior(30, 2)
        age < 25 -> AgePrior(29, 1)
        age < 35 -> AgePrior(28, 0)
        age < 45 -> AgePrior(27, 1)
        else -> AgePrior(30, 2)
    }
}
