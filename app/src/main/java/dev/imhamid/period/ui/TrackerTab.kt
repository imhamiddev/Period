package dev.imhamid.period.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Info
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.lerp
import dev.imhamid.period.engine.toEngine
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.imhamid.period.data.Snapshot
import dev.imhamid.period.engine.CycleEngine
import dev.imhamid.period.engine.Phase
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.roundToInt

private class CycleStats(val avgPeriod: Int?, val avgCycle: Int?, val rows: List<CycleRow>)
class CycleRow(val start: LocalDate, val periodLen: Int, val cycleLen: Int?, val ovulationOffset: Int)

private fun cycleStats(s: Snapshot): CycleStats {
    val periods = CycleEngine.derivePeriods(s.logs).sortedBy { it.start }
    val lens = periods.zipWithNext { a, b -> ChronoUnit.DAYS.between(a.start, b.start).toInt() }.filter { it in 15..60 }
    val rows = periods.mapIndexed { i, p ->
        val next = periods.getOrNull(i + 1)
        val cl = next?.let { ChronoUnit.DAYS.between(p.start, it.start).toInt() }
        CycleRow(p.start, p.length, cl, ((cl ?: s.owner?.cycleLength ?: 28) - (s.owner?.lutealLength ?: 14)))
    }.reversed()
    return CycleStats(
        periods.takeIf { it.isNotEmpty() }?.map { it.length }?.average()?.roundToInt(),
        lens.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
        rows,
    )
}

@Composable
fun TrackerTab(vm: AppVM) {
    val s = vm.snap ?: return
    val isHer = s.me.role == "her"
    var seg by remember { mutableIntStateOf(0) }
    val name = s.owner?.name?.takeIf { it.isNotBlank() } ?: "پارتنرت"
    val segColors = listOf(C.Pink, PhasePal.Pms, C.Blue)
    Column(Modifier.fillMaxSize().background(C.Paper).statusBarsPadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = LocalBarSpace.current), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Txt("ترکر", 22.sp, FontWeight.Bold)
            Txt(if (isHer) "همه‌چیز درباره‌ی چرخه و سلامت تو" else "چرخه و حال‌وهوای $name، ساده و قابل‌فهم", 13.sp, color = C.Muted)
        }
        SegTabs(listOf("خلاصه", "آمار ثبت‌ها", "سلامت"), seg, { seg = it }, color = segColors[seg])
        when (seg) {
            0 -> OverviewTab(vm, s)
            1 -> LogCountTab(vm, s)
            else -> HealthTab(vm, s)
        }
        Spacer(Modifier.height(12.dp))
    }
}

