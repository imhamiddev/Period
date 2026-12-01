package dev.imhamid.period.data

import dev.imhamid.period.engine.CycleEngine
import java.time.LocalDate

/**
 * Streak / XP / level / badges. Everything is DERIVED from data that already syncs (period days, day logs, health
 * logs, the shared house), so it is the same on every device and nothing has to be stored or can be faked locally.
 */
class GameInput(
    val today: LocalDate,
    val logs: Set<LocalDate>,
    val days: Map<LocalDate, DayLog>,
    val health: Map<LocalDate, HealthLog>,
    val hasPair: Boolean = false,
    val placedItems: Int = 0,
    val earnedCoins: Int = 0,
    /** How many times she finished the "get ready for your period" checklist. */
    val prepDone: Int = 0,
)

class Streak(val current: Int, val best: Int, val doneToday: Boolean) {
    /** Alive but she has not logged yet today: the flame goes out at midnight. */
    val atRisk: Boolean get() = current > 0 && !doneToday
}

class Badge(val id: String, val emoji: String, val title: String, val desc: String, val have: Int, val need: Int) {
    val unlocked: Boolean get() = have >= need
    val shown: Int get() = have.coerceAtMost(need)
}

class Level(val n: Int, val title: String, val xpIntoLevel: Int, val xpForNext: Int)

class GameState(
    val xp: Int,
    val level: Level,
    val streak: Streak,
    val activeDays: Set<LocalDate>,
    val badges: List<Badge>,
) {
    val unlockedCount: Int get() = badges.count { it.unlocked }
}

object Game {
    /** XP needed to REACH level n (level 1 = 0): 0, 60, 180, 360, 600, 900, 1260 … */
    fun xpToReach(n: Int): Int = 30 * (n - 1) * n

    private val titles = listOf("تازه‌وارد", "کنجکاو", "مراقب", "آگاه", "حرفه‌ای", "استاد", "افسانه‌ای")

    fun levelOf(xp: Int): Level {
        var n = 1
        while (xp >= xpToReach(n + 1)) n++
        val from = xpToReach(n)
        val to = xpToReach(n + 1)
        val title = titles[((n - 1) / 2).coerceAtMost(titles.lastIndex)]
        return Level(n, title, xp - from, to - from)
    }

    private fun DayLog.hasData() = mood != null || energy != null || symptoms.isNotEmpty() || moods.isNotEmpty()
    private fun HealthLog.hasData() = medicines.isNotEmpty() || !note.isNullOrBlank() || weightKg != null || temperatureC != null || waterMl != null

    fun isActive(d: LocalDate, g: GameInput): Boolean =
        d in g.logs || g.days[d]?.hasData() == true || g.health[d]?.hasData() == true

    fun activeDays(g: GameInput): Set<LocalDate> =
        (g.logs + g.days.filter { it.value.hasData() }.keys + g.health.filter { it.value.hasData() }.keys).filter { !it.isAfter(g.today) }.toSet()

    /** 10 for any entry + 5 per kind of thing logged that day (flow, symptoms, mood, energy, medicine, note, water, weight, temperature), max 40. */
    fun dayXp(d: LocalDate, g: GameInput): Int {
        val dl = g.days[d]
        val hl = g.health[d]
        var kinds = 0
        if (d in g.logs) kinds++
        if (dl?.symptoms?.isNotEmpty() == true) kinds++
        if (dl?.moods?.isNotEmpty() == true || dl?.mood != null) kinds++
        if (dl?.energy != null) kinds++
        if (hl?.medicines?.isNotEmpty() == true) kinds++
        if (!hl?.note.isNullOrBlank()) kinds++
        if (hl?.waterMl != null) kinds++
        if (hl?.weightKg != null) kinds++
        if (hl?.temperatureC != null) kinds++
        return if (kinds == 0) 0 else (10 + 5 * kinds).coerceAtMost(40)
    }

    fun streak(active: Set<LocalDate>, today: LocalDate): Streak {
        val doneToday = today in active
        var cur = 0
        var d = if (doneToday) today else today.minusDays(1)
        while (d in active) { cur++; d = d.minusDays(1) }
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (x in active.sorted()) {
            run = if (prev != null && x == prev.plusDays(1)) run + 1 else 1
            if (run > best) best = run
            prev = x
        }
        return Streak(cur, maxOf(best, cur), doneToday)
    }

    private val milestones = listOf(7 to 50, 14 to 100, 30 to 200, 60 to 300, 100 to 500)

