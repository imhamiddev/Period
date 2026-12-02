package dev.imhamid.period.engine

import dev.imhamid.period.data.DayLog
import dev.imhamid.period.data.HealthLog
import dev.imhamid.period.data.Profile
import dev.imhamid.period.data.Snapshot
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Confidence { LOW, MEDIUM, HIGH }

/** The next period as a range, not one date: [earliest]..[latest] holds about 80% of the time for this person. */
class Forecast(val next: LocalDate, val earliest: LocalDate, val latest: LocalDate, val sd: Double, val confidence: Int, val level: Confidence, val cycles: Int)

class Alert(val id: String, val warn: Boolean, val title: String, val text: String)

/** What the engine learned about this person (shown to her, so it must be explainable). */
class Personal(
    val lutealDays: Int?, val lutealCycles: Int,
    val pmsDays: Int?, val pmsCycles: Int,
    val ovulationConfirmed: LocalDate?,
    /** Age-based starting point used while there is too little data. */
    val agePrior: Int?,
)

class Brain(
    val engine: CycleEngine,
    val personal: Personal,
    val forecast: Forecast?,
    val alerts: List<Alert>,
    val starts: List<LocalDate>,
    private val days: Map<LocalDate, DayLog>,
) {
    val backtest: BacktestResult? get() = engine.backtest

    /** What she usually has the day after [d]'s phase… i.e. on [target]; empty until her history says something. */
    fun patternsOn(target: LocalDate): List<Learner.Pattern> {
        val next = engine.nextPeriod ?: return emptyList()
        return Learner.patterns(starts, days, target, next)
    }
}

object Smart {
    private const val ADVICE = " این تشخیص پزشکی نیست؛ اگه نگرانی، با پزشک یا ماما مشورت کن."

    fun build(today: LocalDate, p: Profile, logs: Collection<LocalDate>, days: Map<LocalDate, DayLog>, health: Map<LocalDate, HealthLog>, birthDate: String?): Brain {
        val periods = CycleEngine.derivePeriods(logs.toSet()).sortedBy { it.start }
        val starts = periods.map { it.start }
        val temps = health.mapNotNull { (d, h) -> h.temperatureC?.takeIf { it in 35.0..38.5 }?.let { d to it } }.toMap()
        val age = birthDate?.let { runCatching { ChronoUnit.YEARS.between(LocalDate.parse(it), today).toInt() }.getOrNull() }

        // too little data: start from what is typical for her age instead of a flat 28 days
        val fewCycles = starts.size < 4
        val prior = if (fewCycles && p.cycleLength == 28) Learner.agePrior(age) else null
        val cycle = prior?.cycle ?: p.cycleLength
        val regularity = if (prior != null && p.regularity == 0) prior.regularity else p.regularity

        // her own luteal length (from temperature) and PMS length (from symptoms), unless she set them by hand
        val ovs = if (p.hormonal) emptyList() else Learner.ovulations(starts, temps, today)
        val luteal = if (p.lutealLength == 14) Learner.personalLuteal(ovs) else null
        val pms = if (p.pmsDays == 5) Learner.personalPms(starts, days) else null
        val hint = ovs.lastOrNull { it.luteal == null && starts.isNotEmpty() && it.cycleStart == starts.last() && !it.ovulation.isAfter(today) }?.ovulation

        val engine = CycleEngine(
            today, logs, cycle, p.periodLength, luteal?.days ?: p.lutealLength, pms?.days ?: p.pmsDays, regularity, p.hormonal, hint,
        )
        val personal = Personal(luteal?.days, luteal?.cycles ?: 0, pms?.days, pms?.cycles ?: 0, hint, prior?.cycle)
        return Brain(engine, personal, forecast(engine, regularity, hint != null, luteal != null), alerts(engine, today, p.hormonal), starts, days)
    }