// ============================================================================ overview (new)
@Composable
private fun OverviewTab(vm: AppVM, s: Snapshot) {
    val isHer = s.me.role == "her"
    val today = rememberToday()
    val owner = s.owner
    val engine = remember(owner, s.logs, today) { owner?.toEngine(today, s.logs) }
    val ov = remember(engine) { engine?.overview() }
    val cs = remember(s.logs, s.owner) { cycleStats(s) }
    val name = owner?.name?.takeIf { it.isNotBlank() } ?: "پارتنرت"

    if (ov == null || !ov.hasData) {
        Panel {
            Txt("هنوز داده‌ای نیست", 18.sp, FontWeight.Bold)
            Txt(if (isHer) "اولین پریودت رو ثبت کن تا خلاصه و پیش‌بینی‌ها اینجا ساخته بشن." else "وقتی $name چرخه‌ش رو ثبت کنه، خلاصه‌ی ساده‌ش اینجا نشون داده می‌شه.", 14.sp, color = C.Muted, modifier = Modifier.padding(top = 6.dp))
        }
        return
    }

    val tint = phaseColor(ov.phase)
    val on = phaseOnColor(ov.phase)
    val mood = faceOfDay(s.days[today]) ?: faceOfPhase(ov.phase)
    val day = ov.periodDay ?: ov.cycleDay ?: 1

    // ---- hero
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(tint, lerp(tint, Color.White, 0.4f))))) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(if (isHer) "امروز تو" else "امروزِ $name", 13.sp, FontWeight.Medium, on.copy(alpha = 0.85f))
                Txt(Fa.phaseName(ov.phase), 28.sp, FontWeight.Bold, on, lineHeight = 36.sp)
                Txt(Fa.phaseHint(ov.phase), 13.sp, color = on.copy(alpha = 0.92f), lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroPill(if (ov.periodDay != null) "روز ${Fa.n(day)} پریود" else "روز ${Fa.n(day)} چرخه", on)
                    val next = when {
                        ov.lateDays > 0 -> "${Fa.n(ov.lateDays)} روز تأخیر"
                        ov.daysToPeriod != null -> "پریود ${Fa.daysText(ov.daysToPeriod)}"
                        else -> null
                    }
                    if (next != null) HeroPill(next, on)
                }
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(104.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.38f))) {
                Mascot(mood, lerp(tint, Color.White, 0.15f), Modifier.size(104.dp).clip(CircleShape), scale = 1f)
            }
        }
    }

    // ---- what it means / what to do
    val tip = if (isHer) Fa.herTip(ov.phase) else Fa.partnerTip(ov.phase, name, Fa.isPartnerLabel(s.activePair?.label))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(C.AmberSoft).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(C.Amber), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Favorite, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(10.dp))
            Txt(if (isHer) "نکته‌ی امروز" else "امروز چی‌کار کنم؟", 16.sp, FontWeight.Bold)
        }
        Txt(tip, 15.sp, lineHeight = 24.sp, modifier = Modifier.padding(top = 8.dp))
    }

    // ---- colourful stat tiles
    val tiles = listOfNotNull(
        ov.nextPeriod?.let { Tile("پریود بعدی", Fa.daysText(ov.daysToPeriod ?: 0), Fa.range(it, ov.variability), Icons.Rounded.WaterDrop, C.Pink) },
        ov.pmsStart?.let { Tile("شروع PMS", if (ov.inPms) "همین الان" else Fa.daysText(ov.daysToPms ?: 0), Fa.date(it), Icons.Rounded.Info, PhasePal.Pms) },
        ov.ovulation?.let { Tile("تخمک‌گذاری", Fa.daysText(ov.daysToOvulation ?: 0), Fa.date(it), Icons.Rounded.Favorite, PhasePal.Ovulation) },
        Tile("میانگین چرخه", cs.avgCycle?.let { "${Fa.n(it)} روز" } ?: "—", cs.avgPeriod?.let { "پریود ${Fa.n(it)} روزه" } ?: "", Icons.Rounded.CalendarMonth, PhasePal.Follicular),
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t -> ColorTile(t, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    // ---- mood of the last 7 days
    val days = remember(today) { (6 downTo 0).map { today.minusDays(it.toLong()) } }
    Panel {
        Txt(if (isHer) "حال‌وهوای هفته‌ی تو" else "حال‌وهوای $name تو این هفته", 17.sp, FontWeight.Bold)
        Txt("هر چهره یعنی حال اون روز؛ دایره‌ی خالی یعنی چیزی ثبت نشده", 12.sp, color = C.Muted, modifier = Modifier.padding(top = 2.dp, bottom = 14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            days.forEach { d ->
                val k = faceOfDay(s.days[d])
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (k != null) Face(phaseColor(engine?.phaseOn(d)), k, 36.dp)
                    else Box(Modifier.size(36.dp).clip(CircleShape).background(C.Track.copy(alpha = 0.5f)))
                    Txt(Fa.jalaliDay(d), 12.sp, if (d == today) FontWeight.Bold else FontWeight.Normal, if (d == today) C.Pink else C.Muted, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }

    // ---- regularity
    val reg = when {
        ov.variability <= 2 -> Triple("منظم", C.Green, "چرخه خیلی قابل‌پیش‌بینیه")
        ov.variability <= 4 -> Triple("نسبتاً منظم", C.Amber, "گاهی چند روز جابه‌جا می‌شه")
        else -> Triple("نامنظم", C.Orange, "پیش‌بینی‌ها تقریبی‌ان")
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(C.Surface).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(reg.second.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.ShowChart, null, tint = reg.second, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.padding(horizontal = 12.dp).weight(1f)) {
            Txt("نظم چرخه", 14.sp, color = C.Muted)
            Txt(reg.first, 17.sp, FontWeight.Bold, reg.second)
            Txt(reg.third, 12.sp, color = C.Muted)
        }
        Txt("±${Fa.n(ov.variability)} روز", 14.sp, FontWeight.Medium, reg.second)
    }

    // ---- phases primer (so a partner can understand every phase)
    val cur = Content.phaseIndex(ov.phase)
    Txt("آشنایی با فازها", 17.sp, FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(Content.phases) { i, p ->
            Column(
                Modifier.width(132.dp).clip(RoundedCornerShape(22.dp)).background(p.color.copy(alpha = 0.16f))
                    .border(if (i == cur) 2.dp else 0.dp, p.color, RoundedCornerShape(22.dp))
                    .pressable { vm.push(Screen.PhaseInfo(i)) }.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Uterus(72.dp, p.soft)
                Txt(p.short, 15.sp, FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                Txt(if (i == cur) "الان اینجاست" else "فاز ${Fa.n(p.index)} از ۴", 11.sp, color = C.Muted)
            }
        }
    }
}

private class Tile(val label: String, val value: String, val sub: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val color: Color)

@Composable
private fun ColorTile(t: Tile, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(t.color.copy(alpha = 0.16f)).padding(14.dp)) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(t.color), contentAlignment = Alignment.Center) {
            Icon(t.icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Txt(t.value, 18.sp, FontWeight.Bold, modifier = Modifier.padding(top = 10.dp), maxLines = 1)
        Txt(t.label, 13.sp, FontWeight.Medium, C.Muted)
        if (t.sub.isNotBlank()) Txt(t.sub, 11.sp, color = C.Muted, maxLines = 1)
    }
}

@Composable
private fun HeroPill(text: String, on: Color) {
    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(on.copy(alpha = 0.18f)).padding(horizontal = 12.dp, vertical = 5.dp)) {
        Txt(text, 12.sp, FontWeight.Medium, on, maxLines = 1)
    }
}

// ============================================================================ log count
@Composable
private fun LogCountTab(vm: AppVM, s: Snapshot) {
    val isHer = s.me.role == "her"
    val cs = remember(s.logs, s.owner) { cycleStats(s) }
    val flowCounts = remember(s.days) {
        s.days.values.mapNotNull { Fa.flowOf(it.symptoms)?.let { f -> Catalog.normalizeFlow(f) } }.groupingBy { it }.eachCount()
    }
    val symCounts = remember(s.days) { s.days.values.flatMap { Fa.realSymptoms(it.symptoms) }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value } }
    val moodCounts = remember(s.days) { s.days.values.flatMap { it.moods }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value } }
    val medCounts = remember(s.health) { s.health.values.flatMap { it.medicines }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value } }

    Panel(Modifier.pressable { vm.push(Screen.MyCycles) }) {
        SectionHeader("چرخه‌های من", onMore = { vm.push(Screen.MyCycles) })
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("میانگین پریود", cs.avgPeriod?.let { "${Fa.n(it)} روز" } ?: "—", Icons.Rounded.WaterDrop, Modifier.weight(1f))
            StatTile("میانگین چرخه", cs.avgCycle?.let { "${Fa.n(it)} روز" } ?: "—", Icons.Rounded.CalendarMonth, Modifier.weight(1f), PhasePal.Pms)
        }
    }

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(C.Red), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.WaterDrop, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
            Txt("جریان خونریزی", 18.sp, FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) { Catalog.flows.forEach { f -> FlowOpt(f.id, false, flowCounts[f.id] ?: 0, null, Modifier.weight(1f)) } }
    }

    CountPanel("علائم", C.Pink, Icons.Rounded.WaterDrop, symCounts.map { Triple(Catalog.symptom(it.key)?.icon ?: Icons.Rounded.Circle, Catalog.symptom(it.key)?.label ?: Fa.symptomName(it.key), it.value) })
    CountPanel("حال‌وهوا", PhasePal.Follicular, Icons.Rounded.Favorite, moodCounts.map { Triple(Catalog.mood(it.key)?.icon ?: Icons.Rounded.Circle, Catalog.mood(it.key)?.label ?: it.key, it.value) })
    PatternPanel(s)
    if (isHer) CountPanel("پیشگیری و دارو", C.Blue, Icons.Rounded.Info, medCounts.map { Triple(Catalog.medicine(it.key)?.icon ?: Icons.Rounded.Circle, Catalog.medicine(it.key)?.label ?: it.key, it.value) })
}

