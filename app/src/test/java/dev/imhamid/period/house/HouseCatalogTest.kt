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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

    @Test
    fun `merge migration prices match the catalog`() {
        val sql = module("../supabase/migrations_015_house_merge.sql").readText()
        val rows = Regex("""\('([a-z0-9_]+)', (\d+), '([a-z]+)'\)""").findAll(sql).associate { it.groupValues[1] to (it.groupValues[2].toInt() to it.groupValues[3]) }
        catalog.items.forEach {
            assertEquals("${it.id}: run python3 supabase/gen_house_sql.py", it.price to it.kind, rows[it.id])
        }
        assertTrue("land price in the sql", sql.contains("price := ${catalog.world.plotBase} + ${catalog.world.plotStep} * greatest(cnt - 1, 0)"))
        assertTrue("merge price in the sql", sql.contains("coins - ${catalog.world.mergePrice}"))
    }

    @Test
    fun `the game is hard - nothing is cheap`() {
        // nothing but the free styles costs less than 30, a room at least 400 and land is expensive
        catalog.items.filter { it.price > 0 }.forEach { assertTrue("${it.id}: ${it.price}", it.price >= 30) }
        catalog.rooms.forEach { assertTrue("${it.id}: ${it.price}", it.price >= 400) }
        assertTrue(catalog.world.plotBase >= 400)
        assertTrue(catalog.world.mergePrice >= 300)
    }

    @Test
    fun `every sprite listed has its four pictures and its base exists in the catalog`() {
        val root = Json.parseToJsonElement(module("src/main/assets/house/sprites/sprites.json").readText()).jsonObject
        val bases = root.getValue("bases").jsonObject
        val catBases = Json.parseToJsonElement(module("src/main/assets/house/catalog.json").readText()).jsonObject
            .getValue("items").jsonArray.mapNotNull { it.jsonObject["b"]?.jsonPrimitive?.content }.toSet()
        assertTrue(bases.isNotEmpty())
        bases.forEach { (b, e) ->
            assertTrue("$b is not a base of the catalog", b in catBases)
            e.jsonObject.getValue("r").jsonObject.keys.forEach { r ->
                assertTrue("$b $r: picture missing", module("src/main/assets/house/sprites/${b}_$r.png").exists())
            }
            assertEquals("$b: four rotations", 4, e.jsonObject.getValue("r").jsonObject.size)
        }
    }

    @Test
    fun `room types point at free styles that exist`() {
        val need = setOf("hall", "room", "bedroom", "bath", "toilet", "kitchen")
        assertTrue("missing room types", catalog.rooms.map { it.id }.containsAll(need))
        assertEquals(catalog.rooms.size, catalog.rooms.map { it.id }.toSet().size)
        catalog.rooms.forEach { r ->
            assertTrue("${r.id}: price", r.price > 0)
            val wall = catalog.item(r.wall); val floor = catalog.item(r.floor)
            assertEquals("${r.id}: wall ${r.wall}", "paint", wall?.kind)
            assertEquals("${r.id}: floor ${r.floor}", "tile", floor?.kind)
            assertEquals("${r.id}: default wall is free", 0, wall?.price)
            assertEquals("${r.id}: default floor is free", 0, floor?.price)
        }
    }

    @Test
    fun `every piece is drawn by a recipe or by a hand drawn base of the first shop`() {
        val root = Json.parseToJsonElement(module("src/main/assets/house/catalog.json").readText()).jsonObject
        val recipes = root.getValue("recipes").jsonObject
        val handDrawn = Json.parseToJsonElement(module("../supabase/house_catalog_base.json").readText()).jsonObject
            .getValue("items").jsonArray.mapNotNull { (it as JsonObject)["b"]?.jsonPrimitive?.content }.toSet()
        val sprites = Json.parseToJsonElement(module("src/main/assets/house/sprites/sprites.json").readText()).jsonObject.getValue("bases").jsonObject.keys
        root.getValue("items").jsonArray.map { it.jsonObject }.filter { it.getValue("kind").jsonPrimitive.content in setOf("floor", "rug", "wall") }.forEach {
            val b = it.getValue("b").jsonPrimitive.content
            assertTrue("${it.getValue("id")}: base $b has no recipe, no 3D sprite and is not hand drawn", b in recipes || b in handDrawn || b in sprites)
        }
        recipes.forEach { (k, v) ->
            val parts = v.jsonObject.getValue("p") as JsonArray
            assertTrue("$k: empty recipe", parts.isNotEmpty())
        }
        assertTrue("the shop should be big", catalog.items.size >= 500)
        assertTrue(catalog.cats.size >= 15)
    }

    @Test
    fun `migration 014 carries every price, the room types and the land price`() {
        val sql = module("../supabase/migrations_014_house_world.sql").readText()
        val rows = Regex("""\('([a-z0-9_]+)', (\d+), '([a-z]+)'\)""").findAll(sql).associate { it.groupValues[1] to (it.groupValues[2].toInt() to it.groupValues[3]) }
        catalog.items.forEach { assertEquals("${it.id}: run python3 supabase/gen_house_sql.py", it.price to it.kind, rows[it.id]) }
        catalog.rooms.forEach { r ->
            assertTrue("${r.id}: room type row", sql.contains("('${r.id}', ${r.price}, '${r.wall}', '${r.floor}')"))
        }
        assertTrue("land price", sql.contains("price := ${catalog.world.plotBase} + ${catalog.world.plotStep} * greatest(cnt - 1, 0)"))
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
        assertTrue("a server without migration 014 has no rooms", st.rooms.isEmpty())
    }

    @Test
    fun `server answer with rooms parses`() {
        val json = sample.replace("\"theme\":", "\"rooms\":{\"0,0\":{\"t\":\"hall\",\"wall\":\"wall_cream\",\"floor\":\"floor_wood\"},\"1,0\":{\"t\":\"yard\"}},\"theme\":")
        val st = Api.json.decodeFromString(HouseState.serializer(), json)
        assertEquals(2, st.rooms.size)
        assertEquals("yard", st.rooms.getValue("1,0").t)
        assertEquals("wall_cream", st.rooms.getValue("0,0").wall)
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