    private fun forecast(e: CycleEngine, regularity: Int, confirmed: Boolean, lutealLearned: Boolean): Forecast? {
        val ov = e.overview()
        val next = e.nextPeriod
        if (!ov.hasData || next == null || ov.lateDays > 0) return null
        val lens = e.cleaned.lengths
        val n = lens.size
        val measured = if (n >= 3) CycleStats.stdDev(lens.takeLast(6)) else null
        val priorSd = when (regularity) { 0 -> 1.5; 1 -> 3.0; else -> 5.0 }
        val sd = when {
            measured != null && n >= 6 -> max(0.8, measured)
            measured != null -> max(0.8, (measured + priorSd) / 2)
            else -> priorSd
        }
        var half = max(1, ceil(1.28 * sd).toInt()) // 80% of a normal curve
        if (confirmed) half = min(half, 2)         // the temperature rise pins the date down
        val cyclesPts = min(n, 6) / 6.0 * 45
        val spreadPts = if (measured == null) 10.0 else 35.0 * (1 - measured / 6.0).coerceIn(0.0, 1.0)
        val extra = (if (confirmed || lutealLearned) 10.0 else 0.0) + (e.backtest?.let { it.within2 / 100.0 * 10 } ?: 3.0)
        val penalty = min(15, 5 * e.cleaned.removed).toDouble()
        val conf = (cyclesPts + spreadPts + extra - penalty).roundToInt().coerceIn(5, 97)
        val level = when { conf < 40 -> Confidence.LOW; conf < 70 -> Confidence.MEDIUM; else -> Confidence.HIGH }
        return Forecast(next, next.minusDays(half.toLong()), next.plusDays(half.toLong()), sd, conf, level, n)
    }

    /** Soft hints only (never a diagnosis). Skipped with hormonal contraception, where cycles are artificial. */
    private fun alerts(e: CycleEngine, today: LocalDate, hormonal: Boolean): List<Alert> {
        if (hormonal || e.periods.isEmpty()) return emptyList()
        val out = ArrayList<Alert>()
        val last = e.periods.last().start
        val raw = e.cycleLengths
        val recent = raw.takeLast(4)
        if (recent.count { it < 21 || it > 35 } >= 2) {
            out += Alert("len-$last", true, "طول چرخه‌هات خارج از بازه‌ی رایجه", "از ${recent.size} چرخه‌ی اخیر، دست‌کم ۲ تا کوتاه‌تر از ۲۱ یا بلندتر از ۳۵ روز بوده.$ADVICE")
        }
        val six = raw.takeLast(6)
        if (six.size >= 3 && six.max() - six.min() > 9) {
            out += Alert("var-$last", true, "چرخه‌ات خیلی متغیره", "طول چرخه‌هات بین ${six.min()} تا ${six.max()} روز عوض شده، برای همین پیش‌بینی بازه‌ی بازتری داره.$ADVICE")
        }
        if (raw.size >= 4) {
            val before = raw.dropLast(1)
            val m = CycleStats.median(before)
            val d = raw.last() - m
            if (kotlin.math.abs(d) > 10 && kotlin.math.abs(d) <= 60) {
                out += Alert("sudden-$last", false, "تغییر ناگهانی", "آخرین چرخه‌ات حدود ${kotlin.math.abs(d).roundToInt()} روز ${if (d > 0) "بلندتر" else "کوتاه‌تر"} از معمولت بود. گاهی استرس، بیماری یا سفر باعثش می‌شه.")
            }
        }
        e.periods.takeLast(3).firstOrNull { it.length > 8 }?.let {
            out += Alert("longperiod-${it.start}", true, "پریود طولانی", "یکی از پریودهای اخیرت ${it.length} روز طول کشیده.$ADVICE")
        }
        val ov = e.overview()
        if (ov.lateDays >= 7) {
            out += Alert("late-$last", true, "تأخیر پریود", "پریودت ${ov.lateDays} روز دیر کرده. اگه احتمال بارداری هست آزمایش بده؛ اگه ادامه پیدا کرد با پزشک مشورت کن.")
        }
        if (ChronoUnit.DAYS.between(last, today) > 90) {
            out += Alert("gap-$last", true, "بیش از ۳ ماه بدون پریود ثبت‌شده", "اگه پریود شدی ولی ثبت نکردی، تاریخ‌ها رو اضافه کن؛ در غیر این صورت بهتره به پزشک سر بزنی.")
        }
        return out
    }
}

/** The one place that builds the engine for a person: every screen and the notifier use this so predictions agree everywhere. */
fun Snapshot.brain(today: LocalDate): Brain? {
    val o = owner ?: return null
    return Smart.build(today, o, logs, days, health, if (me.role == "her") body?.birthDate else null)
}

fun Snapshot.smartEngine(today: LocalDate): CycleEngine? = brain(today)?.engine