@Composable
private fun PatternPanel(s: Snapshot) {
    val today = rememberToday()
    val rows = remember(s.days, s.logs, today) { Insights.patterns(s, today) }
    Panel {
        Txt("الگوی علائم در چرخه", 18.sp, FontWeight.Bold)
        Txt("هر علامت یا حال‌وهوا بیشتر تو کدوم فاز پیش میاد", 13.sp, color = C.Muted, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
        if (rows.isEmpty()) {
            Txt("برای دیدن الگو، چند چرخه علائم و حال‌وهوا ثبت کن.", 14.sp, color = C.Muted)
            return@Panel
        }
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            rows.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(C.PinkSoft), contentAlignment = Alignment.Center) { Icon(r.icon, null, tint = C.Pink, modifier = Modifier.size(22.dp)) }
                    Column(Modifier.padding(horizontal = 12.dp).weight(1f)) {
                        Txt(r.label, 15.sp, FontWeight.Medium)
                        Txt(r.topPhase?.let { "بیشتر در فاز ${Content.phases[it].short}" } ?: "بین فازها پراکنده‌ست", 12.sp, color = C.Muted)
                    }
                    val mx = (r.perPhase.maxOrNull() ?: 1).coerceAtLeast(1)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.height(38.dp)) {
                        r.perPhase.forEachIndexed { i, n ->
                            Box(Modifier.width(13.dp).height((38 * n / mx.toFloat()).coerceAtLeast(3f).dp).clip(RoundedCornerShape(4.dp)).background(Content.phases[i].color.copy(alpha = if (n == 0) 0.25f else 1f)))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Content.phases.forEach { LegendDot(it.color, it.short) } }
    }
}

