package dev.imhamid.period.ui

import dev.imhamid.period.engine.EventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesAndNotifsTest {
    @Test
    fun `relation comes from the label she gave`() {
        assertEquals(Fa.Rel.PARTNER, Fa.relationOf(null))
        assertEquals(Fa.Rel.PARTNER, Fa.relationOf("همسر"))
        assertEquals(Fa.Rel.MOTHER, Fa.relationOf("مادر"))
        assertEquals(Fa.Rel.SISTER, Fa.relationOf("خواهر"))
        assertEquals(Fa.Rel.FRIEND, Fa.relationOf("دوست"))
        assertEquals(Fa.Rel.OTHER, Fa.relationOf("دیگر"))
    }

    @Test
    fun `a mother never gets the partner wording`() {
        val partner = Fa.notif(EventType.PERIOD_TODAY, "کوکو", false)
        val mother = Fa.supportNotif(EventType.PERIOD_TODAY, "کوکو", Fa.Rel.MOTHER)
        assertNotNull(mother)
        assertTrue(mother!!.first.contains("دخترت"))
        assertFalse(mother == partner)
        // events meant only for the partner are not sent to family or friends
        listOf(Fa.Rel.MOTHER, Fa.Rel.SISTER, Fa.Rel.FRIEND, Fa.Rel.OTHER).forEach { r ->
            assertNull(Fa.supportNotif(EventType.OVULATION, "کوکو", r))
            assertNull(Fa.supportNotif(EventType.PERIOD_LATE, "کوکو", r))
            listOf(EventType.PMS_TOMORROW, EventType.PMS_STARTS, EventType.PERIOD_SOON, EventType.PERIOD_TODAY).forEach { e ->
                assertNotNull(Fa.supportNotif(e, "کوکو", r))
            }
            (1..5).forEach { m -> assertTrue(Fa.moodNotif(m, "کوکو", false, r).first.isNotBlank()) }
        }
    }

    @Test
    fun `message sections are filled and family gets no romantic or spicy ones`() {
        val ids = listOf("love", "sad", "spicy", "fun")
        listOf(Fa.herMessageCategories, Fa.partnerMessageCategories).forEach { cats ->
            ids.forEach { id -> assertTrue(cats.any { it.id == id && it.items.isNotEmpty() }) }
            assertTrue(cats.all { c -> c.items.all { it.isNotBlank() && it.length <= 200 } })
        }
        assertTrue(Fa.supportMessageCategories.none { it.id == "love" || it.id == "spicy" })
        assertTrue(Fa.supportMessageCategories.all { it.items.isNotEmpty() })
    }
}
