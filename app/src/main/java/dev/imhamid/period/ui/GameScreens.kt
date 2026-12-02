package dev.imhamid.period.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.imhamid.period.data.Badge
import dev.imhamid.period.data.GameState
import dev.imhamid.period.data.Pet
import dev.imhamid.period.engine.CycleEngine
import dev.imhamid.period.engine.Overview
import dev.imhamid.period.engine.Phase
import java.time.LocalDate

// ------------------------------------------------------------------ small pieces
@Composable
private fun XpBar(frac: Float, modifier: Modifier = Modifier, color: Color = C.Pink) {
    Box(modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(color.copy(alpha = 0.18f))) {
        Box(Modifier.fillMaxWidth(frac.coerceIn(0.03f, 1f)).height(9.dp).clip(CircleShape).background(color))
    }
}

@Composable
private fun FlamePill(n: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(20.dp)).background(C.Orange.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.LocalFireDepartment, null, tint = C.Orange, modifier = Modifier.size(18.dp))
        Txt(Fa.n(n), 14.sp, FontWeight.Bold, C.Orange, Modifier.padding(start = 3.dp))
    }
}

private fun petName(vm: AppVM) = vm.pref("pet_name", "لونی").ifBlank { "لونی" }
private fun petColor(vm: AppVM) = vm.pref("pet_color", "0").toIntOrNull() ?: 0
private fun petAcc(vm: AppVM, level: Int): String {
    val id = vm.pref("pet_acc", "none")
    val need = Pet.accessories.firstOrNull { it.first == id }?.second ?: 1
    return if (level >= need) id else "none"
}

