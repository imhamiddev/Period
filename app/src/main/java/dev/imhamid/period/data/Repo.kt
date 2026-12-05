package dev.imhamid.period.data

import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate

class Repo(private val store: SessionStore) {
    private val json = Api.json
    private val uid: String get() = store.uid ?: throw ApiException(401, "وارد نشدی")

    private companion object {
        /** One lock for every Repo instance in the process. */
        val refreshLock = Mutex()
    }

    // ------------------------------------------------------------------ auth
    suspend fun signUp(email: String, password: String): AuthResponse {
        val body = buildJsonObject { put("email", email); put("password", password) }.toString()
        val r = json.decodeFromString<AuthResponse>(Api.raw("POST", "/auth/v1/signup", body))
        if (r.accessToken == null) throw ApiException(0, "تایید ایمیل در Supabase فعاله؛ غیرفعالش کن")
        store.save(r)
        return r
    }

    suspend fun signIn(email: String, password: String): AuthResponse {
        val body = buildJsonObject { put("email", email); put("password", password) }.toString()
        val r = json.decodeFromString<AuthResponse>(Api.raw("POST", "/auth/v1/token?grant_type=password", body))
        store.save(r)
        return r
    }

    /**
     * Gets a new access token. All callers (UI, background worker, live service) go through one lock: refresh
     * tokens rotate, so two simultaneous refreshes would burn the token and sign her out.
     * [usedToken] is the access token the failed call was made with; if it already changed, somebody else refreshed.
     */
    private suspend fun refresh(usedToken: String?): Boolean = refreshLock.withLock {
        val current = store.access
        if (current != null && current != usedToken) return@withLock true
        val rt = store.refresh ?: return@withLock false
        try {
            val body = buildJsonObject { put("refresh_token", rt) }.toString()
            val r = json.decodeFromString<AuthResponse>(Api.raw("POST", "/auth/v1/token?grant_type=refresh_token", body))
            store.save(r)
            true
        } catch (e: ApiException) {
            // Only a definitive "this refresh token is dead" ends the session, and even then the offline copy and the
            // queue of unsent changes are kept. Offline errors, 5xx, rate limits etc. just fail this one call.
            if (isDeadRefreshToken(e)) store.invalidateSession()
            false
        }
    }

    private fun isDeadRefreshToken(e: ApiException): Boolean {
        if (e.code != 400 && e.code != 401 && e.code != 403) return false
        val m = e.message.orEmpty()
        return m.contains("refresh token", true) || m.contains("invalid_grant", true) || m.contains("session", true)
    }

    fun signOut() = store.clear()

    /** Authenticated call with one automatic token refresh. */
    private suspend fun authed(method: String, path: String, body: String? = null, headers: Map<String, String> = emptyMap()): String {
        val used = store.access
        return try {
            Api.raw(method, path, body, used, headers)
        } catch (e: ApiException) {
            if ((e.code == 401 || e.code == 403) && refresh(used)) Api.raw(method, path, body, store.access, headers) else throw e
        }
    }

    // ------------------------------------------------------------------ profile
    suspend fun myProfile(): Profile {
        val s = authed("GET", "/rest/v1/profiles?id=eq.$uid&select=*")
        return json.decodeFromString(ListSerializer(Profile.serializer()), s).firstOrNull()
            ?: throw ApiException(404, "پروفایل پیدا نشد؛ schema.sql رو اجرا کردی؟")
    }

    suspend fun updateProfile(fields: JsonObject) {
        authed("PATCH", "/rest/v1/profiles?id=eq.$uid", fields.toString(), mapOf("Prefer" to "return=minimal"))
    }

    suspend fun updateProfile(block: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) =
        updateProfile(buildJsonObject(block))

    private suspend fun profilesIn(ids: Collection<String>): Map<String, Profile> {
        if (ids.isEmpty()) return emptyMap()
        val s = authed("GET", "/rest/v1/profiles?id=in.(${ids.joinToString(",")})&select=*")
        return json.decodeFromString(ListSerializer(Profile.serializer()), s).associateBy { it.id }
    }

    // ------------------------------------------------------------------ logs
    suspend fun logs(userId: String): Set<LocalDate> {
        val s = authed("GET", "/rest/v1/period_logs?user_id=eq.$userId&select=day&order=day.asc&limit=3000")
        return json.decodeFromString(ListSerializer(LogRow.serializer()), s).map { LocalDate.parse(it.day) }.toSet()
    }

