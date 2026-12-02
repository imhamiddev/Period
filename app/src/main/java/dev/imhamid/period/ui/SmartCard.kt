package dev.imhamid.period.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.imhamid.period.engine.Brain
import dev.imhamid.period.engine.Confidence
import dev.imhamid.period.engine.PredModel

private fun modelName(m: PredModel) = when (m) {
    PredModel.WEIGHTED -> "میانگین وزنی (چرخه‌های اخیر مهم‌ترن)"
    PredModel.MEDIAN5 -> "میانه‌ی ۵ چرخه‌ی اخیر"
    PredModel.MEAN3 -> "میانگین ۳ چرخه‌ی اخیر"
    PredModel.LAST -> "آخرین چرخه"
}

private fun confName(c: Confidence) = when (c) { Confidence.LOW -> "کم"; Confidence.MEDIUM -> "متوسط"; Confidence.HIGH -> "خوب" }
private fun confColor(c: Confidence) = when (c) { Confidence.LOW -> C.Orange; Confidence.MEDIUM -> C.Blue; Confidence.HIGH -> C.Green }

/** The next period as a range, how sure the app is, and what it has learned about this person. */
@Composable
fun SmartCard(brain: Brain?) {
    val f = brain?.forecast ?: return
    val p = brain.personal
    val bt = brain.backtest
    val cleaned = brain.engine.cleaned
    var open by remember { mutableStateOf(false) }
    val col = confColor(f.level)

    val lines = buildList {
        if (bt != null) add("دقت روی چرخه‌های خودت: ${Fa.n(bt.within2)}٪ از پیش‌بینی‌ها با کمتر از ۲ روز اختلاف (از ${Fa.n(bt.points)} چرخه). روش انتخاب‌شده: ${modelName(bt.best)}.")
        else add("با ۵ چرخه‌ی ثبت‌شده، اپ روش‌های مختلف رو روی گذشته‌ی خودت امتحان می‌کنه و بهترین رو برمی‌داره.")
        p.ovulationConfirmed?.let { add("تخمک‌گذاری این چرخه از جهش دمای بدنت (حدود ${Fa.date(it)}) تأیید شد و پریود بعدی از روی اون حساب شده.") }
        p.lutealDays?.let { add("فاز لوتئال تو حدود ${Fa.n(it)} روزه (از دمای بدنت، ${Fa.n(p.lutealCycles)} چرخه) نه ۱۴ روز استاندارد.") }
        p.pmsDays?.let { add("علائم PMS تو معمولاً ${Fa.n(it)} روز قبل از پریود شروع می‌شه (از ${Fa.n(p.pmsCycles)} چرخه).") }
        p.agePrior?.let { add("چون هنوز داده‌ی کمی داری، از میانگین سن‌ت (حدود ${Fa.n(it)} روز) شروع کردیم.") }
        if (cleaned.split > 0) add("یه چرخه‌ی خیلی بلند احتمالاً دو پریود ثبت‌نشده بود؛ به‌صورت دو چرخه حساب شد.")
        if (cleaned.removed > 0) add("${Fa.n(cleaned.removed)} چرخه‌ی خیلی غیرعادی از میانگین کنار گذاشته شد تا پیش‌بینی خراب نشه.")
    }

    Panel(Modifier.pressable(role = null) { open = !open }, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("🧠", 22.sp)
            Spacer(Modifier.width(8.dp))
            Txt("پیش‌بینی هوشمند", 16.sp, FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(col.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                Txt("اطمینان ${confName(f.level)} · ${Fa.n(f.confidence)}٪", 11.sp, FontWeight.Medium, col)
            }
        }
        Txt("پریود بعدی احتمالاً بین ${Fa.date(f.earliest)} تا ${Fa.date(f.latest)}", 15.sp, FontWeight.Medium, modifier = Modifier.padding(top = 10.dp), lineHeight = 22.sp)
        Txt("محتمل‌ترین روز: ${Fa.date(f.next)} · بازه ۸۰٪ احتمال داره", 12.sp, color = C.Muted, modifier = Modifier.padding(top = 2.dp))
        Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(7.dp).clip(CircleShape).background(col.copy(alpha = 0.18f))) {
            Box(Modifier.fillMaxWidth(f.confidence / 100f).height(7.dp).clip(CircleShape).background(col))
        }
        if (f.level == Confidence.LOW || f.cycles < 4) {
            Txt("هنوز دقیق نیست؛ هر چرخه‌ای که ثبت کنی پیش‌بینی بهتر می‌شه (الان ${Fa.n(f.cycles)} چرخه داریم).", 12.sp, FontWeight.Medium, C.Orange, Modifier.padding(top = 8.dp), lineHeight = 18.sp)
        }
        if (open) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lines.forEach { Txt("• $it", 12.sp, color = C.Muted, lineHeight = 18.sp) }
                Txt("همه‌ی این محاسبه‌ها روی خود گوشی انجام می‌شه. پیش‌بینی تقریبیه و روش پیشگیری از بارداری نیست.", 11.sp, color = C.Muted.copy(alpha = 0.8f), lineHeight = 16.sp)
            }
        } else {
            Txt("برای دیدن اینکه چی یاد گرفته، لمس کن", 11.sp, color = C.Muted.copy(alpha = 0.8f), modifier = Modifier.padding(top = 8.dp))
        }
    }
}
