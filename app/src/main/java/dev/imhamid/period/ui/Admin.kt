package dev.imhamid.period.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.imhamid.period.data.AdminStats
import dev.imhamid.period.data.AdminUserFull
import dev.imhamid.period.data.AdminUserRow
import dev.imhamid.period.data.ErrorLog
import dev.imhamid.period.data.Repo
import dev.imhamid.period.data.SentNotif
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * State and actions of the owner panel. Every call goes to a server function that re-checks that the caller is the
 * owner, so this class being reachable by anyone changes nothing: for other accounts the server answers "forbidden".
 */
class AdminController(private val repo: Repo, private val scope: CoroutineScope, private val say: (String) -> Unit) {
    var stats by mutableStateOf<AdminStats?>(null)
    var busy by mutableStateOf(false)
    var search by mutableStateOf("")
    var users by mutableStateOf<List<AdminUserRow>>(emptyList())
    var usersEnd by mutableStateOf(false)
    var user by mutableStateOf<AdminUserFull?>(null)
    var errors by mutableStateOf<List<ErrorLog>>(emptyList())
    var errorsEnd by mutableStateOf(false)
    var sent by mutableStateOf<List<SentNotif>>(emptyList())

    private fun run(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            try { block() } catch (e: Exception) { say(e.message ?: "خطای ناشناخته") } finally { busy = false }
        }
    }

    fun loadStats() = run { stats = repo.adminStats() }

    fun loadUsers(reset: Boolean) = run {
        val offset = if (reset) 0 else users.size
        val r = repo.adminUsers(search.trim().ifBlank { null }, PAGE, offset)
        users = if (reset) r else users + r
        usersEnd = r.size < PAGE
    }

    fun openUser(id: String) = run { user = null; user = repo.adminUser(id) }

    fun setEnabled(enabled: Boolean, message: String?) = run { repo.adminSetEnabled(enabled, message); stats = repo.adminStats() }

    fun block(id: String, blocked: Boolean, reason: String?) = run { repo.adminBlock(id, blocked, reason); user = repo.adminUser(id) }

    fun coins(id: String, delta: Int) = run { repo.adminCoins(id, delta); user = repo.adminUser(id) }

    fun send(to: String?, title: String, body: String, done: () -> Unit) = run {
        repo.adminSendNotif(to, title, body)
        sent = repo.adminRecentNotifs()
        done()
    }

    fun loadSent() = run { sent = repo.adminRecentNotifs() }

    fun loadErrors(reset: Boolean) = run {
        val offset = if (reset) 0 else errors.size
        val r = repo.adminErrors(PAGE, offset)
        errors = if (reset) r else errors + r
        errorsEnd = r.size < PAGE
    }

    fun clearErrors() = run { repo.adminClearErrors(0); errors = emptyList(); errorsEnd = true; stats = repo.adminStats() }

    companion object { const val PAGE = 50 }
}

// ------------------------------------------------------------------ small helpers
private fun parseTime(iso: String?): java.time.ZonedDateTime? =
    iso?.let { runCatching { java.time.OffsetDateTime.parse(it).atZoneSameInstant(java.time.ZoneId.systemDefault()) }.getOrNull() }

private fun dateText(iso: String?): String = parseTime(iso)?.let { Fa.date(it.toLocalDate(), "d MMMM yyyy") } ?: "—"

private fun dateTimeText(iso: String?): String =
    parseTime(iso)?.let { Fa.date(it.toLocalDate(), "d MMMM") + " · " + Fa.digits("%02d:%02d".format(it.hour, it.minute)) } ?: "—"

private fun roleLabel(r: String?) = when (r) { "her" -> "خانم"; "partner" -> "آقا / پارتنر"; else -> "بدون نقش" }
private fun roleColor(r: String?) = when (r) { "her" -> C.Pink; "partner" -> C.Blue; else -> C.Muted }

@Composable
private fun Tag(text: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Txt(text, 11.sp, FontWeight.Medium, color, lineHeight = 16.sp)
    }
}

@Composable
private fun StatCard(label: String, value: Int, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.14f)).padding(16.dp)) {
        Txt(Fa.n(value), 30.sp, FontWeight.Bold, color, lineHeight = 36.sp)
        Txt(label, 13.sp, color = C.Muted)
    }
}

@Composable
private fun InfoRow(label: String, value: String?, valueColor: Color = C.Text) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.Top) {
        Txt(label, 14.sp, color = C.Muted, modifier = Modifier.width(110.dp))
        Txt(value?.takeIf { it.isNotBlank() } ?: "—", 14.sp, FontWeight.Medium, valueColor, Modifier.weight(1f))
    }
}

