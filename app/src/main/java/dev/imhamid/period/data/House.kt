package dev.imhamid.period.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** One shop entry. The same catalog.json is used by the 3D scene (assets/house) and, generated, by the SQL prices. */
@Serializable
data class HouseItem(
    val id: String,
    val name: String,
    val cat: String,
    val price: Int = 0,
    val w: Int = 0,
    val d: Int = 0,
    val kind: String = "floor",
    /** Section inside its category (e.g. "کاناپه و مبل" inside "نشیمن"); the shop groups by it. */
    val s: String = "",
) {
    /** Wall paint / floor: applied to the room instead of being placed. */
    val isTheme: Boolean get() = kind == "paint" || kind == "tile"
}

@Serializable
data class HouseCat(val id: String, val name: String)

/** A kind of room that can be built on a plot (catalog.json "rooms"; prices are checked against the SQL by HouseCatalogTest). */
@Serializable
data class RoomType(val id: String, val name: String, val price: Int = 0, val wall: String = "", val floor: String = "", val blurb: String = "", val icon: String = "")

/** Land price: [plotBase] for the second plot, then [plotStep] more for each plot you already own. */
@Serializable
data class WorldCfg(
    @SerialName("plot_base") val plotBase: Int = 400,
    @SerialName("plot_step") val plotStep: Int = 150,
    /** What it costs to merge two neighbouring plots into one (splitting them again is free). */
    @SerialName("merge_price") val mergePrice: Int = 300,
)

@Serializable
data class HouseCatalog(
    val cats: List<HouseCat> = emptyList(),
    val items: List<HouseItem> = emptyList(),
    val rooms: List<RoomType> = emptyList(),
    val world: WorldCfg = WorldCfg(),
) {
    fun item(id: String): HouseItem? = items.firstOrNull { it.id == id }
    fun room(id: String): RoomType? = rooms.firstOrNull { it.id == id }
}

/**
 * One plot of the home: its kind (`yard` = bare land, anything else = a built room) and its own wall / floor.
 * [mn] / [mw]: the wall towards the plot behind it (c, r-1) / on its left (c-1, r) is gone, the two plots are one space
 * (supabase/migrations_015_house_merge.sql).
 */
@Serializable
data class RoomState(val t: String = "yard", val wall: String? = null, val floor: String? = null, val mn: Boolean = false, val mw: Boolean = false)

/** A piece standing in the room: item id, centre of its footprint (cells) and rotation. */
@Serializable
data class Placed(val i: String, val x: Double, val z: Double, val r: Int = 0)

/** The shared home of a connected pair, as returned by the `home_*` functions (supabase/migrations_007_house.sql). */
@Serializable
data class HouseState(
    @SerialName("pair_id") val pairId: String = "",
    val you: String = "",
    val coins: Int = 0,
    val inventory: Map<String, Int> = emptyMap(),
    val layout: Map<String, Placed> = emptyMap(),
    val theme: Map<String, String> = emptyMap(),
    /** "col,row" -> plot. Empty on a server that has not run migrations_014_house_world.sql yet (then only the first room exists). */
    val rooms: Map<String, RoomState> = emptyMap(),
    val streak: Int = 0,
    @SerialName("earned_total") val earnedTotal: Int = 0,
    val version: Int = 0,
    /** What each of you did today: user id -> {login, log, msg}, plus `paid` = missions already paid. */
    val today: JsonObject = JsonObject(emptyMap()),
    val day: String = "",
    /** Only set on the answer of `home_reward`: coins that call just added. */
    val gain: Int = 0,
) {
    /** How many of [id] stand in the room right now. */
    fun placed(id: String): Int = layout.values.count { it.i == id }

    /** Owned but not placed. */
    fun spare(id: String): Int = (inventory[id] ?: 0) - placed(id)
}

class HouseMission(val id: String, val title: String, val reward: Int, val have: Int, val need: Int, val done: Boolean)
class HouseDaily(val title: String, val reward: String, val have: Int, val need: Int) {
    val done: Boolean get() = have >= need
}

private fun JsonObject.n(key: String): Int = (this[key] as? JsonPrimitive)?.intOrNull ?: 0

/** Today's shared missions with progress. The server pays them (rewards below must match supabase/migrations_008_house_tasks.sql). */
fun HouseState.missions(): List<HouseMission> {
    val mine = today[you] as? JsonObject ?: JsonObject(emptyMap())
    val others = today.filterKeys { it != "paid" && it != you }.values.mapNotNull { it as? JsonObject }
    val all = listOf(mine) + others
    val paid = (today["paid"] as? JsonArray)?.map { it.jsonPrimitive.content }?.toSet().orEmpty()
    val logs = all.filter { it.n("log") > 0 || it.n("mood") > 0 }
    val msgs = all.filter { it.n("msg") > 0 }
    // "one logs, the other sends": needs two different people
    val care = (if (logs.isNotEmpty()) 1 else 0) + (if (msgs.isNotEmpty() && (logs.isEmpty() || msgs.any { m -> logs.any { l -> l !== m } })) 1 else 0)
    return listOf(
        HouseMission("m_login", "هر دو امروز یه سر به خونه‌مون بزنید", 30, all.count { it.n("login") > 0 }.coerceAtMost(2), 2, "m_login" in paid),
        HouseMission("m_mood", "هر دو حال امروزتون رو ثبت کنید", 40, all.count { it.n("mood") > 0 }.coerceAtMost(2), 2, "m_mood" in paid),
        HouseMission("m_msg", "هر دو یه پیام یا واکنش سریع بفرستید", 30, msgs.size.coerceAtMost(2), 2, "m_msg" in paid),
        HouseMission("m_care", "یکی لاگ یا حال روز رو ثبت کنه، اون یکی پیام بفرسته", 40, care, 2, "m_care" in paid),
        HouseMission("m_decor", "هر دو امروز تو خونه چیزی بچینید یا جابه‌جا کنید", 30, all.count { it.n("decor") > 0 }.coerceAtMost(2), 2, "m_decor" in paid),
    )
}

/** Things you earn on your own today. */
fun HouseState.daily(isHer: Boolean = true): List<HouseDaily> {
    val mine = today[you] as? JsonObject ?: JsonObject(emptyMap())
    return listOfNotNull(
        HouseDaily("ورود روزانه + پاداش پشت‌سرهم‌بودن", "۲۵ تا ۵۳ سکه (هفتمین روز +۱۰۰)", mine.n("login").coerceAtMost(1), 1),
        HouseDaily("ثبت حال امروز", "۲۵ سکه", mine.n("mood").coerceAtMost(1), 1),
        if (isHer) HouseDaily("ثبت لاگ روز (پریود و علائم)", "۳۰ سکه", mine.n("log").coerceAtMost(1), 1) else null,
        HouseDaily("یه پیام یا واکنش سریع به پارتنر", "۲۰ سکه", mine.n("msg").coerceAtMost(1), 1),
        HouseDaily("چیدن یا جابه‌جا کردن یه وسیله تو خونه", "۲۰ سکه", mine.n("decor").coerceAtMost(1), 1),
    )
}