@Composable
private fun CountPanel(title: String, accent: Color, headIcon: androidx.compose.ui.graphics.vector.ImageVector, items: List<Triple<androidx.compose.ui.graphics.vector.ImageVector, String, Int>>) {
    var all by remember { mutableStateOf(false) }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) { Icon(headIcon, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
            Txt(title, 18.sp, FontWeight.Bold, modifier = Modifier.padding(start = 10.dp).weight(1f))
            if (items.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 3.dp)) { Txt("${Fa.n(items.sumOf { it.third })} ثبت", 12.sp, FontWeight.Medium, C.Text) }
        }
        Spacer(Modifier.height(12.dp))
        if (items.isEmpty()) {
            Txt("هنوز چیزی ثبت نشده.", 14.sp, color = C.Muted)
            return@Panel
        }
        val shown = if (all) items else items.take(8)
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            shown.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { (e, l, n) -> CircleOpt(e, l, false, null, Modifier.weight(1f), count = n) }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (items.size > 8) {
            Row(Modifier.fillMaxWidth().pressable { all = !all }.padding(top = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Txt(if (all) "کمتر" else "نمایش بیشتر", 14.sp, FontWeight.Medium, C.Pink)
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = C.Pink)
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, tint: Color = C.Pink) {
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(tint.copy(alpha = 0.14f)).padding(14.dp)) {
        Column {
            Txt(value, 20.sp, FontWeight.Bold)
            Txt(label, 12.sp, color = C.Muted)
        }
        Icon(icon, null, tint = tint, modifier = Modifier.align(Alignment.BottomEnd).size(34.dp))
    }
}

