package dev.imhamid.period.ui

import android.app.Application
import android.os.Build
import android.net.ConnectivityManager
import android.net.Network
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dev.imhamid.period.data.Api
import dev.imhamid.period.data.AppStatus
import dev.imhamid.period.notify.Notifier
import dev.imhamid.period.data.RateLimiter
import dev.imhamid.period.data.passwordProblem
import dev.imhamid.period.data.HouseCatalog
import dev.imhamid.period.data.HouseState
import dev.imhamid.period.data.ApiException
import dev.imhamid.period.data.Repo
import dev.imhamid.period.data.SessionStore
import dev.imhamid.period.data.DayLog
import dev.imhamid.period.data.Body
import dev.imhamid.period.data.HealthLog
import androidx.compose.runtime.mutableStateListOf
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.add
import dev.imhamid.period.data.PairRow
import dev.imhamid.period.data.Offline
import dev.imhamid.period.data.PendingOp
import dev.imhamid.period.data.patched
import dev.imhamid.period.data.Snapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import dev.imhamid.period.notify.SyncWorker
import dev.imhamid.period.update.UpdateState
import dev.imhamid.period.update.Updater
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate

enum class Route { Boot, Intro, Auth, Name, Role, Setup, Complete, Off, Blocked, Home }

class AppVM(private val app: Application) : AndroidViewModel(app) {
    val store = SessionStore(app)
    private val repo = Repo(store)
    /** App on/off, "this account is blocked" and "this is the owner", as the server last said. */
    var status by mutableStateOf(AppStatus())
    val admin = AdminController(repo, viewModelScope) { error = it }
    private var lastEmail: String? = null
    private val recentReports = HashMap<String, Long>()

    var booting by mutableStateOf(true)
    var signedIn by mutableStateOf(store.signedIn)
    var introSeen by mutableStateOf(store.introSeen)
    var snap by mutableStateOf<Snapshot?>(null)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    /** Set for a few seconds after she removes a logged day, so the snackbar can offer "undo". */
    var undoDay by mutableStateOf<LocalDate?>(null)
    private var undoJob: Job? = null
    var refreshing by mutableStateOf(false)
    var update by mutableStateOf<UpdateState>(UpdateState.None)
    var lockEnabled by mutableStateOf(store.lockEnabled)
    var pairLabels by mutableStateOf(store.pairLabels)


    // ------------------------------------------------------------------ خونه‌مون
    var house by mutableStateOf<HouseState?>(null)
    /** Why the house can't open (no partner yet, SQL missing, ...). Null when all is fine. */
    var houseProblem by mutableStateOf<String?>(null)
    /** Selected piece in the room: instance id to item id. */
    var houseSel by mutableStateOf<Pair<String, String>?>(null)
    /** Bumped when the scene must be pushed again even though the state did not change (a rejected move). */
    var houseEpoch by mutableIntStateOf(0)
    /** Bumped when coins arrive: the scene throws some hearts. */
    var houseBurst by mutableIntStateOf(0)

    val houseCatalog: HouseCatalog by lazy {
        runCatching {
            Api.json.decodeFromString(HouseCatalog.serializer(), app.assets.open("house/catalog.json").bufferedReader().use { it.readText() })
        }.getOrDefault(HouseCatalog())
    }

    private fun applyHouse(st: HouseState) {
        val cur = house
        if (cur == null || cur.pairId != st.pairId || st.version >= cur.version) house = st
        houseProblem = null
    }

    private fun houseCall(quiet: Boolean = false, onOk: (HouseState) -> Unit = {}, block: suspend Repo.() -> HouseState) {
        viewModelScope.launch {
            try {
                val st = repo.block()
                applyHouse(st)
                onOk(st)
            } catch (e: ApiException) {
                houseEpoch++ // put the scene back to what the server says
                if (e.code == -1) { if (!quiet) toast(e.message ?: "") }
                else if (house == null) houseProblem = e.message
                else if (!quiet) toast(e.message ?: "")
            } catch (e: Exception) {
                houseEpoch++
            }
        }
    }