    suspend fun setDay(day: LocalDate, on: Boolean) {
        if (on) {
            val body = buildJsonObject { put("user_id", uid); put("day", day.toString()) }.toString()
            authed("POST", "/rest/v1/period_logs?on_conflict=user_id,day", body,
                mapOf("Prefer" to "resolution=ignore-duplicates,return=minimal"))
        } else {
            authed("DELETE", "/rest/v1/period_logs?user_id=eq.$uid&day=eq.$day")
        }
    }

    suspend fun addDays(days: List<LocalDate>) {
        if (days.isEmpty()) return
        val arr = days.joinToString(",", "[", "]") { """{"user_id":"$uid","day":"$it"}""" }
        authed("POST", "/rest/v1/period_logs?on_conflict=user_id,day", arr,
            mapOf("Prefer" to "resolution=ignore-duplicates,return=minimal"))
    }

    // ------------------------------------------------------------------ pairing
    suspend fun pairs(): List<PairRow> {
        val s = authed("GET", "/rest/v1/pairs?select=*&or=(her_id.eq.$uid,partner_id.eq.$uid)")
        return json.decodeFromString(ListSerializer(PairRow.serializer()), s)
    }

    suspend fun requestPair(code: String) {
        val body = buildJsonObject { put("p_code", code.trim().uppercase()) }.toString()
        // the function answers with a status text (see supabase/migrations_005_security.sql)
        val status = authed("POST", "/rest/v1/rpc/request_pair_v2", body).trim().trim('"')
        if (status != "ok") throw ApiException(400, Api.friendly(status))
    }

    suspend fun approve(pairId: String) {
        authed("PATCH", "/rest/v1/pairs?id=eq.$pairId", """{"status":"active"}""", mapOf("Prefer" to "return=minimal"))
    }

    suspend fun setPairLabel(pairId: String, label: String) {
        val b = buildJsonObject { put("label", label) }.toString()
        authed("PATCH", "/rest/v1/pairs?id=eq.$pairId", b, mapOf("Prefer" to "return=minimal"))
    }

    suspend fun removePair(pairId: String) {
        authed("DELETE", "/rest/v1/pairs?id=eq.$pairId")
    }

    // ------------------------------------------------------------------ mood / messages
    suspend fun dayLogs(userId: String): Map<LocalDate, DayLog> {
        val s = authed("GET", "/rest/v1/daily_logs?user_id=eq.$userId&select=*&order=day.desc&limit=400")
        return json.decodeFromString(ListSerializer(DayLog.serializer()), s).associateBy { LocalDate.parse(it.day) }
    }

    // ------------------------------------------------------------------ body profile + health log
    // Shared with her connected partner: health_profile / health_logs. Only hers: private_profile / private_logs.
    @Serializable private class PrivateProfileRow(
        @SerialName("birth_date") val birthDate: String? = null,
        val gender: String = "female",
        val phone: String? = null,
    )

    @Serializable private class HealthProfileRow(
        @SerialName("height_cm") val heightCm: Double? = null,
        @SerialName("weight_kg") val weightKg: Double? = null,
        @SerialName("water_goal_ml") val waterGoalMl: Int = 2400,
        @SerialName("cup_ml") val cupMl: Int = 200,
    )

    @Serializable private class HealthLogRow(
        val day: String,
        @SerialName("weight_kg") val weightKg: Double? = null,
        @SerialName("temperature_c") val temperatureC: Double? = null,
        @SerialName("water_ml") val waterMl: Int? = null,
    )

    @Serializable private class PrivateLogRow(val day: String, val medicines: List<String> = emptyList(), val note: String? = null)

    suspend fun body(userId: String = uid): Body? {
        val hp = try {
            json.decodeFromString(ListSerializer(HealthProfileRow.serializer()), authed("GET", "/rest/v1/health_profile?user_id=eq.$userId&select=*")).firstOrNull()
        } catch (e: ApiException) {
            if (e.code == -1 || e.code == 401) throw e else null // table not created yet
        }
        val pp = if (userId == uid) json.decodeFromString(ListSerializer(PrivateProfileRow.serializer()), authed("GET", "/rest/v1/private_profile?user_id=eq.$userId&select=*")).firstOrNull() else null
        if (hp == null && pp == null) return null
        return Body(userId, pp?.birthDate, hp?.heightCm, hp?.weightKg, pp?.gender ?: "female", pp?.phone, hp?.waterGoalMl ?: 2400, hp?.cupMl ?: 200)
    }