// ============================================================================ health
@Composable
private fun HealthTab(vm: AppVM, s: Snapshot) {
    val wu = Units.weightUnit(vm)
    val tu = Units.tempUnit(vm)
    val vu = Units.cupUnit(vm)
    val today = rememberToday()
    var offset by remember { mutableIntStateOf(0) }
    val end = today.plusDays(offset * 7L)
    val days = remember(end) { (6 downTo 0).map { end.minusDays(it.toLong()) } }
    val labels = days.map { Fa.jalaliDay(it) }
    val range = "${Fa.date(days.first(), "d MMM")} – ${Fa.date(days.last(), "d MMM")}"

    val weights = days.map { s.health[it]?.weightKg?.let { v -> Units.kgToDisp(v, wu) } }
    val temps = days.map { s.health[it]?.temperatureC?.let { v -> Units.cToDisp(v, tu) } }
    val waters = days.map { s.health[it]?.waterMl?.let { v -> Units.mlToDisp(v, vu) } }
    val goal = Units.mlToDisp(s.body?.waterGoalMl ?: 2400, vu)

    ChartPanel("وزن (${Units.weightLabel(vm)})", C.Green, weights, labels, range, { offset-- }, { if (offset < 0) offset++ }, atEnd = offset >= 0, goal = null)
    if (vm.prefBool("bmi", true)) BmiPanel(vm, s)
    ChartPanel("دمای بدن (${Units.tempLabel(vm)})", C.Orange, temps, labels, range, { offset-- }, { if (offset < 0) offset++ }, atEnd = offset >= 0, goal = null, minZero = false)
    ChartPanel("آب (${Units.volLabel(vm)})", C.Blue, waters, labels, range, { offset-- }, { if (offset < 0) offset++ }, atEnd = offset >= 0, goal = goal)
}

@Composable
private fun ChartPanel(
    title: String, color: Color, values: List<Double?>, labels: List<String>, range: String,
    onPrev: () -> Unit, onNext: () -> Unit, atEnd: Boolean, goal: Double?, minZero: Boolean = true,
) {
    var line by remember { mutableStateOf(false) }
    var sel by remember(values) { mutableIntStateOf(values.indexOfLast { it != null }.let { if (it < 0) 6 else it }) }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(title, 18.sp, FontWeight.Bold, modifier = Modifier.weight(1f))
            Row(Modifier.clip(RoundedCornerShape(8.dp)).background(C.SurfaceAlt).padding(2.dp)) {
                ModeBtn(Icons.Rounded.BarChart, !line, color) { line = false }
                ModeBtn(Icons.Rounded.ShowChart, line, color) { line = true }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).pressable(role = null) { onPrev() }, contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "قبل", tint = C.Text) }
            Txt(range, 15.sp, FontWeight.Medium, modifier = Modifier.weight(1f), align = TextAlign.Center)
            Box(Modifier.size(36.dp).pressable(enabled = !atEnd, role = null) { onNext() }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "بعد", tint = if (atEnd) C.Track else C.Text)
            }
        }
        val v = values.getOrNull(sel)
        Txt(if (v != null) Fa.digits(fmt1(Math.round(v * 10) / 10.0)) else "—", 24.sp, FontWeight.Bold, color, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        WeekChart(values, labels, color, line, goal, sel, { sel = it }, minZero)
    }
}

@Composable
private fun ModeBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, on: Boolean, color: Color, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(if (on) color else Color.Transparent).pressable { onClick() }.padding(horizontal = 8.dp, vertical = 4.dp)) {
        Icon(icon, null, tint = if (on) Color.White else C.Muted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun WeekChart(values: List<Double?>, labels: List<String>, color: Color, line: Boolean, goal: Double?, sel: Int, onSel: (Int) -> Unit, minZero: Boolean) {
    val present = values.filterNotNull()
    val maxV = maxOf(present.maxOrNull() ?: 1.0, goal ?: 0.0) * 1.12
    val minV = if (minZero || present.isEmpty()) 0.0 else (present.min() - 1.0)
    val span = (maxV - minV).coerceAtLeast(0.1)
    val h = 150.dp
    Column {
        Box(Modifier.fillMaxWidth().height(h)) {
            if (line) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val hh = size.height
                    val step = w / values.size
                    fun x(i: Int) = step * (i + 0.5f)
                    fun y(v: Double) = (hh - ((v - minV) / span * hh)).toFloat()
                    val pts = values.mapIndexedNotNull { i, v -> v?.let { Offset(x(i), y(it)) } }
                    if (pts.size >= 2) {
                        val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
                        val fill = Path().apply { addPath(path); lineTo(pts.last().x, hh); lineTo(pts.first().x, hh); close() }
                        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0f))))
                        drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                    }
                    pts.forEach { drawCircle(Color.White, 6.dp.toPx(), it); drawCircle(color, 4.dp.toPx(), it) }
                    goal?.let { gy -> drawLine(color, Offset(0f, y(gy)), Offset(w, y(gy)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))) }
                }
                Row(Modifier.fillMaxSize()) { values.indices.forEach { i -> Box(Modifier.weight(1f).fillMaxSize().pressable(role = null) { onSel(i) }) } }
            } else {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    values.forEachIndexed { i, v ->
                        Box(Modifier.weight(1f).fillMaxSize().pressable(role = null) { onSel(i) }, contentAlignment = Alignment.BottomCenter) {
                            val f = if (v == null) 0.0 else ((v - minV) / span).coerceIn(0.0, 1.0)
                            Box(
                                Modifier.fillMaxWidth().height(h * f.toFloat().coerceAtLeast(if (v == null) 0f else 0.03f))
                                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                    .background(if (i == sel) color else color.copy(alpha = 0.35f)),
                            )
                        }
                    }
                }
                goal?.let { g ->
                    Canvas(Modifier.fillMaxSize()) {
                        val gy = (size.height - ((g - minV) / span * size.height)).toFloat()
                        drawLine(color, Offset(0f, gy), Offset(size.width, gy), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) { labels.forEachIndexed { i, l -> Txt(l, 12.sp, if (i == sel) FontWeight.Bold else FontWeight.Normal, if (i == sel) color else C.Muted, Modifier.weight(1f), TextAlign.Center) } }
    }
}