    fun houseRefresh() = houseCall(quiet = true) { this.houseGet() }
    fun houseBuy(id: String, onBought: (String) -> Unit) = houseCall(onOk = { onBought(id) }) { this.houseBuy(id) }
    fun houseSell(id: String) = houseCall { this.houseSell(id) }
    fun houseTheme(id: String) = houseCall { this.houseTheme(id) }
    fun houseRemove(uid: String) = houseCall { this.houseRemove(uid) }
    fun housePlotBuy(room: String, onOk: () -> Unit = {}) = houseCall(onOk = { onOk() }) { this.housePlotBuy(room) }
    fun houseBuild(room: String, type: String, onOk: () -> Unit = {}) = houseCall(onOk = { onOk() }) { this.houseBuild(room, type) }
    fun houseMerge(room: String, side: Int, on: Boolean, onOk: () -> Unit = {}) = houseCall(onOk = { onOk() }) { this.houseMerge(room, side, on) }
    fun houseThemeRoom(room: String, id: String) = houseCall { this.houseThemeRoom(room, id) }
    private var decorDay: LocalDate? = null
    fun housePut(uid: String, item: String, x: Double, z: Double, r: Int) {
        houseCall { this.housePut(uid, item, x, z, r) }
        val today = LocalDate.now()
        if (decorDay != today) { decorDay = today; houseReward("decor") }
    }

    /** Earn coins: kind = login | log | mood | msg | decor. Silent when you have no partner yet or the SQL isn't installed. */
    fun houseReward(kind: String) {
        if (!signedIn) return
        viewModelScope.launch {
            try {
                val st = repo.houseReward(kind)
                applyHouse(st)
                if (st.gain > 0) {
                    toast("+${Fa.n(st.gain)} سکه رفت تو خونه‌مون")
                    houseBurst++
                }
            } catch (e: Exception) { /* no pair / migration missing / offline: nothing to show */ }
        }
    }

    // ---- navigation on top of the tabs
    val stack = mutableStateListOf<Screen>()
    var tab by mutableIntStateOf(0)
    fun push(s: Screen) { stack.add(s) }
    fun pop(): Boolean { if (stack.isEmpty()) return false; stack.removeAt(stack.lastIndex); return true }
    fun popToRoot() = stack.clear()

    // ---- add-log form
    var draft by mutableStateOf<LogDraft?>(null)

    // ---- auth screens
    var authMode by mutableStateOf(AuthMode.SignIn)
    var resetEmail by mutableStateOf("")

    // ---- app settings that live on this phone (units, reminder, language, demo billing…)
    var prefs by mutableStateOf(store.prefs())
    fun pref(k: String, d: String) = prefs[k] ?: d
    fun prefBool(k: String, d: Boolean) = (prefs[k] ?: d.toString()) == "true"
    fun setPref(k: String, v: String) { store.setPref(k, v); prefs = prefs + (k to v) }


    /** True while the server cannot be reached; everything keeps working from the saved copy. */
    var offline by mutableStateOf(false)

    /** Changes waiting to be sent to the server. */
    var pendingChanges by mutableIntStateOf(repoPending())
    private var netCallback: ConnectivityManager.NetworkCallback? = null

    private val dayJobs = mutableMapOf<LocalDate, Job>()

    val route: Route
        get() {
            if (booting) return Route.Boot
            if (!signedIn) return if (!introSeen) Route.Intro else Route.Auth
            val s = snap ?: return Route.Boot
            if (status.blocked) return Route.Blocked
            if (!status.enabled && !status.admin) return Route.Off
            val me = s.me
            return when {
                me.name.isNullOrBlank() -> Route.Name
                me.role == null -> Route.Role
                me.role == "her" && !me.onboarded -> Route.Setup
                me.role == "her" && !completeSkipped && profileGaps().isNotEmpty() -> Route.Complete
                else -> Route.Home
            }
        }

    private fun repoPending(): Int = Repo(store).pendingCount()

    init {
        // open instantly from the saved copy, then refresh in the background
        if (signedIn) Offline.load(store)?.let { snap = it; booting = false }
        WeekCfg.start = pref("wk", "6").toIntOrNull() ?: 6
        store.pendingCrash?.let { report("crash", it); store.pendingCrash = null }
        watchNetwork()
        viewModelScope.launch {
            if (signedIn) {
                load()
                WorkManager.getInstance(app).enqueue(OneTimeWorkRequestBuilder<SyncWorker>().build())
                houseReward("login")
            }
            booting = false
            checkUpdate()
        }
    }

    // ------------------------------------------------------------------ server status, error log, owner panel

    suspend fun refreshStatus() {
        try {
            status = repo.appStatus()
            if (signedIn) Notifier.pullAdmin(app, store, repo)
        } catch (e: Exception) { /* keep what we knew; offline is fine */ }
    }

    fun checkStatus() { if (signedIn) viewModelScope.launch { refreshStatus() } }