    suspend fun upsertBody(b: Body) {
        val prefer = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
        authed("POST", "/rest/v1/private_profile?on_conflict=user_id",
            buildJsonObject { put("user_id", uid); put("birth_date", b.birthDate); put("gender", b.gender); put("phone", b.phone) }.toString(), prefer)
        try {
            authed("POST", "/rest/v1/health_profile?on_conflict=user_id",
                buildJsonObject { put("user_id", uid); put("height_cm", b.heightCm); put("weight_kg", b.weightKg); put("water_goal_ml", b.waterGoalMl); put("cup_ml", b.cupMl) }.toString(), prefer)
        } catch (e: ApiException) {
            // The health_profile table comes from migrations_006: when it is missing the rest of the setup must still work
            // (height / weight stay on the phone until the SQL is run) instead of blocking the whole queue with an error.
            if (e.code != 404 && !(e.message.orEmpty().contains("health_profile", true) || e.message.orEmpty().contains("migrations", true))) throw e
        }
    }

    suspend fun healthLogs(userId: String = uid): Map<LocalDate, HealthLog> {
        val shared = json.decodeFromString(ListSerializer(HealthLogRow.serializer()), authed("GET", "/rest/v1/health_logs?user_id=eq.$userId&select=*&order=day.desc&limit=800"))
        val priv = if (userId == uid) json.decodeFromString(ListSerializer(PrivateLogRow.serializer()), authed("GET", "/rest/v1/private_logs?user_id=eq.$userId&select=*&order=day.desc&limit=800")).associateBy { it.day } else emptyMap()
        val out = mutableMapOf<LocalDate, HealthLog>()
        shared.forEach { r -> out[LocalDate.parse(r.day)] = HealthLog(userId, r.day, priv[r.day]?.medicines.orEmpty(), priv[r.day]?.note, r.weightKg, r.temperatureC, r.waterMl) }
        priv.values.forEach { r -> val d = LocalDate.parse(r.day); if (d !in out) out[d] = HealthLog(userId, r.day, r.medicines, r.note) }
        return out
    }

    suspend fun upsertHealth(h: HealthLog) {
        val prefer = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
        authed("POST", "/rest/v1/health_logs?on_conflict=user_id,day",
            buildJsonObject { put("user_id", uid); put("day", h.day); put("weight_kg", h.weightKg); put("temperature_c", h.temperatureC); put("water_ml", h.waterMl) }.toString(), prefer)
        authed("POST", "/rest/v1/private_logs?on_conflict=user_id,day",
            buildJsonObject { put("user_id", uid); put("day", h.day); put("medicines", buildJsonArray { h.medicines.forEach { add(it) } }); put("note", h.note) }.toString(), prefer)
    }

    // ------------------------------------------------------------------ password reset (email code) / change
    suspend fun requestReset(email: String) {
        Api.raw("POST", "/auth/v1/recover", buildJsonObject { put("email", email.trim()) }.toString())
    }

    /** Checks the 6-digit code from the e-mail; on success the user is signed in (so the new password can be set). */
    suspend fun verifyResetCode(email: String, code: String) {
        val body = buildJsonObject { put("type", "recovery"); put("email", email.trim()); put("token", code.trim()) }.toString()
        val r = json.decodeFromString<AuthResponse>(Api.raw("POST", "/auth/v1/verify", body))
        if (r.accessToken == null) throw ApiException(400, "کد درست نیست")
        store.save(r)
    }

    suspend fun changePassword(newPassword: String) {
        authed("PUT", "/auth/v1/user", buildJsonObject { put("password", newPassword) }.toString())
    }

    suspend fun messages(): List<Message> {
        // messages live for 7 days (the server purges them too; this keeps the app consistent before it does)
        val since = java.time.Instant.now().minus(7, java.time.temporal.ChronoUnit.DAYS).toString()
        val s = authed("GET", "/rest/v1/messages?select=*&created_at=gte.$since&order=created_at.desc&limit=200")
        return json.decodeFromString(ListSerializer(Message.serializer()), s)
    }