// ---------------------------------------------------------------- BMI
@Composable
private fun BmiPanel(vm: AppVM, s: Snapshot) {
    val latestKg = s.health.entries.filter { it.value.weightKg != null }.maxByOrNull { it.key }?.value?.weightKg ?: s.body?.weightKg
    val bmi = Bmi.of(latestKg, s.body?.heightCm)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("شاخص توده بدنی (BMI)", 18.sp, FontWeight.Bold, modifier = Modifier.weight(1f))
            if (bmi != null) {
                val b = Bmi.band(bmi)
                Box(Modifier.clip(RoundedCornerShape(6.dp)).background(b.color).padding(horizontal = 10.dp, vertical = 2.dp)) { Txt(b.label, 12.sp, FontWeight.Medium, Color.White) }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (bmi == null) {
            Txt(if (s.me.role == "her") "برای محاسبه‌ی BMI قد و وزنت رو تو اطلاعات شخصی وارد کن." else "هنوز قد و وزنی ثبت نشده.", 14.sp, color = C.Muted)
            if (s.me.role == "her") {
                Spacer(Modifier.height(10.dp))
                OutlinePill("اطلاعات شخصی", { vm.push(Screen.PersonalInfo) })
            }
            return@Panel
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BmiGauge(bmi, Modifier.size(240.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 70.dp)) {
                Txt(Fa.digits(fmt1(Math.round(bmi * 10) / 10.0)), 40.sp, FontWeight.Bold, lineHeight = 46.sp)
                Txt("kg/m²", 12.sp, color = C.Muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        val cur = Bmi.band(bmi)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Bmi.bands.forEach { b ->
                val sel = b === cur
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(b.color))
                    Txt(b.label, 14.sp, if (sel) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(start = 10.dp).weight(1f))
                    val r = when {
                        b.from == 0.0 -> "< ${Fa.digits(fmt1(b.to))}"
                        b.to >= 1000 -> "≥ ${Fa.digits(fmt1(b.from))}"
                        else -> "${Fa.digits(fmt1(b.from))} – ${Fa.digits(fmt1(b.to - 0.1))}"
                    }
                    Txt(r, 13.sp, if (sel) FontWeight.Bold else FontWeight.Normal, if (sel) C.Text else C.Muted)
                }
            }
        }
    }
}

