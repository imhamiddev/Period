package dev.imhamid.period.ui

import dev.imhamid.period.data.Snapshot
import dev.imhamid.period.engine.CycleEngine
import dev.imhamid.period.engine.brain
import dev.imhamid.period.engine.smartEngine
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class Insight(val id: String, val title: String, val text: String)

/** A symptom/mood and how often it showed up in each of the four phases (menstrual, follicular, ovulation, luteal). */
class PatternRow(val id: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val perPhase: List<Int>) {
    val total get() = perPhase.sum()
    val topPhase: Int? get() = perPhase.indices.maxByOrNull { perPhase[it] }?.takeIf { total > 0 && perPhase[it] * 2 >= total }
}

/** Soft health hints. Nothing here is a diagnosis; wording always points to a doctor. */
object Insights {
    private const val ADVICE = " این تشخیص پزشکی نیست؛ اگه نگرانی، با پزشک یا ماما مشورت کن."

    fun cycleGaps(logs: Collection<LocalDate>): List<Int> =
        CycleEngine.derivePeriods(logs).sortedBy { it.start }.zipWithNext { a, b -> ChronoUnit.DAYS.between(a.start, b.start).toInt() }.filter { it in 10..90 }

    /** Soft hints from the engine (irregular / short / long cycles, sudden change, long period, late, long gap). Skipped with hormonal contraception. */
    fun flags(s: Snapshot, today: LocalDate): List<Insight> =
        s.brain(today)?.alerts?.map { Insight(it.id, it.title, it.text) } ?: emptyList()

    /**
     * "Three over six" rule: three days in a row at least 0.2 °C above the highest of the six readings before them.
     * Returns the estimated ovulation day (the day before the rise) found in the last [windowDays] days.
     */
    fun bbtOvulation(s: Snapshot, today: LocalDate, windowDays: Int = 45): LocalDate? {
        val temps = s.health.mapNotNull { (d, h) -> h.temperatureC?.let { d to it } }.toMap()
        val starts = CycleEngine.derivePeriods(s.logs).sortedBy { it.start }.map { it.start }
        val from = today.minusDays(windowDays.toLong())
        return dev.imhamid.period.engine.Learner.ovulations(starts, temps, today).map { it.ovulation }.lastOrNull { !it.isBefore(from) }
    }

    /** Which phase each symptom / mood usually appears in (last [days] days). */
    fun patterns(s: Snapshot, today: LocalDate, days: Int = 180, limit: Int = 5): List<PatternRow> {
        val engine = s.smartEngine(today) ?: return emptyList()
        val since = today.minusDays(days.toLong())
        val sym = HashMap<String, IntArray>()
        val mood = HashMap<String, IntArray>()
        s.days.values.forEach { dl ->
            val d = runCatching { LocalDate.parse(dl.day) }.getOrNull() ?: return@forEach
            if (d.isBefore(since) || d.isAfter(today)) return@forEach
            val ph = engine.phaseOn(d)?.let { Content.phaseIndex(it) } ?: return@forEach
            Fa.realSymptoms(dl.symptoms).forEach { sym.getOrPut(it) { IntArray(4) }[ph]++ }
            dl.moods.forEach { mood.getOrPut(it) { IntArray(4) }[ph]++ }
        }
        val rows = sym.map { (id, a) -> Catalog.symptom(id)?.let { PatternRow(id, it.label, it.icon, a.toList()) } } +
            mood.map { (id, a) -> Catalog.mood(id)?.let { PatternRow(id, it.label, it.icon, a.toList()) } }
        return rows.filterNotNull().filter { it.total >= 3 }.sortedByDescending { it.total }.take(limit)
    }
}