    suspend fun upsertDayLog(d: DayLog) {
        authed("POST", "/rest/v1/daily_logs?on_conflict=user_id,day", json.encodeToString(DayLog.serializer(), d),
            mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
    }

    suspend fun sendMessage(pairId: String, toId: String, body: String) {
        val b = buildJsonObject {
            put("pair_id", pairId); put("from_id", uid); put("to_id", toId); put("kind", "quick"); put("body", body)
        }.toString()
        authed("POST", "/rest/v1/messages", b, mapOf("Prefer" to "return=minimal"))
    }

    suspend fun markRead(ids: List<String>) {
        if (ids.isEmpty()) return
        val b = buildJsonObject { put("read_at", java.time.Instant.now().toString()) }.toString()
        authed("PATCH", "/rest/v1/messages?id=in.(${ids.joinToString(",")})", b, mapOf("Prefer" to "return=minimal"))
    }

    // ------------------------------------------------------------------ snapshot (shared by UI + worker)
    suspend fun snapshot(): Snapshot {
        val me = myProfile()
        val pairs = pairs()
        val ids = pairs.map { if (me.role == "her") it.partnerId else it.herId }.distinct()
        val others = profilesIn(ids)
        return when (me.role) {
            "her" -> {
                val base = Snapshot(me, pairs, others, me, logs(me.id)).extras()
                val pid = pairs.firstOrNull { it.status == "active" }?.partnerId
                if (pid == null) base else base.with(partnerDays = optional<Map<LocalDate, DayLog>>(emptyMap()) { dayLogs(pid) })
            }
            "partner" -> {
                val active = pairs.firstOrNull { it.status == "active" }
                val owner = active?.let { others[it.herId] }
                val logs = if (owner != null) optional<Set<LocalDate>>(emptySet()) { logs(owner.id) } else emptySet()
                val base = Snapshot(me, pairs, others, owner, logs).extras()
                base.with(partnerDays = optional<Map<LocalDate, DayLog>>(emptyMap()) { dayLogs(me.id) })
            }
            else -> Snapshot(me, pairs, others, null, emptySet())
        }
    }

    /** Optional data (tolerates a missing migration). */
    /** Optional parts of the snapshot: a real failure falls back to [default], but "offline" is passed on. */
    private suspend fun <T> optional(default: T, block: suspend () -> T): T = try {
        block()
    } catch (e: ApiException) {
        if (e.code == -1) throw e else default
    } catch (e: Exception) {
        default
    }

    private suspend fun Snapshot.extras(): Snapshot {
        val oid = owner?.id
        val d = if (oid != null) optional<Map<LocalDate, DayLog>>(emptyMap()) { dayLogs(oid) } else emptyMap()
        val m = optional<List<Message>>(emptyList()) { messages() }
        if (oid == null) return with(days = d, inbox = m)
        // her own data, or (for a partner) what she shares: height/weight/water and the daily health log
        val b = optional<Body?>(null) { body(oid) }
        val h = optional<Map<LocalDate, HealthLog>>(emptyMap()) { healthLogs(oid) }
        return with(days = d, inbox = m, body = b, health = h)
    }

    // ------------------------------------------------------------------ خونه‌مون (supabase/migrations_007_house.sql)
    private suspend fun houseRpc(fn: String, extra: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}): HouseState {
        val body = buildJsonObject { put("p_day", LocalDate.now().toString()); extra() }.toString()
        return json.decodeFromString(HouseState.serializer(), authed("POST", "/rest/v1/rpc/$fn", body))
    }

    suspend fun houseGet() = houseRpc("home_get")
    /** kind: login | log | mood | msg | decor. The server decides how many coins that is worth. */
    suspend fun houseReward(kind: String) = houseRpc("home_reward") { put("p_kind", kind) }
    suspend fun houseBuy(item: String) = houseRpc("home_buy") { put("p_item", item) }
    suspend fun houseSell(item: String) = houseRpc("home_sell") { put("p_item", item) }
    suspend fun houseTheme(item: String) = houseRpc("home_theme") { put("p_item", item) }
    suspend fun houseRemove(uid: String) = houseRpc("home_remove") { put("p_uid", uid) }
    // ---- bigger home (supabase/migrations_014_house_world.sql)
    suspend fun housePlotBuy(room: String) = houseRpc("home_plot_buy") { put("p_room", room) }
    suspend fun houseBuild(room: String, type: String) = houseRpc("home_room_build") { put("p_room", room); put("p_type", type) }
    /** Merge (on = true, costs coins) or split (free) the wall of plot [room] on [side] (0 = back, 1 = left). migrations_015_house_merge.sql */
    suspend fun houseMerge(room: String, side: Int, on: Boolean) = houseRpc("home_merge") { put("p_room", room); put("p_side", side); put("p_on", on) }
    suspend fun houseThemeRoom(room: String, item: String) = houseRpc("home_theme_room") { put("p_room", room); put("p_item", item) }
    suspend fun housePut(uid: String, item: String, x: Double, z: Double, r: Int) = houseRpc("home_put") {
        put("p_uid", uid); put("p_item", item); put("p_x", x); put("p_z", z); put("p_r", r)
    }