@Composable
private fun BmiGauge(bmi: Double, modifier: Modifier) {
    val bg = C.Surface
    Canvas(modifier) {
        val stroke = 26.dp.toPx()
        val pad = stroke / 2 + 4.dp.toPx()
        val d = size.minDimension - pad * 2
        val tl = Offset(pad, pad)
        val sz = Size(d, d)
        val total = 270f
        val start0 = 135f
        val lo = 12.0
        val hi = 42.0
        fun frac(v: Double) = ((v.coerceIn(lo, hi) - lo) / (hi - lo)).toFloat()
        Bmi.bands.forEach { b ->
            val a = frac(b.from.coerceAtLeast(lo))
            val z = frac(b.to.coerceAtMost(hi))
            if (z > a) drawArc(b.color, start0 + a * total + 0.8f, (z - a) * total - 1.6f, false, tl, sz, style = Stroke(stroke))
        }
        val ang = Math.toRadians((start0 + frac(bmi) * total).toDouble())
        val cx = size.width / 2
        val cy = size.height / 2
        val r = d / 2
        val tip = Offset(cx + (r * 0.55f * Math.cos(ang)).toFloat(), cy + (r * 0.55f * Math.sin(ang)).toFloat())
        drawLine(Color(0xFF4CAF50), Offset(cx, cy), tip, 6.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(bg, 11.dp.toPx(), Offset(cx, cy))
        drawCircle(Color(0xFF4CAF50), 11.dp.toPx(), Offset(cx, cy), style = Stroke(4.dp.toPx()))
    }
}

// ============================================================================ my cycles
@Composable
fun MyCyclesScreen(vm: AppVM) {
    val s = vm.snap ?: return
    val isHer = s.me.role == "her"
    val cs = remember(s.logs, s.owner) { cycleStats(s) }
    var filter by remember { mutableIntStateOf(0) }
    val today = rememberToday()
    val pms = s.owner?.pmsDays ?: 5
    val maxDays = remember(cs, today) { max(28, cs.rows.maxOfOrNull { historyDays(it, today) } ?: 28) }
    Page {
        TopBar("چرخه‌های من", onBack = { vm.pop() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("میانگین پریود", cs.avgPeriod?.let { "${Fa.n(it)} روز" } ?: "—", Icons.Rounded.WaterDrop, Modifier.weight(1f))
                    StatTile("میانگین چرخه", cs.avgCycle?.let { "${Fa.n(it)} روز" } ?: "—", Icons.Rounded.CalendarMonth, Modifier.weight(1f))
                }
                if (isHer) {
                    Spacer(Modifier.height(12.dp))
                    BigButton("ویرایش پریود", { vm.push(Screen.EditPeriod) })
                }
            }
            if (isHer) ReportPanel(vm, s)
            Panel {
                Txt("تاریخچه‌ی چرخه‌ها", 18.sp, FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val names = listOf("همه", "پریود", "تخمک‌گذاری", "باروری")
                    items(names.size) { i -> FilterChip(names[i], filter == i) { filter = i } }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(Phase.MENSTRUAL, Phase.FERTILE, Phase.OVULATION, Phase.PMS).forEach { LegendDot(phaseColor(it), Fa.phaseName(it)) }
                }
                Spacer(Modifier.height(12.dp))
                if (cs.rows.isEmpty()) Txt("هنوز پریودی ثبت نشده.", 14.sp, color = C.Muted)
                cs.rows.forEachIndexed { i, r ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(vertical = 12.dp).height(1.dp).background(C.Line))
                    CycleHistoryRow(r, filter, maxDays, today, pms)
                }
                if (isHer) {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(C.SurfaceAlt).pressable { vm.push(Screen.EditPeriod) }.padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = C.Pink, modifier = Modifier.size(18.dp))
                        Txt("ثبت چرخه‌ی قبلی", 14.sp, FontWeight.Medium, C.Pink, Modifier.padding(start = 6.dp))
                    }
                }
            }
            CycleLengthPanel(cs.rows)
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Number of days shown for a cycle: its real length, or the days so far for the open one. */
private fun historyDays(r: CycleRow, today: LocalDate): Int =
    r.cycleLen ?: (ChronoUnit.DAYS.between(r.start, today).toInt() + 1).coerceAtLeast(1)

private fun historyPhase(r: CycleRow, idx: Int, pms: Int): Phase {
    val ov = r.ovulationOffset + 1
    val fertileStart = max(ov - 5, r.periodLen + 1)
    return when {
        idx <= r.periodLen -> Phase.MENSTRUAL
        idx == ov -> Phase.OVULATION
        idx in fertileStart..(ov + 1) -> Phase.FERTILE
        r.cycleLen != null && idx > r.cycleLen - pms -> Phase.PMS
        idx < ov -> Phase.FOLLICULAR
        else -> Phase.LUTEAL
    }
}