    fun compute(g: GameInput): GameState {
        val active = activeDays(g)
        val st = streak(active, g.today)
        val xp = active.sumOf { dayXp(it, g) } + milestones.filter { st.best >= it.first }.sumOf { it.second } + 15 * g.prepDone
        val level = levelOf(xp)

        val moodDays = g.days.count { it.value.moods.isNotEmpty() || it.value.mood != null }
        val symptomDays = g.days.count { it.value.symptoms.isNotEmpty() }
        val waterDays = g.health.count { it.value.waterMl != null }
        val weightDays = g.health.count { it.value.weightKg != null }
        val noteDays = g.health.count { !it.value.note.isNullOrBlank() }
        val periods = CycleEngine.derivePeriods(g.logs).size

        val badges = listOf(
            Badge("first_log", "🌱", "اولین قدم", "اولین لاگت رو ثبت کن", active.size, 1),
            Badge("streak_3", "🔥", "گرم شدی", "۳ روز پشت‌سرهم لاگ بزن", st.best, 3),
            Badge("streak_7", "⚡", "یه هفته‌ی کامل", "۷ روز پشت‌سرهم", st.best, 7),
            Badge("streak_14", "💪", "دو هفته‌ای", "۱۴ روز پشت‌سرهم", st.best, 14),
            Badge("streak_30", "🏅", "یه ماه پایدار", "۳۰ روز پشت‌سرهم", st.best, 30),
            Badge("streak_100", "👑", "صد روز صد رنگ", "۱۰۰ روز پشت‌سرهم", st.best, 100),
            Badge("days_10", "📒", "دفترچه‌دار", "۱۰ روز مختلف ثبت کن", active.size, 10),
            Badge("days_50", "📚", "کتابخونه‌دار", "۵۰ روز مختلف ثبت کن", active.size, 50),
            Badge("days_100", "🏛️", "آرشیو شخصی", "۱۰۰ روز مختلف ثبت کن", active.size, 100),
            Badge("cycle_2", "🌙", "اولین چرخه", "شروع ۲ پریود رو ثبت کن", periods, 2),
            Badge("cycle_4", "🌕", "چرخه‌شناس", "شروع ۴ پریود رو ثبت کن", periods, 4),
            Badge("mood_10", "😊", "حال‌شناس", "حال ۱۰ روز رو ثبت کن", moodDays, 10),
            Badge("symptom_10", "🩺", "بدن‌شناس", "علائم ۱۰ روز رو ثبت کن", symptomDays, 10),
            Badge("water_7", "💧", "آب‌خور", "آب ۷ روز رو ثبت کن", waterDays, 7),
            Badge("weight_5", "⚖️", "تعادل", "وزن ۵ روز رو ثبت کن", weightDays, 5),
            Badge("note_5", "✍️", "نویسنده", "برای ۵ روز یادداشت بنویس", noteDays, 5),
            Badge("prep_3", "🎒", "همیشه آماده", "۳ بار چک‌لیست آمادگی پریود رو کامل کن", g.prepDone, 3),
            Badge("pair", "💞", "دونفره", "به پارتنرت وصل شو", if (g.hasPair) 1 else 0, 1),
            Badge("decor_5", "🏡", "دکوراتور", "۵ وسیله تو خونه‌مون بچین", g.placedItems, 5),
            Badge("coins_500", "🪙", "ثروتمند", "در مجموع ۵۰۰ سکه جمع کن", g.earnedCoins, 500),
            Badge("level_5", "⭐", "سطح ۵", "به سطح ۵ برس", level.n, 5),
            Badge("level_10", "🌟", "سطح ۱۰", "به سطح ۱۰ برس", level.n, 10),
        )
        return GameState(xp, level, st, active, badges)
    }
}

/** The little companion: stage grows with the level, mood follows how recently she logged. */
enum class PetMood { HAPPY, OK, HUNGRY, SAD, SLEEPING }

object Pet {
    fun stage(level: Int): Int = when { level >= 10 -> 3; level >= 6 -> 2; level >= 3 -> 1; else -> 0 }

    fun stageName(stage: Int) = listOf("بچه‌ی کوچولو", "نوجوون", "بزرگ شده", "افسانه‌ای")[stage.coerceIn(0, 3)]

    fun mood(st: Streak, active: Set<LocalDate>, today: LocalDate): PetMood {
        if (st.doneToday) return PetMood.HAPPY
        if (active.isEmpty()) return PetMood.OK
        val last = active.maxOrNull() ?: return PetMood.OK
        return when (java.time.temporal.ChronoUnit.DAYS.between(last, today).toInt()) {
            0, 1 -> PetMood.HUNGRY
            2, 3 -> PetMood.SAD
            else -> PetMood.SLEEPING
        }
    }

    fun line(m: PetMood, name: String): String = when (m) {
        PetMood.HAPPY -> "$name سیره و خوشحاله! آفرین که امروز ثبت کردی 💛"
        PetMood.OK -> "$name منتظره اولین لاگت رو ببینه ✨"
        PetMood.HUNGRY -> "$name یه کم گرسنه‌ست؛ یه لاگ کوچیک بزن تا سیر بشه 🍪"
        PetMood.SAD -> "$name دلش برات تنگ شده… یه سر بزن 🥺"
        PetMood.SLEEPING -> "$name خوابش برده. با ثبت یه لاگ بیدارش کن 💤"
    }

    /** Accessories and the level that unlocks them. */
    val accessories = listOf("none" to 1, "bow" to 2, "glasses" to 4, "scarf" to 6, "crown" to 8)
    fun accessoryName(id: String) = when (id) { "bow" -> "پاپیون"; "glasses" -> "عینک"; "scarf" -> "شال‌گردن"; "crown" -> "تاج"; else -> "بدون" }
}