    // ------------------------------------------------------------------ app status, error log, owner notifications
    private fun rpc(vararg kv: Pair<String, Any?>): String = buildJsonObject {
        kv.forEach { (k, v) ->
            when (v) {
                null -> put(k, kotlinx.serialization.json.JsonNull)
                is String -> put(k, v)
                is Boolean -> put(k, v)
                is Int -> put(k, v)
                else -> put(k, v.toString())
            }
        }
    }.toString()

    private suspend fun call(fn: String, body: String): String =
        if (store.signedIn) authed("POST", "/rest/v1/rpc/$fn", body) else Api.raw("POST", "/rest/v1/rpc/$fn", body)

    suspend fun appStatus(): AppStatus = json.decodeFromString(AppStatus.serializer(), call("app_status", "{}"))

    suspend fun logError(place: String, message: String, version: String?, device: String?, email: String?) {
        call("log_error", rpc("p_place" to place, "p_message" to message, "p_version" to version, "p_device" to device, "p_email" to email))
    }

    /** Notifications the owner sent to everyone or to this account, newer than [sinceIso]. */
    suspend fun adminInbox(sinceIso: String): List<InboxNotif> {
        val s = authed("GET", "/rest/v1/admin_notifs?select=id,title,body,created_at&created_at=gt.$sinceIso&order=id.asc&limit=20")
        return json.decodeFromString(ListSerializer(InboxNotif.serializer()), s)
    }

    // ------------------------------------------------------------------ owner panel (every function re-checks is_admin() on the server)
    suspend fun adminStats(): AdminStats = json.decodeFromString(AdminStats.serializer(), call("admin_stats", "{}"))

    suspend fun adminUsers(search: String?, limit: Int, offset: Int): List<AdminUserRow> = json.decodeFromString(
        ListSerializer(AdminUserRow.serializer()), call("admin_users", rpc("p_search" to search, "p_limit" to limit, "p_offset" to offset)),
    )

    suspend fun adminUser(id: String): AdminUserFull = json.decodeFromString(AdminUserFull.serializer(), call("admin_user", rpc("p_id" to id)))

    suspend fun adminSetEnabled(enabled: Boolean, message: String?) { call("admin_set_enabled", rpc("p_enabled" to enabled, "p_message" to message)) }

    suspend fun adminBlock(id: String, blocked: Boolean, reason: String?) { call("admin_block", rpc("p_id" to id, "p_blocked" to blocked, "p_reason" to reason)) }

    suspend fun adminCoins(id: String, delta: Int): Int = call("admin_coins", rpc("p_id" to id, "p_delta" to delta)).trim().toIntOrNull() ?: 0

    suspend fun adminSendNotif(to: String?, title: String, body: String) { call("admin_send_notif", rpc("p_to" to to, "p_title" to title, "p_body" to body)) }

    suspend fun adminRecentNotifs(): List<SentNotif> = json.decodeFromString(ListSerializer(SentNotif.serializer()), call("admin_recent_notifs", "{}"))

    suspend fun adminErrors(limit: Int, offset: Int): List<ErrorLog> = json.decodeFromString(
        ListSerializer(ErrorLog.serializer()), call("admin_errors", rpc("p_limit" to limit, "p_offset" to offset)),
    )

    suspend fun adminClearErrors(olderThanDays: Int): Int = call("admin_clear_errors", rpc("p_older_than_days" to olderThanDays)).trim().toIntOrNull() ?: 0

    // ---- offline queue
    fun enqueue(op: PendingOp) = PendingQueue.add(store, op)
    fun pendingCount(): Int = PendingQueue.read(store).size
    suspend fun flush(): FlushResult = PendingQueue.flush(store) { execute(it) }

    private suspend fun execute(op: PendingOp) {
        when (op.type) {
            "day" -> setDay(LocalDate.parse(op.day!!), op.on)
            "days" -> addDays(op.days.map { LocalDate.parse(it) })
            "daylog" -> upsertDayLog(json.decodeFromString(DayLog.serializer(), op.payload!!))
            "health" -> upsertHealth(json.decodeFromString(HealthLog.serializer(), op.payload!!))
            "body" -> upsertBody(json.decodeFromString(Body.serializer(), op.payload!!))
            "profile" -> updateProfile(json.parseToJsonElement(op.payload!!) as JsonObject)
            "msg" -> sendMessage(op.pairId!!, op.toId!!, op.payload!!)
        }
    }
}