/** One cycle as a row of day capsules coloured by phase (same widths for every row, so lengths compare at a glance). */
@Composable
private fun CycleHistoryRow(r: CycleRow, filter: Int, maxDays: Int, today: LocalDate, pms: Int) {
    val n = historyDays(r, today)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (r.cycleLen != null) Txt("${Fa.n(r.cycleLen)} روز", 16.sp, FontWeight.Bold)
            else {
                Txt("چرخه‌ی فعلی", 16.sp, FontWeight.Bold)
                Box(Modifier.padding(start = 8.dp).clip(RoundedCornerShape(10.dp)).background(PhasePal.Follicular.copy(alpha = 0.45f)).padding(horizontal = 8.dp, vertical = 1.dp)) {
                    Txt("${Fa.n(n)} روز", 12.sp, FontWeight.Medium, lineHeight = 16.sp)
                }
            }
        }
        Txt("شروع ${Fa.date(r.start, "d MMMM")}", 13.sp, color = C.Muted)
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.SurfaceAlt).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (i in 1..n) {
                val ph = historyPhase(r, i, pms)
                val on = when (filter) {
                    1 -> ph == Phase.MENSTRUAL
                    2 -> ph == Phase.OVULATION
                    3 -> ph == Phase.FERTILE
                    else -> true
                }
                Box(Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(50)).background(phaseColor(ph).copy(alpha = if (on) 1f else 0.18f)))
            }
            if (maxDays > n) Spacer(Modifier.weight((maxDays - n).toFloat()))
        }
    }
}

/** Bar chart of the last (up to 10) finished cycle lengths. */
@Composable
private fun CycleLengthPanel(rows: List<CycleRow>) {
    val lens = rows.mapNotNull { it.cycleLen }.take(10).reversed()
    if (lens.isEmpty()) return
    val lo = lens.min()
    val hi = lens.max()
    val normal = lens.all { it in 21..35 }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt("طول چرخه", 18.sp, FontWeight.Bold)
                Txt(if (lo == hi) "${Fa.n(lo)} روز" else "${Fa.n(lo)} تا ${Fa.n(hi)} روز", 13.sp, color = C.Muted)
            }
            val chip = if (normal) C.Green else C.Orange
            Row(
                Modifier.clip(RoundedCornerShape(16.dp)).background(chip.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (normal) Icon(Icons.Rounded.Check, null, tint = chip, modifier = Modifier.size(14.dp))
                Txt(if (normal) "نرمال" else "خارج از ۲۱ تا ۳۵", 12.sp, FontWeight.Medium, chip, Modifier.padding(start = if (normal) 4.dp else 0.dp), lineHeight = 16.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            lens.forEach { l ->
                val frac = if (hi == lo) 0.7f else 0.4f + 0.6f * (l - lo) / (hi - lo).toFloat()
                Column(Modifier.width(22.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(C.SurfaceAlt), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(frac).clip(RoundedCornerShape(11.dp)).background(C.Pink))
                    }
                    Txt(Fa.n(l), 11.sp, color = C.Muted, modifier = Modifier.padding(top = 6.dp), lineHeight = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun ReportPanel(vm: AppVM, s: Snapshot) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var days by remember { mutableIntStateOf(90) }
    Panel {
        Txt("گزارش برای پزشک", 18.sp, FontWeight.Bold)
        Txt("یه PDF یک‌صفحه‌ای از چرخه، علائم، وزن و دمات برای نشون دادن به پزشک.", 13.sp, color = C.Muted, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(90 to "۳ ماه", 180 to "۶ ماه", 365 to "۱ سال").forEach { (d, l) -> FilterChip(l, days == d) { days = d } }
        }
        Spacer(Modifier.height(14.dp))
        BigButton("ساخت و اشتراک PDF", {
            runCatching { Report.build(ctx, s, days) }
                .onSuccess { Report.share(ctx, it) }
                .onFailure { vm.toast("ساخت گزارش ناموفق بود") }
        })
    }
}
