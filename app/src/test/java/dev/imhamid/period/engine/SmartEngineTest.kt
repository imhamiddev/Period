package dev.imhamid.period.engine

import dev.imhamid.period.data.DayLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SmartEngineTest {
    private fun d(m: Int, day: Int) = LocalDate.of(2026, m, day)
    private fun bleed(vararg starts: LocalDate) = starts.flatMap { s -> (0 until 5).map { s.plusDays(it.toLong()) } }

    // ---------------------------------------------------------------- cleaning
    @Test fun `an unlogged period splits one double-length cycle in two`() {
        val c = CycleStats.clean(listOf(28, 28, 56, 28))
        assertEquals(listOf(28, 28, 28, 28, 28), c.lengths)
        assertEquals(1, c.split)
    }

    @Test fun `a one-off far from the median is left out`() {
        val c = CycleStats.clean(listOf(28, 29, 27, 28, 45))
        assertEquals(listOf(28, 29, 27, 28), c.lengths)
        assertEquals(1, c.removed)
    }

    @Test fun `fewer than three cycles are never touched`() {
        assertEquals(listOf(20, 45), CycleStats.clean(listOf(20, 45)).lengths)
    }

    @Test fun `one long cycle no longer drags the prediction`() {
        val log = bleed(d(1, 1), d(1, 29), d(2, 26), d(3, 26), d(4, 23), d(6, 7)) // 28,28,28,28,45
        val e = CycleEngine(d(6, 10), log)
        assertEquals(28, e.predictedCycle)
        assertEquals(1, e.cleaned.removed)
    }

    // ---------------------------------------------------------------- models and backtest
    @Test fun `steady cycles keep the default model with zero error`() {
        val r = Backtest.run(List(8) { 28 }, 28)!!
        assertEquals(PredModel.WEIGHTED, r.best)
        assertEquals(0.0, r.mae, 0.0001)
        assertEquals(100, r.within1)
    }

    @Test fun `a trend is followed by a model that reacts faster`() {
        val r = Backtest.run(listOf(26, 27, 28, 29, 30, 31, 32, 33), 28)!!
        assertEquals(PredModel.LAST, r.best)
        assertTrue(r.mae < r.maeWeighted)
    }

    @Test fun `backtest needs five cycles`() {
        assertNull(Backtest.run(listOf(28, 28, 28, 28), 28))
    }

    // ---------------------------------------------------------------- temperature -> ovulation
    private fun temps() = (6..15).associate { d(1, it) to 36.3 } + (16..20).associate { d(1, it) to 36.7 }

    @Test fun `a sustained rise marks ovulation the day before it`() {
        assertEquals(d(1, 15), Learner.detectOvulation(temps(), d(1, 1), d(1, 29)))
    }

    @Test fun `flat temperatures give no ovulation`() {
        val flat = (6..20).associate { d(1, it) to 36.4 }
        assertNull(Learner.detectOvulation(flat, d(1, 1), d(1, 29)))
    }

    @Test fun `luteal length is measured from ovulation to the next period`() {
        val est = Learner.ovulations(listOf(d(1, 1), d(1, 29)), temps(), d(2, 3))
        assertEquals(14, est.first().luteal)
    }

    @Test fun `personal luteal is smoothed towards fourteen`() {
        val e = listOf(
            Learner.OvEstimate(d(1, 1), d(1, 15), 12), Learner.OvEstimate(d(2, 1), d(2, 15), 12),
        )
        assertEquals(13, Learner.personalLuteal(e)!!.days)
        assertNull(Learner.personalLuteal(e.take(1)))
    }

    @Test fun `a confirmed ovulation moves the predicted period`() {
        val log = bleed(d(1, 1))
        val plain = CycleEngine(d(1, 20), log)
        val hinted = CycleEngine(d(1, 20), log, ovulationHint = d(1, 17))
        assertEquals(d(1, 29), plain.nextPeriod)
        assertEquals(d(1, 31), hinted.nextPeriod)
        assertEquals(d(1, 17), hinted.segmentFor(d(1, 20))!!.ovulation)
    }

    // ---------------------------------------------------------------- personal PMS and patterns
    private fun pmsDays(vararg nexts: LocalDate): Map<LocalDate, DayLog> {
        val m = HashMap<LocalDate, DayLog>()
        for (n in nexts) {
            for (k in 1..4) m[n.minusDays(k.toLong())] = DayLog("u", n.minusDays(k.toLong()).toString(), symptoms = listOf("mood_changes"))
            for (k in 5..8) m[n.minusDays(k.toLong())] = DayLog("u", n.minusDays(k.toLong()).toString(), symptoms = listOf("headache"))
        }
        return m
    }

    @Test fun `pms length is learned from three cycles`() {
        val starts = listOf(d(1, 1), d(1, 29), d(2, 26), d(3, 26))
        val l = Learner.personalPms(starts, pmsDays(d(1, 29), d(2, 26), d(3, 26)))
        assertNotNull(l)
        assertEquals(4, l!!.days)
        assertEquals(3, l.cycles)
    }

    @Test fun `pms is not guessed from two cycles`() {
        val starts = listOf(d(1, 1), d(1, 29), d(2, 26))
        assertNull(Learner.personalPms(starts, pmsDays(d(1, 29), d(2, 26))))
    }

    @Test fun `a symptom that repeats before the period becomes a pattern`() {
        val starts = listOf(d(1, 1), d(1, 29), d(2, 26), d(3, 26))
        val p = Learner.patterns(starts, pmsDays(d(1, 29), d(2, 26), d(3, 26)), d(4, 21), d(4, 23))
        assertEquals("mood_changes", p.first().id)
        assertEquals(100, p.first().pct)
        assertEquals(3, p.first().cycles)
    }

    @Test fun `too little history gives no pattern`() {
        val starts = listOf(d(1, 1), d(1, 29))
        assertTrue(Learner.patterns(starts, pmsDays(d(1, 29)), d(2, 24), d(2, 26)).isEmpty())
    }

    // ---------------------------------------------------------------- smart start
    @Test fun `teenagers start longer and less regular`() {
        val p = Learner.agePrior(17)!!
        assertEquals(30, p.cycle)
        assertEquals(2, p.regularity)
        assertEquals(28, Learner.agePrior(30)!!.cycle)
        assertNull(Learner.agePrior(null))
    }
}