    /** Sends an error to the owner's log (who, when, where, what). Offline and repeated errors are skipped. */
    fun report(place: String, msg: String?, email: String? = null) {
        val m = msg?.trim()?.take(1500)?.takeIf { it.isNotEmpty() } ?: return
        val now = System.currentTimeMillis()
        val k = place + m.take(80)
        if (now - (recentReports[k] ?: 0L) < 60_000) return
        recentReports[k] = now
        if (RateLimiter.tryAcquire("report", 10, 60_000) > 0) return
        viewModelScope.launch {
            runCatching {
                repo.logError(
                    place, m, dev.imhamid.period.BuildConfig.VERSION_NAME,
                    "${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}",
                    email ?: store.email ?: lastEmail,
                )
            }
        }
    }

    private fun fail(e: Exception, place: String = "app") {
        if (!(e is ApiException && (e.code == -1 || e.code == 429))) report(place, "${e.message}")
        if (e is ApiException) {
            if (e.code == 401 && !store.signedIn) logoutLocal() else error = e.message
        } else error = e.message ?: "خطای ناشناخته"
    }

    private fun logoutLocal() {
        snap = null
        signedIn = false
        offline = false
        pendingChanges = 0
    }

    /** Sends queued changes, then refreshes everything. Offline: keeps the saved copy. */
    suspend fun load() {
        try {
            val r = repo.flush()
            pendingChanges = repo.pendingCount()
            r.dropped?.let { fail(it, "sync") }
            if (r.blocked != null) {
                offline = r.blocked.code == -1
                if (snap == null) snap = Offline.load(store)
                return
            }
            val s = repo.snapshot()
            snap = s
            offline = false
            Offline.save(store, s)
            refreshStatus()
        } catch (e: Exception) {
            if (e is ApiException && e.code == -1) offline = true else fail(e, "load")
            if (snap == null) snap = Offline.load(store)
        }
    }

    /** Queue a change, update the saved copy, and try to send it. */
    private fun queue(op: PendingOp) {
        repo.enqueue(op)
        pendingChanges = repo.pendingCount()
        snap?.let { Offline.save(store, it) }
    }

    private suspend fun flushNow() {
        try {
            val r = repo.flush()
            pendingChanges = repo.pendingCount()
            if (r.blocked == null) offline = false else if (r.blocked.code == -1) offline = true
            if (r.dropped != null) { fail(r.dropped, "sync"); load() }
        } catch (e: Exception) {
            fail(e)
        }
    }

