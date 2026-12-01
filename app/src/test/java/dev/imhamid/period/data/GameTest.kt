package dev.imhamid.period.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GameTest {
    private val today = LocalDate.of(2026, 12, 1)
    private fun input(logs: Set<LocalDate> = emptySet(), days: Map<LocalDate, DayLog> = emptyMap(), health: Map<LocalDate, HealthLog> = emptyMap()) =
        GameInput(today, logs, days, health)

    @Test fun streakCountsBackFromToday() {
        val active = (0L..4L).map { today.minusDays(it) }.toSet()
        val s = Game.streak(active, today)
        assertEquals(5, s.current); assertEquals(5, s.best); assertTrue(s.doneToday); assertFalse(s.atRisk)
    }

    @Test fun streakSurvivesUntilMidnight() {
        val active = (1L..3L).map { today.minusDays(it) }.toSet()
        val s = Game.streak(active, today)
        assertEquals(3, s.current); assertFalse(s.doneToday); assertTrue(s.atRisk)
    }

    @Test fun streakBreaksAfterAMissedDay() {
        val active = setOf(today.minusDays(2), today.minusDays(3))
        val s = Game.streak(active, today)
        assertEquals(0, s.current); assertEquals(2, s.best)
    }

    @Test fun levelsGrowQuadratically() {
        assertEquals(1, Game.levelOf(0).n)
        assertEquals(1, Game.levelOf(59).n)
        assertEquals(2, Game.levelOf(60).n)
        assertEquals(3, Game.levelOf(180).n)
        assertEquals(10, Game.levelOf(2700).n)
    }

    @Test fun dayXpRewardsRichLogs() {
        val d = today
        val g = input(
            logs = setOf(d),
            days = mapOf(d to DayLog("u", d.toString(), symptoms = listOf("cramps"), moods = listOf("happy"))),
            health = mapOf(d to HealthLog("u", d.toString(), waterMl = 500)),
        )
        assertEquals(10 + 5 * 4, Game.dayXp(d, g))
        assertEquals(0, Game.dayXp(today.minusDays(1), g))
    }

    @Test fun firstBadgeUnlocksOnFirstLog() {
        val none = Game.compute(input())
        assertFalse(none.badges.first { it.id == "first_log" }.unlocked)
        val one = Game.compute(input(logs = setOf(today)))
        assertTrue(one.badges.first { it.id == "first_log" }.unlocked)
    }

    @Test fun sevenDayStreakGivesBonusXp() {
        val logs = (0L..6L).map { today.minusDays(it) }.toSet()
        val st = Game.compute(input(logs = logs))
        assertEquals(7 * 15 + 50, st.xp)
        assertTrue(st.badges.first { it.id == "streak_7" }.unlocked)
    }

    @Test fun petGetsHungryThenSadThenSleeps() {
        val a1 = setOf(today.minusDays(1))
        assertEquals(PetMood.HUNGRY, Pet.mood(Game.streak(a1, today), a1, today))
        val a3 = setOf(today.minusDays(3))
        assertEquals(PetMood.SAD, Pet.mood(Game.streak(a3, today), a3, today))
        val a9 = setOf(today.minusDays(9))
        assertEquals(PetMood.SLEEPING, Pet.mood(Game.streak(a9, today), a9, today))
        val a0 = setOf(today)
        assertEquals(PetMood.HAPPY, Pet.mood(Game.streak(a0, today), a0, today))
    }
}