@Composable
private fun Avatar(name: String?, color: Color, size: Int = 44) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Txt((name?.trim()?.firstOrNull() ?: '؟').toString(), (size * 0.42f).sp, FontWeight.Bold, color)
    }
}

// ------------------------------------------------------------------ owner home
@Composable
fun AdminHomeScreen(vm: AppVM) {
    val a = vm.admin
    LaunchedEffect(Unit) { a.loadStats() }
    var offDialog by remember { mutableStateOf(false) }
    var offMsg by remember { mutableStateOf("") }
    Page {
        TopBar("پنل مدیریت", onBack = { vm.pop() }, trailing = {
            Icon(Icons.Rounded.Refresh, "بازآوری", tint = C.Muted, modifier = Modifier.size(24.dp).pressable { a.loadStats() })
        })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val st = a.stats
            if (st == null) {
                Txt(if (a.busy) "در حال بارگذاری…" else "اطلاعاتی نیومد؛ دوباره بزن روی بازآوری", 14.sp, color = C.Muted, modifier = Modifier.padding(16.dp))
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("کل کاربران", st.users, C.Pink, Modifier.weight(1f))
                    StatCard("ثبت‌نام ۷ روز اخیر", st.new7d, C.Green, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("خانم‌ها", st.her, C.Luteal, Modifier.weight(1f))
                    StatCard("آقایان / پارتنرها", st.partner, C.Blue, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("بدون نقش", st.noRole, C.Muted, Modifier.weight(1f))
                    StatCard("مسدود شده", st.blocked, C.Red, Modifier.weight(1f))
                }
                Panel {
                    ToggleRow(
                        "برنامه فعال باشه", st.enabled,
                        { on -> if (on) a.setEnabled(true, null) else offDialog = true },
                        if (st.enabled) "کاربران می‌تونن از اپ استفاده کنن" else "اپ برای همه به‌جز تو خاموشه" + (st.message?.let { "\n«$it»" } ?: ""),
                        color = C.Green,
                    )
                }
                Panel(padding = 0.dp) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        SettingRow("کاربران", { vm.push(Screen.AdminUsers) }, icon = Icons.Rounded.People, value = Fa.n(st.users))
                        RowDivider()
                        SettingRow("اعلان همگانی و شخصی", { vm.push(Screen.AdminNotify(null, null)) }, icon = Icons.Rounded.Campaign)
                        RowDivider()
                        SettingRow(
                            "لاگ خطاها", { vm.push(Screen.AdminErrors) }, icon = Icons.Rounded.BugReport,
                            value = st.errors24h.takeIf { it > 0 }?.let { "${Fa.n(it)} در ۲۴ ساعت" },
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (offDialog) AppDialog(
        "خاموش کردن برنامه", { offDialog = false }, "خاموش کن", { offDialog = false; a.setEnabled(false, offMsg); offMsg = "" }, confirmColor = C.Red,
    ) {
        Txt("برای همه‌ی کاربرها (به‌جز تو) صفحه‌ی «برنامه خاموشه» نشون داده می‌شه.", 14.sp, color = C.Muted)
        Spacer(Modifier.height(12.dp))
        Field(offMsg, { offMsg = it.take(300) }, "پیامی که کاربرها می‌بینن (اختیاری)", singleLine = false)
    }
}

// ------------------------------------------------------------------ users
@Composable
fun AdminUsersScreen(vm: AppVM) {
    val a = vm.admin
    LaunchedEffect(a.search) {
        delay(if (a.users.isEmpty()) 0 else 350)
        a.loadUsers(true)
    }
    Page {
        TopBar("کاربران", onBack = { vm.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(a.search, { a.search = it }, "جستجوی نام یا ایمیل", imeAction = androidx.compose.ui.text.input.ImeAction.Search, onDone = { a.loadUsers(true) })
            if (a.users.isEmpty()) Txt(if (a.busy) "در حال بارگذاری…" else "کاربری پیدا نشد", 14.sp, color = C.Muted, modifier = Modifier.padding(12.dp))
            a.users.forEach { u ->
                Panel(Modifier.pressable { a.user = null; vm.push(Screen.AdminUser(u.id)) }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(u.name, roleColor(u.role))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(u.name?.takeIf { it.isNotBlank() } ?: "(بدون نام)", 16.sp, FontWeight.Bold, maxLines = 1)
                            Txt(u.email ?: "", 12.sp, color = C.Muted, maxLines = 1)
                            Txt("ثبت‌نام: ${dateText(u.createdAt)}", 11.sp, color = C.Muted)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Tag(roleLabel(u.role), roleColor(u.role))
                            if (u.blocked) Tag("مسدود", C.Red)
                        }
                    }
                }
            }
            if (a.users.isNotEmpty() && !a.usersEnd) BigButton("بیشتر", { a.loadUsers(false) }, Modifier.fillMaxWidth(), color = C.Ink, busy = a.busy)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun AdminUserScreen(vm: AppVM, id: String) {
    val a = vm.admin
    LaunchedEffect(id) { a.openUser(id) }
    val u = a.user?.takeIf { it.id == id }
    var blockDialog by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    var coinDialog by remember { mutableStateOf(false) }
    var coinAmount by remember { mutableStateOf("") }
    var coinAdd by remember { mutableStateOf(true) }
    Page {
        TopBar("مشخصات کاربر", onBack = { vm.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (u == null) {
                Txt(if (a.busy) "در حال بارگذاری…" else "کاربر بارگذاری نشد", 14.sp, color = C.Muted, modifier = Modifier.padding(16.dp))
            } else {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(u.name, roleColor(u.role), 56)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(u.name?.takeIf { it.isNotBlank() } ?: "(بدون نام)", 19.sp, FontWeight.Bold)
                            Txt(u.email ?: "", 13.sp, color = C.Muted)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Tag(roleLabel(u.role), roleColor(u.role))
                            if (u.blocked) Tag("مسدود", C.Red)
                        }
                    }
                }
                Panel {
                    InfoRow("ایمیل", u.email)
                    RowDivider()
                    InfoRow("تاریخ تولد", u.birthDate?.let { runCatching { Fa.date(java.time.LocalDate.parse(it), "d MMMM yyyy") }.getOrNull() })
                    RowDivider()
                    InfoRow("وزن", u.weightKg?.let { "${Fa.digits(fmt1(it))} کیلوگرم" })
                    RowDivider()
                    InfoRow("قد", u.heightCm?.let { "${Fa.digits(fmt1(it))} سانتی‌متر" })
                    RowDivider()
                    InfoRow("تاریخ ثبت‌نام", dateTimeText(u.createdAt))
                    RowDivider()
                    InfoRow("آخرین ورود", dateTimeText(u.lastSignInAt))
                    RowDivider()
                    InfoRow("طول چرخه / پریود", if (u.cycleLength != null) "${Fa.n(u.cycleLength)} / ${Fa.n(u.periodLength ?: 0)} روز" else null)
                    RowDivider()
                    InfoRow("تنظیم اولیه", if (u.onboarded) "کامل" else "ناقص", if (u.onboarded) C.Green else C.Orange)
                    RowDivider()
                    InfoRow("پارتنر متصل", if (u.hasPair) (u.partnerName?.takeIf { it.isNotBlank() } ?: "بله") else "ندارد")
                    RowDivider()
                    InfoRow("تعداد خطاها", Fa.n(u.errors), if (u.errors > 0) C.Red else C.Text)
                    if (u.blocked) { RowDivider(); InfoRow("دلیل مسدودی", u.blockReason, C.Red) }
                }
                Panel {
                    Txt("سکه‌ی خونه‌مون", 16.sp, FontWeight.Bold)
                    if (!u.hasPair) {
                        Txt("این کاربر به پارتنر وصل نیست؛ خونه‌ای نداره.", 13.sp, color = C.Muted, modifier = Modifier.padding(top = 6.dp))
                    } else {
                        Txt("خونه بین دو نفر مشترکه؛ سکه برای هر دو عوض می‌شه.", 12.sp, color = C.Muted, modifier = Modifier.padding(top = 2.dp))
                        Txt(if (u.coins != null) "${Fa.n(u.coins)} سکه" else "هنوز خونه ساخته نشده", 26.sp, FontWeight.Bold, C.Orange, Modifier.padding(vertical = 10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BigButton("+ اضافه", { coinAdd = true; coinAmount = ""; coinDialog = true }, Modifier.weight(1f), color = C.Green)
                            BigButton("− کم کن", { coinAdd = false; coinAmount = ""; coinDialog = true }, Modifier.weight(1f), color = C.Orange)
                        }
                    }
                }
                BigButton("ارسال اعلان به ${u.name?.takeIf { it.isNotBlank() } ?: "این کاربر"}", { vm.push(Screen.AdminNotify(u.id, u.name)) }, Modifier.fillMaxWidth(), color = C.Blue)
                BigButton(if (u.blocked) "رفع مسدودی حساب" else "مسدود کردن حساب", { if (u.blocked) a.block(u.id, false, null) else { reason = ""; blockDialog = true } }, Modifier.fillMaxWidth(), color = if (u.blocked) C.Green else C.Red, busy = a.busy)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (blockDialog && u != null) AppDialog(
        "مسدود کردن ${u.name ?: "کاربر"}", { blockDialog = false }, "مسدود کن", { blockDialog = false; a.block(u.id, true, reason) }, confirmColor = C.Red,
    ) {
        Txt("از اپ بیرون انداخته می‌شه و دیگه نمی‌تونه وارد بشه. هر وقت خواستی می‌تونی رفع مسدودی کنی.", 14.sp, color = C.Muted)
        Spacer(Modifier.height(12.dp))
        Field(reason, { reason = it.take(200) }, "دلیل (اختیاری، به کاربر نشون داده می‌شه)", singleLine = false)
    }
    val amount = coinAmount.toIntOrNull()
    if (coinDialog && u != null) AppDialog(
        if (coinAdd) "اضافه کردن سکه" else "کم کردن سکه", { coinDialog = false }, if (coinAdd) "اضافه کن" else "کم کن",
        { coinDialog = false; a.coins(u.id, if (coinAdd) amount!! else -amount!!) },
        confirmColor = if (coinAdd) C.Green else C.Orange, confirmEnabled = amount != null && amount in 1..100000,
    ) {
        Field(coinAmount, { v -> coinAmount = v.filter { it.isDigit() }.take(6) }, "تعداد سکه", keyboardType = KeyboardType.Number)
    }
}

// ------------------------------------------------------------------ notifications
@Composable
fun AdminNotifyScreen(vm: AppVM, toId: String?, toName: String?) {
    val a = vm.admin
    LaunchedEffect(Unit) { a.loadSent(); if (a.stats == null) a.loadStats() }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val ok = title.isNotBlank() && body.isNotBlank()
    val everyone = toId == null
    Page {
        TopBar("ارسال اعلان", onBack = { vm.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tag(if (everyone) "همه‌ی کاربران" else "فقط ${toName ?: "یک نفر"}", if (everyone) C.Pink else C.Blue)
                    Spacer(Modifier.width(8.dp))
                    Txt(if (everyone) "به همه‌ی گوشی‌ها می‌رسه" else "فقط برای همین کاربر نمایش داده می‌شه", 12.sp, color = C.Muted)
                }
                Spacer(Modifier.height(12.dp))
                Field(title, { title = it.take(80) }, "عنوان")
                Spacer(Modifier.height(10.dp))
                Field(body, { body = it.take(500) }, "متن پیام", singleLine = false)
                Txt("${Fa.n(body.length)} / ${Fa.n(500)}", 11.sp, color = C.Muted, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
            }
            BigButton("ارسال", { if (everyone) confirm = true else a.send(toId, title, body) { title = ""; body = "" } }, Modifier.fillMaxWidth(), color = C.Blue, enabled = ok, busy = a.busy)
            Txt("اعلان‌ها با تأخیر چند دقیقه‌ای (تا ۱۵ دقیقه) به گوشی‌ها می‌رسن و فقط یه بار نمایش داده می‌شن.", 12.sp, color = C.Muted)
            if (a.sent.isNotEmpty()) {
                SectionHeader("آخرین اعلان‌های ارسالی")
                a.sent.forEach { n ->
                    Panel(padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Txt(n.title, 15.sp, FontWeight.Bold, modifier = Modifier.weight(1f))
                            Tag(if (n.toUser == null) "همه" else (n.toName?.takeIf { it.isNotBlank() } ?: "شخصی"), if (n.toUser == null) C.Pink else C.Blue)
                        }
                        Txt(n.body, 13.sp, color = C.Muted, modifier = Modifier.padding(top = 4.dp))
                        Txt(dateTimeText(n.createdAt), 11.sp, color = C.Muted, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirm) AppDialog(
        "ارسال به همه", { confirm = false }, "ارسال کن", { confirm = false; a.send(null, title, body) { title = ""; body = "" } },
    ) {
        Txt("این اعلان برای همه‌ی ${Fa.n(a.stats?.users ?: 0)} کاربر فرستاده می‌شه و پس گرفتنش ممکن نیست.", 14.sp, color = C.Muted)
    }
}

// ------------------------------------------------------------------ error log
private fun placeColor(p: String?) = when (p) {
    "crash" -> C.Red
    "signin", "signup", "reset", "otp", "password", "auth" -> C.Orange
    "sync" -> C.Blue
    "load" -> C.Luteal
    else -> C.Muted
}

@Composable
fun AdminErrorsScreen(vm: AppVM) {
    val a = vm.admin
    LaunchedEffect(Unit) { a.loadErrors(true) }
    var clearDialog by remember { mutableStateOf(false) }
    Page {
        TopBar("لاگ خطاها", onBack = { vm.pop() }, trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(Icons.Rounded.DeleteSweep, "پاک کردن", tint = C.Muted, modifier = Modifier.size(24.dp).pressable { clearDialog = true })
                Icon(Icons.Rounded.Refresh, "بازآوری", tint = C.Muted, modifier = Modifier.size(24.dp).pressable { a.loadErrors(true) })
            }
        })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (a.errors.isEmpty()) Txt(if (a.busy) "در حال بارگذاری…" else "خطایی ثبت نشده 🎉", 14.sp, color = C.Muted, modifier = Modifier.padding(16.dp))
            var lastDay = ""
            a.errors.forEach { e ->
                val day = dateText(e.at)
                if (day != lastDay) { lastDay = day; Txt(day, 13.sp, FontWeight.Bold, C.Pink, Modifier.padding(top = 8.dp, start = 4.dp)) }
                Panel(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tag(e.place ?: "app", placeColor(e.place))
                        Spacer(Modifier.width(8.dp))
                        Txt(parseTime(e.at)?.let { Fa.digits("%02d:%02d:%02d".format(it.hour, it.minute, it.second)) } ?: "", 12.sp, FontWeight.Medium, C.Muted, Modifier.weight(1f))
                        e.version?.let { Txt("v${Fa.digits(it)}", 11.sp, color = C.Muted) }
                    }
                    val who = e.name?.takeIf { it.isNotBlank() }?.let { n -> if (e.email.isNullOrBlank()) n else "$n · ${e.email}" }
                        ?: e.email?.takeIf { it.isNotBlank() } ?: "ناشناس (قبل از ورود)"
                    Txt(who, 13.sp, FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
                    Box(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.SurfaceAlt).padding(10.dp)) {
                        Txt(e.message ?: "", 12.sp, maxLines = 8, lineHeight = 18.sp)
                    }
                    e.device?.takeIf { it.isNotBlank() }?.let { Txt(it, 11.sp, color = C.Muted, modifier = Modifier.padding(top = 6.dp)) }
                }
            }
            if (a.errors.isNotEmpty() && !a.errorsEnd) BigButton("بیشتر", { a.loadErrors(false) }, Modifier.fillMaxWidth(), color = C.Ink, busy = a.busy)
            Spacer(Modifier.height(24.dp))
        }
    }
    if (clearDialog) AppDialog(
        "پاک کردن لاگ", { clearDialog = false }, "پاک کن", { clearDialog = false; a.clearErrors() }, confirmColor = C.Red,
    ) { Txt("همه‌ی خطاهای ثبت‌شده حذف می‌شن.", 14.sp, color = C.Muted) }
}

// ------------------------------------------------------------------ what normal users see
@Composable
private fun GateScreen(icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, title: String, text: String, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = color, modifier = Modifier.size(48.dp))
            }
            Spacer(Modifier.height(24.dp))
            Txt(title, 22.sp, FontWeight.Bold, align = TextAlign.Center)
            Txt(text, 15.sp, color = C.Muted, align = TextAlign.Center, modifier = Modifier.padding(top = 10.dp, bottom = 28.dp))
            content()
        }
    }
}

@Composable
fun AppOffScreen(vm: AppVM) {
    GateScreen(
        Icons.Rounded.PowerSettingsNew, C.Orange, "برنامه موقتاً خاموشه",
        vm.status.message?.takeIf { it.isNotBlank() } ?: "داریم یه چیزی رو درست می‌کنیم. چند دقیقه‌ی دیگه دوباره سر بزن.",
    ) {
        BigButton("تلاش دوباره", { vm.checkStatus() }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        Txt("خروج از حساب", 14.sp, FontWeight.Medium, C.Muted, Modifier.pressable { vm.logout() }.padding(12.dp))
    }
}

@Composable
fun BlockedScreen(vm: AppVM) {
    GateScreen(
        Icons.Rounded.PowerSettingsNew, C.Red, "حساب شما مسدود شده",
        vm.status.reason?.takeIf { it.isNotBlank() } ?: "دسترسی این حساب به برنامه محدود شده. اگه فکر می‌کنی اشتباهیه با پشتیبانی تماس بگیر.",
    ) {
        BigButton("خروج از حساب", { vm.logout() }, Modifier.fillMaxWidth(), color = C.Red)
    }
}