    private fun watchNetwork() {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (store.signedIn) viewModelScope.launch { load() }
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb) }.onSuccess { netCallback = cb }
    }

    override fun onCleared() {
        netCallback?.let { cb -> runCatching { app.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) } }
        super.onCleared()
    }

    fun refresh() = viewModelScope.launch { load() }

    /** Pull-to-refresh: same as [refresh] but exposes the in-progress state for the indicator. */
    fun pullRefresh() {
        viewModelScope.launch {
            refreshing = true
            try { load() } finally { refreshing = false }
        }
    }

    // ------------------------------------------------------------------ intro / auth
    fun finishIntro() {
        store.introSeen = true
        introSeen = true
    }

    fun submitAuth(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) { error = "ایمیل و رمز رو وارد کن"; return }
        viewModelScope.launch {
            busy = true
            try {
                try {
                    repo.signIn(email.trim(), password)
                } catch (e: ApiException) {
                    if (e.message != dev.imhamid.period.data.ERR_INVALID) throw e
                    // unknown email -> create the account; known email -> it was a wrong password
                    try {
                        repo.signUp(email.trim(), password)
                    } catch (e2: ApiException) {
                        if (e2.message == dev.imhamid.period.data.ERR_EXISTS) throw ApiException(400, "رمز عبور اشتباهه") else throw e2
                    }
                }
                signedIn = true
                load()
                WorkManager.getInstance(app).enqueue(OneTimeWorkRequestBuilder<SyncWorker>().build())
            } catch (e: Exception) {
                fail(e)
            } finally {
                busy = false
            }
        }
    }

    fun logout() {
        repo.signOut()
        logoutLocal()
        stack.clear()
        tab = 0
        authMode = AuthMode.SignIn
    }

    fun toast(msg: String) { error = msg }

    private fun authRun(place: String = "auth", block: suspend () -> Unit) {
        viewModelScope.launch {
            busy = true
            try { block() } catch (e: Exception) { fail(e, place) } finally { busy = false }
        }
    }

    // ------------------------------------------------------------------ rate limiting (phone side)
    private fun waitText(ms: Long): String {
        val sec = ((ms + 999) / 1000).coerceAtLeast(1)
        return if (sec < 90) "${Fa.n(sec.toInt())} ثانیه" else "${Fa.n(((sec + 59) / 60).toInt())} دقیقه"
    }

    /** True when the action may go ahead; otherwise shows "try again in …" and returns false. */
    private fun allow(key: String, max: Int, windowMs: Long): Boolean {
        val wait = RateLimiter.tryAcquire(key, max, windowMs)
        if (wait > 0) { error = "کمی صبر کن؛ ${waitText(wait)} دیگه دوباره امتحان کن"; return false }
        return true
    }

    // ------------------------------------------------------------------ incomplete profile
    /** Skipped for this launch only; the screen comes back next time until everything is filled in. */
    var completeSkipped by mutableStateOf(false)

    /** What is still missing from her profile: any of "birth", "weight", "height", "last". Fields she already filled in are not asked again. */
    fun profileGaps(): List<String> {
        val s = snap ?: return emptyList()
        if (s.me.role != "her" || !s.me.onboarded || offline) return emptyList()
        val done = store.completeDone
        val b = s.body
        return buildList {
            if (b?.birthDate.isNullOrBlank() && "birth" !in done) add("birth")
            if (b?.weightKg == null && "weight" !in done) add("weight")
            if (b?.heightCm == null && "height" !in done) add("height")
            if (s.logs.isEmpty() && "last" !in done) add("last")
        }
    }

    /** Saves what she entered on the "complete your profile" page. Null = that field was not asked. */
    fun completeProfile(birth: LocalDate?, weight: Double?, height: Double?, lastStart: LocalDate?) {
        val s = snap ?: return
        saveBody { it.copy(birthDate = birth?.toString() ?: it.birthDate, weightKg = weight ?: it.weightKg, heightCm = height ?: it.heightCm) }
        if (lastStart != null) {
            val len = s.me.periodLength.coerceIn(1, 14)
            val today = LocalDate.now()
            val days = (0 until len).map { lastStart.plusDays(it.toLong()) }.filter { !it.isAfter(today) }
            snap = (snap ?: s).let { it.with(logs = it.logs + days) }
            queue(PendingOp("days", days = days.map { it.toString() }))
            viewModelScope.launch { flushNow() }
        }
        store.completeDone = store.completeDone + listOfNotNull(
            "birth".takeIf { birth != null }, "weight".takeIf { weight != null }, "height".takeIf { height != null }, "last".takeIf { lastStart != null },
        )
        completeSkipped = true
    }

    fun signIn(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) { error = "ایمیل و رمز رو وارد کن"; return }
        lastEmail = email.trim()
        val key = "login:" + email.trim().lowercase()
        if (!allow(key, 6, 60_000)) return
        authRun("signin") {
            try {
                repo.signIn(email.trim(), password)
            } catch (e: ApiException) {
                if (e.code in 400..499 && e.code != 429) RateLimiter.recordFailure(key)
                throw e
            }
            RateLimiter.recordSuccess(key)
            signedIn = true
            load()
            WorkManager.getInstance(app).enqueue(OneTimeWorkRequestBuilder<SyncWorker>().build())
        }
    }

    fun signUp(name: String, email: String, password: String) {
        if (name.isBlank()) { error = "اسمت رو بنویس"; return }
        if (email.isBlank() || !email.contains('@') || !email.substringAfter('@').contains('.')) { error = "ایمیل معتبر وارد کن"; return }
        passwordProblem(password)?.let { error = it; return }
        lastEmail = email.trim()
        if (!allow("signup", 4, 10 * 60_000)) return
        authRun("signup") {
            try {
                repo.signUp(email.trim(), password)
            } catch (e: ApiException) {
                if (e.message == dev.imhamid.period.data.ERR_EXISTS) throw ApiException(400, "با این ایمیل قبلاً ثبت‌نام شده؛ وارد شو") else throw e
            }
            signedIn = true
            // the profile row is created by a database trigger: give it a moment instead of failing on the first read
            var tries = 0
            while (snap == null && tries < 3) {
                load()
                if (snap == null) delay(600)
                tries++
            }
            if (name.isNotBlank() && snap?.me?.name.isNullOrBlank()) patch { put("name", name.trim()) }
            WorkManager.getInstance(app).enqueue(OneTimeWorkRequestBuilder<SyncWorker>().build())
        }
    }

    fun requestReset(email: String) {
        if (email.isBlank() || !email.contains('@')) { error = "ایمیل معتبر وارد کن"; return }
        if (!allow("reset:" + email.trim().lowercase(), 3, 10 * 60_000)) return
        authRun("reset") {
            repo.requestReset(email)
            resetEmail = email.trim()
            authMode = AuthMode.Otp
        }
    }

    fun verifyReset(code: String) {
        if (code.length < 6) { error = "کد ۶ رقمی رو کامل وارد کن"; return }
        val key = "otp:" + resetEmail.lowercase()
        if (!allow(key, 8, 10 * 60_000)) return
        authRun("otp") {
            try {
                repo.verifyResetCode(resetEmail, code)
            } catch (e: ApiException) {
                if (e.code in 400..499 && e.code != 429) RateLimiter.recordFailure(key, freeTries = 3)
                throw e
            }
            RateLimiter.recordSuccess(key)
            authMode = AuthMode.NewPass
        }
    }

    fun setNewPassword(password: String, repeat: String) {
        passwordProblem(password)?.let { error = it; return }
        if (password != repeat) { error = "دو رمز یکی نیستن"; return }
        if (!allow("pwchange", 5, 10 * 60_000)) return
        authRun("password") {
            repo.changePassword(password)
            authMode = AuthMode.Updated
        }
    }

    /** After the reset flow: the account is already signed in, so just open the app. */
    fun finishReset() {
        authMode = AuthMode.SignIn
        authRun("auth") {
            signedIn = store.signedIn
            load()
        }
    }

    fun changePassword(password: String, repeat: String) {
        passwordProblem(password)?.let { error = it; return }
        if (password != repeat) { error = "دو رمز یکی نیستن"; return }
        if (!allow("pwchange", 5, 10 * 60_000)) return
        authRun("password") {
            repo.changePassword(password)
            pop()
            toast("رمز عبور عوض شد")
        }
    }

    // ------------------------------------------------------------------ profile
    fun patch(block: JsonObjectBuilder.() -> Unit) {
        val s = snap ?: return
        val o = buildJsonObject(block)
        snap = s.withMe(s.me.patched(o))
        queue(PendingOp("profile", payload = o.toString()))
        viewModelScope.launch {
            flushNow()
            if (pendingChanges == 0 && !offline) load()
        }
    }

    fun saveName(name: String) {
        if (name.isBlank()) { error = "اسمت رو بنویس"; return }
        patch { put("name", name.trim()) }
    }

    fun saveRole(role: String) = patch { put("role", role) }

    fun saveSetup(
        lastStart: LocalDate, earlier: List<LocalDate>, cycle: Int, period: Int,
        pms: Int, regularity: Int, hormonal: Boolean,
    ) {
        val s = snap ?: return
        val today = LocalDate.now()
        val days = (earlier + lastStart)
            .flatMap { st -> (0 until period).map { st.plusDays(it.toLong()) } }
            .filter { !it.isAfter(today) }
            .distinct()
        val o = buildJsonObject {
            put("cycle_length", cycle)
            put("period_length", period)
            put("pms_days", pms)
            put("regularity", regularity)
            put("hormonal", hormonal)
            put("onboarded", true)
        }
        snap = s.with(logs = s.logs + days).withMe(s.me.patched(o))
        queue(PendingOp("days", days = days.map { it.toString() }))
        queue(PendingOp("profile", payload = o.toString()))
        viewModelScope.launch {
            busy = true
            try {
                flushNow()
                if (pendingChanges == 0 && !offline) load()
                WorkManager.getInstance(app).enqueue(OneTimeWorkRequestBuilder<SyncWorker>().build())
            } finally {
                busy = false
            }
        }
    }

    // ------------------------------------------------------------------ logging
    fun toggleDay(d: LocalDate) {
        val s = snap ?: return
        if (s.me.role != "her" || d.isAfter(LocalDate.now())) return
        if (!allow("toggle", 30, 60_000)) return
        val on = d !in s.logs
        val newLogs = if (on) s.logs + d else s.logs - d
        snap = s.with(logs = newLogs)
        queue(PendingOp("day", day = d.toString(), on = on))
        viewModelScope.launch { flushNow() }
        undoJob?.cancel()
        if (on) {
            if (undoDay == d) undoDay = null
        } else {
            undoDay = d
            undoJob = viewModelScope.launch { delay(5000); undoDay = null }
        }
    }

    fun undoRemove() {
        val d = undoDay ?: return
        undoDay = null
        undoJob?.cancel()
        toggleDay(d)
    }

    // ------------------------------------------------------------------ gamification (derived from synced data; see data/Game.kt)
    var newBadges by mutableStateOf<List<dev.imhamid.period.data.Badge>>(emptyList())
    var newLevel by mutableStateOf<Int?>(null)

    fun gameState(): dev.imhamid.period.data.GameState? {
        val s = snap ?: return null
        if (s.me.role != "her") return null
        val h = house
        val prep = pref("prep_done", "").split(',').count { it.isNotBlank() }
        return dev.imhamid.period.data.Game.compute(
            dev.imhamid.period.data.GameInput(LocalDate.now(), s.logs, s.days, s.health, s.activePair != null, h?.layout?.size ?: 0, h?.earnedTotal ?: 0, prep),
        )
    }

    /** Called whenever her data or the house changes: celebrates a new badge / level once. The first run is silent (no backlog of popups). */
    fun gameCheck() {
        val g = gameState() ?: return
        val unlocked = g.badges.filter { it.unlocked }.map { it.id }.toSet()
        val seenRaw = pref("badges_seen", "~")
        if (seenRaw == "~") {
            setPref("badges_seen", unlocked.joinToString(","))
            setPref("level_seen", g.level.n.toString())
            return
        }
        val seen = seenRaw.split(',').filter { it.isNotBlank() }.toSet()
        val fresh = unlocked - seen
        if (fresh.isNotEmpty()) {
            setPref("badges_seen", (seen + fresh).joinToString(","))
            newBadges = g.badges.filter { it.id in fresh }
        }
        val lv = pref("level_seen", "1").toIntOrNull() ?: 1
        if (g.level.n > lv) { setPref("level_seen", g.level.n.toString()); newLevel = g.level.n }
    }

    fun dismissGame() { if (newBadges.isNotEmpty()) newBadges = emptyList() else newLevel = null }

    /** One item of the "get ready for your period" checklist; finishing all of them counts once per period. */
    fun togglePrep(key: String, item: String, total: Int) {
        val k = "prep_$key"
        val cur = pref(k, "").split(',').filter { it.isNotBlank() }.toMutableSet()
        if (!cur.add(item)) cur.remove(item)
        setPref(k, cur.joinToString(","))
        val done = pref("prep_done", "").split(',').filter { it.isNotBlank() }.toMutableSet()
        if (cur.size >= total) done.add(key) else done.remove(key)
        setPref("prep_done", done.joinToString(","))
    }

    // ------------------------------------------------------------------ mood / symptoms
    fun saveDay(day: LocalDate, mood: Int?, energy: Int?, symptoms: List<String>) {
        val s = snap ?: return
        if (s.me.role != "her") return
        val dl = DayLog(s.me.id, day.toString(), mood, energy, symptoms)
        snap = s.with(days = s.days + (day to dl))
        queue(PendingOp("daylog", day = day.toString(), payload = dev.imhamid.period.data.Api.json.encodeToString(DayLog.serializer(), dl)))
        dayJobs[day]?.cancel()
        dayJobs[day] = viewModelScope.launch {
            delay(450)
            flushNow()
            if (pendingChanges == 0) houseReward("log")
        }
    }

    /** The partner-role person logs today's mood (shown to her, pays coins once a day). */
    fun savePartnerMood(moods: List<String>) {
        val s = snap ?: return
        if (s.me.role != "partner") return
        val day = LocalDate.now()
        val dl = DayLog(s.me.id, day.toString(), Catalog.valenceOf(moods), null, emptyList(), moods)
        snap = s.with(partnerDays = s.partnerDays + (day to dl))
        queue(PendingOp("daylog", day = day.toString(), payload = dev.imhamid.period.data.Api.json.encodeToString(DayLog.serializer(), dl)))
        dayJobs[day]?.cancel()
        dayJobs[day] = viewModelScope.launch {
            delay(450)
            flushNow()
            if (pendingChanges == 0 && moods.isNotEmpty()) houseReward("mood")
        }
    }

    /** "Edit period" screen: replaces the whole set of bleeding days in one go. */
    fun applyPeriodDays(newSet: Set<LocalDate>) {
        val s = snap ?: return
        if (s.me.role != "her") return
        val today = LocalDate.now()
        val add = (newSet - s.logs).filter { !it.isAfter(today) }
        val rem = s.logs - newSet
        if (add.isEmpty() && rem.isEmpty()) return
        snap = s.with(logs = (s.logs + add) - rem)
        if (add.isNotEmpty()) queue(PendingOp("days", days = add.map { it.toString() }))
        rem.forEach { queue(PendingOp("day", day = it.toString(), on = false)) }
        viewModelScope.launch { flushNow() }
    }

    // ------------------------------------------------------------------ add-log form
    fun draftFor(day: LocalDate): LogDraft {
        val s = snap
        val dl = s?.days?.get(day)
        val hl = s?.health?.get(day)
        val flow = Fa.flowOf(dl?.symptoms.orEmpty())?.let { Catalog.normalizeFlow(it) }
        return LogDraft(
            day = day, flow = flow,
            symptoms = Fa.realSymptoms(dl?.symptoms.orEmpty()).toSet(),
            moods = dl?.moods.orEmpty().toSet(),
            medicines = hl?.medicines.orEmpty().toSet(),
            note = hl?.note.orEmpty(),
            weight = hl?.weightKg, temp = hl?.temperatureC, water = hl?.waterMl,
            energy = dl?.energy,
            legacyMood = if (dl?.moods.isNullOrEmpty()) dl?.mood else null,
        )
    }

    fun openLog(day: LocalDate) {
        if (snap?.me?.role != "her") return
        draft = draftFor(day)
        push(Screen.AddLog)
    }

    fun updateDraft(f: (LogDraft) -> LogDraft) { draft = draft?.let(f) }

    fun saveDraft(): Boolean {
        val s = snap ?: return false
        val d = draft ?: return false
        if (s.me.role != "her") return false
        if (!allow("savelog", 40, 60_000)) return false
        val day = d.day
        val moods = d.moods.toList()
        val dl = DayLog(s.me.id, day.toString(), Catalog.valenceOf(moods) ?: d.legacyMood, d.energy, listOfNotNull(d.flow) + d.symptoms.toList(), moods)
        val hl = HealthLog(s.me.id, day.toString(), d.medicines.toList(), d.note.trim().ifBlank { null }, d.weight, d.temp, d.water)
        var ns = s.with(days = s.days + (day to dl), health = s.health + (day to hl))
        if (d.flow != null && day !in s.logs && !day.isAfter(LocalDate.now())) {
            ns = ns.with(logs = ns.logs + day)
            queue(PendingOp("day", day = day.toString(), on = true))
        }
        if (d.weight != null) {
            val nb = (s.body ?: Body(s.me.id)).copy(weightKg = d.weight)
            ns = ns.with(body = nb)
            queue(PendingOp("body", payload = Api.json.encodeToString(Body.serializer(), nb)))
        }
        snap = ns
        queue(PendingOp("daylog", day = day.toString(), payload = Api.json.encodeToString(DayLog.serializer(), dl)))
        queue(PendingOp("health", day = day.toString(), payload = Api.json.encodeToString(HealthLog.serializer(), hl)))
        viewModelScope.launch {
            flushNow()
            if (pendingChanges == 0) { houseReward("log"); if (moods.isNotEmpty()) houseReward("mood") }
        }
        draft = null
        return true
    }

    // ------------------------------------------------------------------ private body profile
    fun saveBody(transform: (Body) -> Body) {
        val s = snap ?: return
        val nb = transform(s.body ?: Body(s.me.id))
        snap = s.with(body = nb)
        queue(PendingOp("body", payload = Api.json.encodeToString(Body.serializer(), nb)))
        viewModelScope.launch { flushNow() }
    }

    /** End of the 7-step setup: private body data + cycle settings + last period. */
    fun finishSetup(birth: LocalDate?, weight: Double?, height: Double?, cycle: Int, period: Int, lastStart: LocalDate) {
        saveBody { it.copy(birthDate = birth?.toString(), weightKg = weight, heightCm = height) }
        saveSetup(lastStart, emptyList(), cycle, period, 5, 0, false)
    }

    // ------------------------------------------------------------------ quick messages
    /** Her: [pairId] = one person, null = everyone connected. Partner: always to her. */
    fun sendMessage(body: String, pairId: String? = null) {
        val s = snap ?: return
        if (body.isBlank()) return
        if (!allow("msg", 12, 60_000)) return
        val isHer = s.me.role == "her"
        val targets = if (isHer) s.pairs.filter { it.status == "active" && (pairId == null || it.id == pairId) } else listOfNotNull(s.activePair)
        if (targets.isEmpty()) { error = "هنوز به هم وصل نیستید"; return }
        targets.forEach { pr -> queue(PendingOp("msg", pairId = pr.id, toId = if (isHer) pr.partnerId else pr.herId, payload = body)) }
        viewModelScope.launch {
            flushNow()
            if (pendingChanges > 0) error = "پیام ذخیره شد؛ وقتی اینترنت وصل شد می‌ره" else { load(); houseReward("msg") }
        }
    }

    // ------------------------------------------------------------------ roles / appearance
    fun labelOf(p: PairRow): String? = p.label?.takeIf { it.isNotBlank() } ?: pairLabels[p.id]?.takeIf { it.isNotBlank() }

    /** "Name (role)" for a connection, from the point of view of the current user. */
    fun personTitle(p: PairRow): String {
        val s = snap ?: return ""
        val otherId = if (s.me.role == "her") p.partnerId else p.herId
        val n = s.others[otherId]?.name?.takeIf { it.isNotBlank() } ?: "پارتنر"
        val l = labelOf(p)
        return if (l != null && s.me.role == "her") "$n ($l)" else n
    }

    fun setPairLabel(pairId: String, label: String) {
        val t = label.trim().take(20)
        val next = if (t.isEmpty()) store.pairLabels - pairId else store.pairLabels + (pairId to t)
        store.pairLabels = next
        pairLabels = next
        viewModelScope.launch {
            runCatching { repo.setPairLabel(pairId, t) } // fine if the optional migration was not run
            load()
        }
    }

    fun setFlow(day: LocalDate, flow: String?) {
        val dl = snap?.days?.get(day)
        val rest = dl?.symptoms.orEmpty().filterNot { it.startsWith("flow_") }
        saveDay(day, dl?.mood, dl?.energy, if (flow == null) rest else rest + flow)
    }

    fun markRead() {
        val s = snap ?: return
        val ids = s.inbox.filter { it.toId == s.me.id && it.readAt == null }.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch { runCatching { repo.markRead(ids) }; load() }
    }

    // ------------------------------------------------------------------ app lock
    fun setLock(v: Boolean) {
        store.lockEnabled = v
        lockEnabled = v
    }

    // ------------------------------------------------------------------ pairing
    fun connect(code: String) {
        if (code.length < 4) { error = "کد رو کامل وارد کن"; return }
        viewModelScope.launch {
            busy = true
            try {
                repo.requestPair(code)
                load()
            } catch (e: Exception) {
                fail(e)
            } finally {
                busy = false
            }
        }
    }

    fun approve(pairId: String) = viewModelScope.launch {
        try { repo.approve(pairId); load() } catch (e: Exception) { fail(e) }
    }

    fun removePair(pairId: String) = viewModelScope.launch {
        try { repo.removePair(pairId); load() } catch (e: Exception) { fail(e) }
    }

    // ------------------------------------------------------------------ updates
    fun checkUpdate(manual: Boolean = false) {
        if (update is UpdateState.Downloading) return
        viewModelScope.launch {
            val r = Updater.check()
            if (r is UpdateState.Available) {
                if (update !is UpdateState.Ready) update = r
                if (manual) toast("نسخه‌ی جدید ${Fa.digits(r.version)} آماده‌ی نصبه")
            } else if (manual) {
                toast(if (update is UpdateState.Ready) "نسخه‌ی جدید دانلود شده و آماده‌ی نصبه" else "نسخه‌ی جدیدی نیست؛ آخرین نسخه رو داری")
            }
        }
    }

    fun startDownload() {
        val u = update
        val (version, url, shaUrl) = when (u) {
            is UpdateState.Available -> Triple(u.version, u.url, u.shaUrl)
            is UpdateState.Failed -> Triple(u.version, u.url, u.shaUrl)
            else -> return
        }
        update = UpdateState.Downloading(version, 0f)
        viewModelScope.launch {
            try {
                val f = Updater.download(app, version, url, shaUrl) { p -> update = UpdateState.Downloading(version, p) }
                update = UpdateState.Ready(version, f)
            } catch (e: Exception) {
                update = UpdateState.Failed(version, url, e.message ?: "دانلود ناموفق بود", shaUrl)
            }
        }
    }

    fun install() {
        val u = update as? UpdateState.Ready ?: return
        if (!Updater.install(app, u.file)) error = "اجازه‌ی نصب برنامه‌ها رو فعال کن و دوباره بزن"
    }

    val configured get() = Api.configured
}
