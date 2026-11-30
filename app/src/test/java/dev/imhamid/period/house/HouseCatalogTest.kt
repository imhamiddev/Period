package dev.imhamid.period.house

import dev.imhamid.period.data.Api
import dev.imhamid.period.data.HouseCatalog
import dev.imhamid.period.data.HouseState
import dev.imhamid.period.data.daily
import dev.imhamid.period.data.missions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HouseCatalogTest {
    private fun module(path: String): File {
        // gradle runs unit tests from the module dir (app/); be tolerant if it is the repo root
        val a = File(path)
        return if (a.exists()) a else File("app/$path")
    }

    private val catalog: HouseCatalog by lazy {
        Api.json.decodeFromString(HouseCatalog.serializer(), module("src/main/assets/house/catalog.json").readText())
    }

    @Test
    fun `catalog items are well formed`() {
        val ids = catalog.items.map { it.id }
        assertEquals("duplicate ids", ids.size, ids.toSet().size)
        val cats = catalog.cats.map { it.id }.toSet()
        catalog.items.forEach {
            assertTrue("${it.id}: unknown category ${it.cat}", it.cat in cats)
            assertTrue("${it.id}: bad kind ${it.kind}", it.kind in setOf("floor", "rug", "wall", "paint", "tile"))
            assertTrue("${it.id}: negative price", it.price >= 0)
            if (!it.isTheme) assertTrue("${it.id}: needs a footprint", it.w in 1..8 && (it.kind == "wall" || it.d in 1..8))
        }
        // the two free styles every home starts with
        assertEquals(0, catalog.item("wall_cream")?.price)
        assertEquals(0, catalog.item("floor_wood")?.price)
    }

    @Test
    fun `sql prices match the catalog`() {
        val sql = module("../supabase/migrations_007_house.sql").readText()
        val rows = Regex("""\('([a-z0-9_]+)', (\d+), '([a-z]+)'\)""").findAll(sql).associate { it.groupValues[1] to (it.groupValues[2].toInt() to it.groupValues[3]) }
        assertEquals("run: python3 supabase/gen_house_sql.py", catalog.items.size, rows.size)
        catalog.items.forEach {
            assertEquals("${it.id}: run python3 supabase/gen_house_sql.py", it.price to it.kind, rows[it.id])
        }
    }

    // a real answer of home_reward / home_get (captured from Postgres 16 with the migration applied)
    private val sample = """
        {"day":"2026-11-29","you":"11111111-1111-1111-1111-111111111111","coins":237,"gain":22,"streak":1,"version":12,"earned_total":87,
         "pair_id":"b87fa97d-fd00-48e8-a2d3-ded57f3e3c16","theme":{"wall":"wall_cream","floor":"floor_wood"},
         "inventory":{"sofa_pink":1,"plant_small":1},
         "layout":{"st1":{"i":"sofa_pink","r":0,"x":3.5,"z":0.5},"st3":{"i":"plant_small","r":0,"x":6.5,"z":0.5}},
         "today":{"paid":["m_login"],"11111111-1111-1111-1111-111111111111":{"log":1,"msg":1,"login":1},"22222222-2222-2222-2222-222222222222":{"msg":1,"login":1,"mood":1}}}
    """.trimIndent()

    @Test
    fun `server answer parses`() {
        val st = Api.json.decodeFromString(HouseState.serializer(), sample)
        assertEquals(237, st.coins)
        assertEquals(22, st.gain)
        assertEquals(2, st.layout.size)
        assertEquals(3.5, st.layout["st1"]!!.x, 0.0)
        assertEquals(1, st.placed("sofa_pink"))
        assertEquals(0, st.spare("sofa_pink"))
    }

    @Test
    fun `missions follow what each of you did`() {
        val st = Api.json.decodeFromString(HouseState.serializer(), sample)
        val m = st.missions().associateBy { it.id }
        assertTrue(m.getValue("m_login").done)          // paid by the server
        assertEquals(2, m.getValue("m_login").have)
        assertFalse(m.getValue("m_msg").done)           // both sent, but not paid in this sample
        assertEquals(2, m.getValue("m_msg").have)
        assertEquals(2, m.getValue("m_care").have)      // she logged, he sent
        val d = st.daily()
        assertTrue(d[0].done && d[2].done && d[3].done) // login, log and one message are done for her
        assertFalse(d[1].done)                          // she has not logged a mood yet
        assertEquals(1, m.getValue("m_mood").have)      // only he did
    }
}
