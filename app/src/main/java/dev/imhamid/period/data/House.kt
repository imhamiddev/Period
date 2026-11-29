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
) {
    /** Wall paint / floor: applied to the room instead of being placed. */
    val isTheme: Boolean get() = kind == "paint" || kind == "tile"
}

@Serializable
data class HouseCat(val id: String, val name: String)

@Serializable
data class HouseCatalog(val cats: List<HouseCat> = emptyList(), val items: List<HouseItem> = emptyList()) {
    fun item(id: String): HouseItem? = items.firstOrNull { it.id == id }
}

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

/** Today's shared missions with progress. The server pays them (rewards below must match the SQL). */
fun HouseState.missions(): List<HouseMission> {
    val mine = today[you] as? JsonObject ?: JsonObject(emptyMap())
    val others = today.filterKeys { it != "paid" && it != you }.values.mapNotNull { it as? JsonObject }
    val all = listOf(mine) + others
    val paid = (today["paid"] as? JsonArray)?.map { it.jsonPrimitive.content }?.toSet().orEmpty()
    val logs = all.filter { it.n("log") > 0 }
    val msgs = all.filter { it.n("msg") > 0 }
    // "one logs, the other sends": needs two different people
    val care = (if (logs.isNotEmpty()) 1 else 0) + (if (msgs.isNotEmpty() && (logs.isEmpty() || msgs.any { m -> logs.any { l -> l !== m } })) 1 else 0)
    return listOf(
        HouseMission("m_login", "هر دو امروز یه سر به خونه‌مون بزنید", 12, all.count { it.n("login") > 0 }.coerceAtMost(2), 2, "m_login" in paid),
        HouseMission("m_msg", "هر دو یه پیام یا واکنش سریع بفرستید", 15, msgs.size.coerceAtMost(2), 2, "m_msg" in paid),
        HouseMission("m_care", "یکی لاگ روز رو ثبت کنه، اون یکی پیام بفرسته", 20, care, 2, "m_care" in paid),
    )
}

/** Things you earn on your own today. */
fun HouseState.daily(): List<HouseDaily> {
    val mine = today[you] as? JsonObject ?: JsonObject(emptyMap())
    return listOf(
        HouseDaily("ورود روزانه + پاداش پشت‌سرهم‌بودن", "۱۰ تا ۲۴ سکه", mine.n("login").coerceAtMost(1), 1),
        HouseDaily("ثبت لاگ و حال امروز", "۶ سکه", mine.n("log").coerceAtMost(1), 1),
        HouseDaily("پیام یا واکنش سریع به پارتنر", "۲ سکه برای هر کدوم", mine.n("msg").coerceAtMost(5), 5),
    )
}