// ------------------------------------------------------------------ home card
@Composable
fun GameCard(vm: AppVM, g: GameState, today: LocalDate) {
    val mood = Pet.mood(g.streak, g.activeDays, today)
    Panel(Modifier.pressable { vm.push(Screen.Game) }, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PetView(Pet.stage(g.level.n), mood, petColor(vm), petAcc(vm, g.level.n), 84.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(petName(vm), 17.sp, FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (g.streak.current > 0) FlamePill(g.streak.current)
                }
                Txt("سطح ${Fa.n(g.level.n)} · ${g.level.title}", 13.sp, color = C.Muted, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
                XpBar(g.level.xpIntoLevel.toFloat() / g.level.xpForNext)
                Txt(
                    if (g.streak.atRisk) "امروز لاگ بزن تا استریک ${Fa.n(g.streak.current)} روزه‌ت نپره 🔥"
                    else "${Fa.n(g.level.xpIntoLevel)} از ${Fa.n(g.level.xpForNext)} امتیاز تا سطح بعد",
                    12.sp, color = if (g.streak.atRisk) C.Orange else C.Muted, modifier = Modifier.padding(top = 6.dp), lineHeight = 17.sp,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ the hub
private val petTaps = listOf("هیی قلقلکم نده! 😆", "دوستت دارم 💗", "امروز خیلی خوبی!", "یه لیوان آب بخوریم؟ 💧", "افتخار می‌کنم بهت ✨", "بریم یه لاگ بزنیم؟")

@Composable
fun GameScreen(vm: AppVM) {
    val s = vm.snap ?: return
    val today = rememberToday()
    val g = remember(s, vm.house, today, vm.pref("prep_done", "")) { vm.gameState() } ?: run { vm.pop(); return }
    val mood = Pet.mood(g.streak, g.activeDays, today)
    var bubble by remember { mutableStateOf<String?>(null) }
    var rename by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf("") }
    val stage = Pet.stage(g.level.n)
    val acc = petAcc(vm, g.level.n)

    Page {
        TopBar("دنیای من", onBack = { vm.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // hero
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(PetColors[petColor(vm).coerceIn(0, PetColors.lastIndex)].copy(alpha = 0.55f), C.Surface)))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Txt(bubble ?: Pet.line(mood, petName(vm)), 14.sp, FontWeight.Medium, align = TextAlign.Center, lineHeight = 21.sp, modifier = Modifier.padding(bottom = 6.dp))
                PetView(stage, mood, petColor(vm), acc, 210.dp, onTap = { bubble = petTaps.random() })
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.pressable(role = null) { nameDraft = petName(vm); rename = true }) {
                    Txt(petName(vm), 22.sp, FontWeight.Bold)
                    Icon(Icons.Rounded.Edit, "تغییر اسم", tint = C.Muted, modifier = Modifier.padding(start = 6.dp).size(16.dp))
                }
                Txt("${Pet.stageName(stage)} · سطح ${Fa.n(g.level.n)} ${g.level.title}", 13.sp, color = C.Muted, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
                XpBar(g.level.xpIntoLevel.toFloat() / g.level.xpForNext)
                Txt("${Fa.n(g.level.xpIntoLevel)} / ${Fa.n(g.level.xpForNext)} امتیاز تا سطح ${Fa.n(g.level.n + 1)}", 12.sp, color = C.Muted, modifier = Modifier.padding(top = 6.dp))
            }

            // streak
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocalFireDepartment, null, tint = C.Orange, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Txt("${Fa.n(g.streak.current)} روز پشت‌سرهم", 18.sp, FontWeight.Bold)
                        Txt("بهترین رکورد: ${Fa.n(g.streak.best)} روز", 12.sp, color = C.Muted)
                    }
                    Txt("${Fa.n(g.xp)} امتیاز", 13.sp, FontWeight.Bold, C.Pink)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    for (i in 13 downTo 0) {
                        val d = today.minusDays(i.toLong())
                        val on = d in g.activeDays
                        Box(
                            Modifier.size(18.dp).clip(CircleShape).background(if (on) C.Orange else C.SurfaceAlt)
                                .let { if (d == today) it.border(BorderStroke(2.dp, C.Orange), CircleShape) else it },
                        )
                    }
                }
                Txt(
                    when {
                        g.streak.atRisk -> "امروز هنوز ثبت نکردی؛ تا نیمه‌شب وقت داری."
                        g.streak.doneToday -> "عالی! امروز ثبت شد."
                        else -> "با ثبت یه لاگ، استریک جدید رو شروع کن."
                    },
                    12.sp, color = if (g.streak.atRisk) C.Orange else C.Muted, modifier = Modifier.padding(top = 10.dp),
                )
                Txt("استریک روزهای پشت‌سرهمیه که لاگ داشتی (پریود، علائم، حال، آب، وزن، یادداشت…). هر چی لاگ کامل‌تر، امتیاز بیشتر.", 11.sp, color = C.Muted, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp))
            }

            // badges
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt("نشان‌ها", 17.sp, FontWeight.Bold, modifier = Modifier.weight(1f))
                    Txt("${Fa.n(g.unlockedCount)} از ${Fa.n(g.badges.size)}", 13.sp, color = C.Muted)
                }
                Spacer(Modifier.height(12.dp))
                g.badges.sortedByDescending { it.unlocked }.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { b -> BadgeTile(b, Modifier.weight(1f)) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            // look
            Panel {
                Txt("ظاهر ${petName(vm)}", 17.sp, FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PetColors.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(c)
                                .let { if (petColor(vm) == i) it.border(BorderStroke(3.dp, C.Ink), CircleShape) else it }
                                .pressable(role = null) { vm.setPref("pet_color", i.toString()) },
                            contentAlignment = Alignment.Center,
                        ) { if (petColor(vm) == i) Icon(Icons.Rounded.Check, null, tint = C.Ink, modifier = Modifier.size(18.dp)) }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pet.accessories.forEach { (id, need) ->
                        val locked = g.level.n < need
                        val sel = acc == id
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (sel) C.Ink else C.SurfaceAlt)
                                .alpha(if (locked) 0.5f else 1f)
                                .pressable(enabled = !locked, role = null) { vm.setPref("pet_acc", id) }.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Txt(Pet.accessoryName(id), 12.sp, FontWeight.Medium, if (sel) Color.White else C.Text, align = TextAlign.Center)
                            if (locked) Txt("🔒 سطح ${Fa.n(need)}", 10.sp, color = C.Muted, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
                Txt("با بالا رفتن سطح، ${petName(vm)} بزرگ‌تر می‌شه و وسیله‌های جدید باز می‌شن.", 11.sp, color = C.Muted, modifier = Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (rename) AppDialog("اسم جدید", { rename = false }, "ذخیره", { vm.setPref("pet_name", nameDraft.trim().take(14)); rename = false }, confirmEnabled = nameDraft.isNotBlank()) {
        Field(nameDraft, { nameDraft = it.take(14) }, "اسم همراهت")
    }
}

@Composable
private fun BadgeTile(b: Badge, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(if (b.unlocked) C.Pink.copy(alpha = 0.12f) else C.SurfaceAlt).padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Txt(b.emoji, 28.sp, modifier = Modifier.alpha(if (b.unlocked) 1f else 0.3f))
        Txt(b.title, 12.sp, FontWeight.Bold, if (b.unlocked) C.Text else C.Muted, Modifier.padding(top = 4.dp), align = TextAlign.Center, lineHeight = 16.sp)
        if (!b.unlocked) {
            Txt("${Fa.n(b.shown)}/${Fa.n(b.need)}", 11.sp, color = C.Muted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

// ------------------------------------------------------------------ celebrations
@Composable
fun GameDialogs(vm: AppVM) {
    val level = vm.newLevel
    val badges = vm.newBadges
    if (badges.isNotEmpty()) {
        AppDialog("🎉 نشان جدید!", { vm.dismissGame() }, "عالیه", { vm.dismissGame() }) {
            badges.forEach { b ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt(b.emoji, 34.sp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Txt(b.title, 16.sp, FontWeight.Bold)
                        Txt(b.desc, 12.sp, color = C.Muted)
                    }
                }
            }
        }
    } else if (level != null) {
        AppDialog("⭐ سطح ${Fa.n(level)}!", { vm.dismissGame() }, "ادامه بدیم", { vm.dismissGame() }) {
            Txt("به سطح ${Fa.n(level)} رسیدی. ${vm.pref("pet_name", "لونی")} بزرگ‌تر شد و شاید وسیله‌ی جدیدی باز شده باشه!", 14.sp, color = C.Muted, lineHeight = 21.sp)
        }
    }
}

// ------------------------------------------------------------------ tomorrow's mood
private class Forecast(val feel: String, val tipHer: String, val tipHim: String)

private fun forecast(p: Phase?): Forecast = when (p) {
    Phase.MENSTRUAL -> Forecast("خسته‌تر و آروم‌تر از معمول؛ بدن به استراحت نیاز داره.", "کیسه‌آب‌گرم، چای زنجبیل و برنامه‌ی سبک.", "یه نوشیدنی گرم براش ببر و کارهای سنگین رو خودت بردار.")
    Phase.FOLLICULAR -> Forecast("انرژی داره بالا می‌ره؛ حس شروع و خلاقیت.", "روز خوبیه برای کارهای جدید و ورزش.", "پیشنهاد یه برنامه‌ی بیرون یا کار جدید بده.")
    Phase.FERTILE, Phase.OVULATION -> Forecast("پرانرژی، اجتماعی و سرحال.", "برای قرار و کارهای گروهی عالیه.", "وقت خوبیه برای یه قرار یا گشت‌وگذار.")
    Phase.LUTEAL -> Forecast("کم‌کم آروم‌تر و درون‌گراتر می‌شه.", "برنامه‌هات رو سبک‌تر بچین و بیشتر بخواب.", "صبور باش و فضای آروم درست کن.")
    Phase.PMS -> Forecast("ممکنه زودرنج‌تر، حساس‌تر یا هوس‌باز باشه؛ کاملاً طبیعیه.", "منیزیم، پیاده‌روی سبک و کمتر کافئین کمک می‌کنه.", "با مهربونی رفتار کن، شوخی‌های حساس نکن و یه خوراکی دوست‌داشتنی بیار.")
    null -> Forecast("", "", "")
}

@Composable
fun PredictCard(vm: AppVM, engine: CycleEngine?, ov: Overview?, brain: dev.imhamid.period.engine.Brain?, isHer: Boolean, today: LocalDate, name: String) {
    if (engine == null || ov == null || !ov.hasData) return
    val s = vm.snap ?: return
    val tomorrow = today.plusDays(1)
    val pt = engine.phaseOn(tomorrow) ?: return
    val pn = engine.phaseOn(today)
    val f = forecast(pt)
    // what she usually logs in this phase (needs a few samples before we claim a pattern)
    val usual = remember(s.days, engine, pt) {
        if (!isHer) null else s.days.entries
            .filter { it.key < today && engine.phaseOn(it.key) == pt }
            .flatMap { it.value.moods }
            .groupingBy { it }.eachCount().entries.maxByOrNull { it.value }
            ?.takeIf { it.value >= 3 }
    }
    val moodLabel = usual?.let { u -> Catalog.moods.firstOrNull { it.id == u.key }?.label }
    // personal pattern: what she usually logs this many days before her period (needs 3+ comparable cycles)
    val pats = remember(brain, tomorrow) { if (isHer) brain?.patternsOn(tomorrow).orEmpty() else emptyList() }
    Panel(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("🔮", 22.sp)
            Spacer(Modifier.width(8.dp))
            Txt(if (isHer) "فردا چطور ممکنه باشی؟" else "فردا $name چطور ممکنه باشه؟", 16.sp, FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(phaseColor(pt).copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                Txt(Fa.phaseName(pt), 11.sp, FontWeight.Medium, phaseColor(pt))
            }
        }
        Txt(f.feel, 14.sp, modifier = Modifier.padding(top = 10.dp), lineHeight = 21.sp)
        if (pn != pt) Txt("فاز از ${Fa.phaseName(pn)} به ${Fa.phaseName(pt)} عوض می‌شه.", 12.sp, FontWeight.Medium, C.Muted, Modifier.padding(top = 6.dp))
        pats.forEach { pt0 ->
            val label = if (pt0.kind == "symptom") Catalog.symptoms.firstOrNull { it.id == pt0.id }?.label else Catalog.moods.firstOrNull { it.id == pt0.id }?.label
            if (label != null) Txt("معمولاً این موقع «$label» داری (${Fa.n(pt0.pct)}٪ از ${Fa.n(pt0.cycles)} چرخه).", 12.sp, FontWeight.Medium, C.Pink, Modifier.padding(top = 6.dp), lineHeight = 18.sp)
        }
        if (pats.isEmpty() && moodLabel != null) Txt("توی این فاز معمولاً «$moodLabel» ثبت می‌کنی (${Fa.n(usual!!.value)} بار).", 12.sp, FontWeight.Medium, C.Pink, Modifier.padding(top = 6.dp), lineHeight = 18.sp)
        Txt("💡 ${if (isHer) f.tipHer else f.tipHim}", 13.sp, color = C.Muted, modifier = Modifier.padding(top = 8.dp), lineHeight = 19.sp)
        Txt("این یه پیش‌بینیه از روی چرخه‌ی ثبت‌شده (±${Fa.n(ov.variability)} روز)؛ ممکنه با حس واقعی فرق کنه.", 11.sp, color = C.Muted.copy(alpha = 0.8f), modifier = Modifier.padding(top = 8.dp), lineHeight = 16.sp)
    }
}

// ------------------------------------------------------------------ get ready for the period
private val prepItems = listOf(
    "prep_pads" to "نوار بهداشتی یا تامپون تو کیفت باشه",
    "prep_snack" to "یه خوراکی دوست‌داشتنی (مثلاً شکلات تلخ) بخر",
    "prep_heat" to "کیسه‌آب‌گرم یا گرمکن آماده کن",
    "prep_clothes" to "لباس راحت و تیره دم دست باشه",
    "prep_pain" to "اگه معمولاً درد داری، مسکنی که پزشک گفته رو چک کن",
    "prep_tea" to "چای گیاهی و آب کنارت باشه",
)

@Composable
fun PrepCard(vm: AppVM, ov: Overview?) {
    val days = ov?.daysToPeriod ?: return
    val next = ov.nextPeriod ?: return
    if (days !in 1..3 || ov.periodDay != null || ov.lateDays > 0) return
    val key = next.toString()
    val checked = vm.pref("prep_$key", "").split(',').filter { it.isNotBlank() }.toSet()
    val all = checked.size >= prepItems.size
    Panel(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("🎒", 22.sp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Txt("آماده‌ی پریود شو", 16.sp, FontWeight.Bold)
                Txt(if (days == 1) "احتمالاً فردا شروع می‌شه" else "حدود ${Fa.n(days)} روز دیگه شروع می‌شه", 12.sp, color = C.Muted)
            }
            Txt("${Fa.n(checked.size)}/${Fa.n(prepItems.size)}", 13.sp, FontWeight.Bold, C.Pink)
        }
        Spacer(Modifier.height(10.dp))
        prepItems.forEach { (id, text) ->
            val on = id in checked
            Row(
                Modifier.fillMaxWidth().pressable(role = null) { vm.togglePrep(key, id, prepItems.size) }.padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(if (on) C.Green else C.SurfaceAlt),
                    contentAlignment = Alignment.Center,
                ) { if (on) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                Spacer(Modifier.width(12.dp))
                Txt(text, 14.sp, color = if (on) C.Muted else C.Text, modifier = Modifier.weight(1f), lineHeight = 20.sp)
            }
        }
        if (all) Txt("آماده‌ای! 💪 ۱۵ امتیاز گرفتی.", 13.sp, FontWeight.Bold, C.Green, Modifier.padding(top = 8.dp))
    }
}
