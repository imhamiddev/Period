package dev.imhamid.period.ui

import android.icu.text.SimpleDateFormat
import android.icu.util.Calendar
import android.icu.util.ULocale
import dev.imhamid.period.engine.EventType
import dev.imhamid.period.engine.Phase
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/** Persian helpers: digits, Jalali dates, copy. */
object Fa {
    private val locale = ULocale("fa_IR@calendar=persian")
    private val zone = ZoneId.systemDefault()

    fun digits(s: String): String = buildString {
        for (c in s) append(if (c in '0'..'9') ('۰' + (c - '0')) else c)
    }

    fun n(i: Int): String = digits(i.toString())

    fun date(d: LocalDate, pattern: String = "d MMMM"): String {
        val f = SimpleDateFormat(pattern, locale)
        return f.format(Date.from(d.atStartOfDay(zone).toInstant()))
    }

    /** First day (Gregorian date) of the Jalali month containing [d], and its length. */
    fun jalaliMonth(d: LocalDate): Pair<LocalDate, Int> {
        val cal = Calendar.getInstance(locale)
        cal.timeInMillis = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val dom = cal.get(Calendar.DAY_OF_MONTH)
        val len = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return d.minusDays(dom - 1L) to len
    }

    fun jalaliDay(d: LocalDate): String = date(d, "d")

    val jalaliMonths = listOf("فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور", "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند")

    /** (year, month 1..12, day) of [d] in the Jalali calendar. */
    fun jalaliParts(d: LocalDate): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance(locale)
        cal.timeInMillis = d.atStartOfDay(zone).toInstant().toEpochMilli()
        return Triple(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    fun jalaliMonthLen(y: Int, m: Int): Int {
        val cal = Calendar.getInstance(locale)
        cal.clear()
        cal.set(y, m - 1, 1)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun fromJalali(y: Int, m: Int, day: Int): LocalDate {
        val cal = Calendar.getInstance(locale)
        cal.clear()
        cal.set(y, m - 1, day.coerceIn(1, jalaliMonthLen(y, m)))
        return java.time.Instant.ofEpochMilli(cal.timeInMillis).atZone(zone).toLocalDate()
    }

    fun daysText(n: Int): String = when {
        n == 0 -> "امروز"
        n == 1 -> "فردا"
        n == -1 -> "دیروز"
        n > 1 -> "${n(n)} روز دیگه"
        else -> "${n(-n)} روز پیش"
    }

    fun phaseName(p: Phase?): String = when (p) {
        Phase.MENSTRUAL -> "پریود"
        Phase.FOLLICULAR -> "فولیکولار"
        Phase.FERTILE -> "پنجره‌ی باروری"
        Phase.OVULATION -> "تخمک‌گذاری"
        Phase.LUTEAL -> "لوتئال"
        Phase.PMS -> "PMS"
        null -> "—"
    }

    fun phaseHint(p: Phase?): String = when (p) {
        Phase.MENSTRUAL -> "روزهای پریود"
        Phase.FOLLICULAR -> "انرژی در حال بالا رفتنه"
        Phase.FERTILE -> "احتمال بارداری بالاست"
        Phase.OVULATION -> "اوج پنجره‌ی باروری"
        Phase.LUTEAL -> "آروم‌تر و درون‌گراتر"
        Phase.PMS -> "ممکنه حساس‌تر باشه"
        null -> "اطلاعات کافی نیست"
    }

    private fun <T> pick(vararg v: T): T = v.toList().random()

    // ---- roles & flow intensity
    val roles = listOf("پارتنر", "مادر", "خواهر", "دوست", "دیگر")
    fun isPartnerLabel(label: String?): Boolean =
        label.isNullOrBlank() || label.trim() in listOf("پارتنر", "همسر", "شوهر", "نامزد", "عشق")

    /** Who the connection is to her, from the label she gave them. Decides the tone of every text they receive. */
    enum class Rel { PARTNER, MOTHER, SISTER, FRIEND, OTHER }

    fun relationOf(label: String?): Rel {
        if (isPartnerLabel(label)) return Rel.PARTNER
        return when (label?.trim()) {
            "مادر", "مامان", "مادرجون", "مادربزرگ" -> Rel.MOTHER
            "خواهر", "آبجی", "خواهرجون" -> Rel.SISTER
            "دوست", "رفیق" -> Rel.FRIEND
            else -> Rel.OTHER
        }
    }

    val flows = listOf("flow_spot" to "لکه‌بینی", "flow_light" to "کم", "flow_medium" to "متوسط", "flow_heavy" to "زیاد")
    fun flowOf(ids: List<String>): String? = ids.firstOrNull { it.startsWith("flow_") }
    fun flowName(id: String): String = flows.firstOrNull { it.first == id }?.second ?: id
    fun realSymptoms(ids: List<String>): List<String> = ids.filterNot { it.startsWith("flow_") }

    /** Same text all day (so the Home card does not change on every redraw), a new one tomorrow. */
    private fun <T> pickDay(salt: Int, vararg v: T): T {
        val seed = LocalDate.now().toEpochDay() * 31 + salt
        return v[java.util.Random(seed).nextInt(v.size)]
    }

    private fun supportTip(p: Phase?, name: String): String = when (p) {
        Phase.MENSTRUAL -> pickDay(
            1,
            "$name این روزا ممکنه خسته باشه؛ یه پیام مهربون یا یه چای گرم خیلی کمک می‌کنه",
            "$name توی روزای پریودشه؛ یه «حالت چطوره؟»ی ساده می‌تونه روزش رو بسازه",
            "اگه $name کم‌حرف‌تر از همیشه‌ست، به دل نگیر؛ فقط بهش بفهمون هستی",
            "یه خوراکی مورد علاقه‌ی $name می‌تونه امروز یه لبخند بیاره",
            "$name احتمالاً حال و حوصله‌ی زیادی نداره؛ مهربون و بی‌توقع باش",
            "گرفتگی و خستگی ممکنه سراغ $name اومده باشه؛ یه پیام کوتاه ازت کلی ارزش داره",
        )
        Phase.FOLLICULAR -> pickDay(
            2,
            "انرژی $name بالاست وقت خوبیه یه برنامه‌ی دوستانه بچینید.",
            "$name این روزا سرحاله؛ یه قدم‌زنی یا یه دورهمی می‌چسبه",
            "مود $name خوبه؛ وقتشه یه پیشنهاد خوب بدی",
            "حال‌وهوا بالاست؛ شاید $name دلش یه ماجراجویی کوچیک بخواد",
            "انرژی $name داره برمی‌گرده؛ باهاش خوش بگذرون",
        )
        Phase.FERTILE, Phase.OVULATION -> pickDay(
            3,
            "وسط چرخه‌ست؛ فقط همراهش باش",
            "$name این روزا معمولاً پرانرژی و اجتماعیه",
            "اوج انرژیه؛ یه برنامه‌ی دسته‌جمعی خوب جواب می‌ده",
            "مود $name این روزا معمولاً عالیه؛ از وقتتون لذت ببرید",
        )
        Phase.LUTEAL -> pickDay(
            4,
            "$name یه کم آروم‌تره؛ کم‌سؤال و مهربون باش",
            "این روزا $name بیشتر به آرامش نیاز داره؛ فشار نیار",
            "$name ممکنه زود خسته بشه؛ یه کار کوچیک ازش بردار",
            "کم‌حرفی $name شخصی نیست؛ فقط مهربون بمون",
            "یه برنامه‌ی آروم و خونگی برای $name بهترین انتخابه",
        )
        Phase.PMS -> pickDay(
            5,
            "$name ممکنه حساس‌تر باشه؛ صبور باش و یه شکلات هدیه بده",
            "روزای PMS $name ـه؛ کمی صبر و یه بغل کوتاه معجزه می‌کنه",
            "اگه $name زودرنج شد، یادت باشه تقصیر هورمون‌هاست؛ همراهش باش",
            "یه پیام «دوستت دارم» الان خیلی می‌چسبه",
            "$name این روزا بیشتر نیاز به درک شدن داره تا راهنمایی؛ فقط گوش بده",
            "کمی شیرینی و کلی مهربانی؛ فرمول این روزای $name ـه",
        )
        null -> "هنوز اطلاعات کافی برای پیش‌بینی نیست."
    }

    fun partnerTip(p: Phase?, name: String, partner: Boolean = true): String = if (!partner) supportTip(p, name) else when (p) {
        Phase.MENSTRUAL -> pickDay(
            11,
            "$name این روزا گرفتگی داره؛ وظیفه‌ی توئه: کیسه‌آب‌گرم، شکلات و صفر بحث. عملیات قهرمانی",
            "پریود $name در جریانه امروز تو نقش خدمتکار درجه‌یکی. شکلات، چای، ساکت.",
            "کد قرمز $name امروز هر چی بخواد باید بشه. تو فقط «چشم» بگو.",
            "امروز روز نشون دادنِ عشقه کیسه‌آب‌گرم رو پر کن و جلوی چشمش نگه دار.",
            "$name درد داره؛ نه توضیح بده، نه نصیحت کن. فقط یه بغل و یه چای",
            "ماموریت امروز: ظرفا با تو، سفارش غذا با تو، خنده‌ها هم با تو",
            "اگه دیدی $name یهو ساکت شد، یعنی وقت بغله نه سؤال",
            "امروز نوبت توئه که مرد خونه باشی؛ یعنی هر کاری که تا حالا سر باز زدی",
        )
        Phase.FOLLICULAR -> pickDay(
            12,
            "انرژی $name بالاست ببرش بیرون قبل از اینکه خودش بگه",
            "$name این روزا سر حاله؛ وقتشه یه برنامه‌ی درست‌وحسابی بچینی.",
            "مود $name عالیه از فرصت استفاده کن و یه قرار خوب بذار.",
            "$name پر از انرژیه؛ ازش عقب نمون، بدو دنبالش",
            "شانس آوردی! این روزا $name سر ذوقه، هر پیشنهادی بدی «آره» می‌گیری",
            "وقت سینما، کافه یا یه پیاده‌روی بلنده فقط شروع کن.",
        )
        Phase.FERTILE -> pickDay(
            13,
            "پنجره‌ی باروری بازه اگه هنوز آماده‌ی بابا شدن نیستی، حواست رو جمع کن",
            "هشدار توی پنجره‌ی باروری هستیم؛ بعداً نگی نگفتی!",
            "این روزا احتمال «سورپرایز» بالاست احتیاط هم‌خونواده‌ی خوبیه",
            "$name این روزا پرانرژیه؛ ولی تو حواست به محافظت باشه",
        )
        Phase.OVULATION -> pickDay(
            14,
            "تخمک‌گذاری امروزه سیاره‌ها هم‌راستا شدن؛ حواست باشه.",
            "اوج باروریه اگه برنامه‌ی بچه نداری، فقط عاقل باش",
            "امروز بیولوژی $name فول‌گازه مراقب باش!",
            "$name توی اوج چرخه‌ست؛ مود عالی، ریسک بالا. حواست رو جمع کن",
        )
        Phase.LUTEAL -> pickDay(
            15,
            "$name یه کم آروم‌تر و خسته‌ست. کم‌حرف‌تر، مهربون‌تر باش",
            "فاز لوتئال؛ یعنی $name دلش می‌خواد کسی ازش نپرسه «چته؟»",
            "این روزا $name زود خسته می‌شه؛ یه کار خونه رو بردار، امتیاز بگیر",
            "حال $name یه کم کم‌ظرفیته؛ شوخی‌های خرکی رو بذار برای بعد",
            "یه شب فیلم و خوراکی بهترین نسخه‌ی این روزاست",
            "اگه $name گفت «هیچی نیست»، یعنی یه چیزی هست؛ فقط کنارش بمون",
        )
        Phase.PMS -> pickDay(
            16,
            "PMS فعاله قانون یک: بحث نکن. قانون دو: شکلات بیار. قانون سه: برگرد به قانون یک",
            "هشدار قرمز $name تو فاز PMS ـه. فقط بغل و شکلات، هیچ توضیحی نده!",
            "سطح حساسیت $name: بالا سطح صبر تو: باید بره بالاتر",
            "امروز جمله‌ی «من که چیزی نگفتم» ممنوعه فقط «حق با توئه عشقم» مجازه.",
            "ماموریت: بستنی، سکوت، بغل. به ترتیب. بدون سؤال",
            "هورمون‌ها مسئولن، نه $name. تو فقط سپر باش",
            "اگه دیدی $name از هیچی ناراحت شد، قشنگ بخند و شکلات رو رد کن بیاد",
            "امروز ابرقهرمان‌ها لباس ندارن؛ فقط شکلات و حوصله دارن",
        )
        null -> "هنوز اطلاعات کافی برای پیش‌بینی نیست."
    }

    fun herTip(p: Phase?): String = when (p) {
        Phase.MENSTRUAL -> pickDay(
            21,
            "امروز مجازی هرچی دلت خواست بخوری و هیچ کاری نکنی کیسه‌آب‌گرم هم نذار زمین.",
            "امروز بدنت داره سخت کار می‌کنه؛ به خودت استراحت بده",
            "یه چای گرم، یه پتو و هیچ عذاب وجدانی",
            "هر چی بدنت ازت خواست، بهش بده؛ امروز روز مراقبت از خودته",
            "اگه حوصله‌ی هیچ‌کس رو نداری هم اشکالی نداره، حق داری",
            "آب زیاد، حرکت کم و کلی ناز کشیدن از خودت",
            "گرفتگی اذیتت می‌کنه؟ کیسه‌آب‌گرم و یه آهنگ آروم بهترین ترکیبه",
        )
        Phase.FOLLICULAR -> pickDay(
            22,
            "انرژیت داره برمی‌گرده وقتشه دنیا رو بخوری.",
            "این روزا مغزت تیزتره؛ کارای مهم رو بذار برای الان",
            "حال‌وهوات بهتر می‌شه؛ یه برنامه‌ی تازه شروع کن",
            "امروز می‌تونی بیشتر از همیشه کار کنی، فقط زیاده‌روی نکن",
            "پوست و روحیه‌ات دارن روشن‌تر می‌شن",
        )
        Phase.FERTILE -> pickDay(
            23,
            "پنجره‌ی باروری بازه مراقب باش.",
            "این روزا انرژی و جذابیتت بالاست فقط حواست به محافظت باشه.",
            "اگه برنامه‌ی بارداری نداری، حتماً احتیاط کن",
            "حس خوب این روزا رو دریاب",
        )
        Phase.OVULATION -> pickDay(
            24,
            "امروز تخمک‌گذاری تخمین زده می‌شه",
            "اوج چرخه‌ست؛ انرژی و اعتماد به نفست بالاست",
            "امروز بدن تو فول‌گازه؛ مراقب خودت باش و لذت ببر",
            "ممکنه یه کم درد خفیف کنار شکمت حس کنی؛ طبیعیه",
        )
        Phase.LUTEAL -> pickDay(
            25,
            "ممکنه آروم‌تر باشی؛ به خودت سخت نگیر و بذار مرد خونه هم یه کاری بکنه",
            "انرژیت یه ذره پایین میاد؛ کارا رو سبک‌تر کن",
            "امروز حق داری «نه» بگی؛ بدون عذاب وجدان",
            "یه شب آروم با فیلم و خوراکی بهترین دارو‌ئه",
            "اگه خسته‌ای، خستگیت واقعیه؛ بهش گوش بده",
            "کمی شکلات تلخ و یه پیاده‌روی کوتاه، دقیقاً چیزیه که نیاز داری",
        )
        Phase.PMS -> pickDay(
            26,
            "PMS اومده هر چی خواستی بخور، هر چی خواستی بگو؛ گناهش گردن هورمون‌هاست!",
            "از امروز رسماً مجازی غر بزنی و شکلات بخوری هورمون‌ها پای همه‌چی وایسادن.",
            "اگه دلت خواست گریه کنی، بذار گریه کنی؛ سبک می‌شی",
            "به خودت و اطرافیانت یه یادآوری: این روزا موقتیه",
            "یه حموم گرم و یه بستنی، کل مشکلات جهان رو حل می‌کنه",
            "امروز اجازه داری تنها باشی؛ به پارتنرت بگو «قهر نیستم»",
            "قهوه کمتر، آب بیشتر و کلی مهربونی با خودت",
            "هورمون‌ها داره نمایش اجرا می‌کنه تو فقط تماشاچی باش.",
        )
        null -> "پریودت رو ثبت کن تا پیش‌بینی شروع بشه."
    }

    /** How a non-partner is told about her: a mother hears about "her daughter", a friend gets a casual nudge, etc. */
    private fun whoOf(herName: String, rel: Rel) = if (rel == Rel.MOTHER) "دخترت $herName" else herName

    /** Wording for mother, sister, friend or anyone else; null = this event is not sent to them. */
    fun supportNotif(type: EventType, herName: String, rel: Rel = Rel.OTHER): Pair<String, String>? {
        val who = whoOf(herName, rel)
        return when (rel) {
            Rel.MOTHER -> when (type) {
                EventType.PMS_TOMORROW -> pick(
                    "فردا PMS $who شروع می‌شه" to "شاید یه کم حساس‌تر باشه؛ یه زنگ مهربون دلش رو گرم می‌کنه 🤍",
                    "از فردا روزای حساس $who شروع می‌شه" to "اگه تونستی، حالش رو بپرس.",
                )
                EventType.PMS_STARTS -> pick(
                    "PMS $who امروز شروع شد" to "ممکنه زودرنج باشه؛ با مهربونی باهاش حرف بزن.",
                    "$who امروز وارد روزای حساس شد" to "یه «حالت چطوره مادر؟» ساده کافیه 🤍",
                )
                EventType.PERIOD_SOON -> pick(
                    "دو روز دیگه $who پریود می‌شه" to "شاید یه پیام یا یه غذای خوب بهش بچسبه.",
                    "پریود $who نزدیکه" to "اگه می‌تونی، یه سر بهش بزن یا یه زنگ کوتاه بزن 🤍",
                )
                EventType.PERIOD_TODAY -> pick(
                    "امروز احتمالاً پریود $who شروع می‌شه" to "یه تماس گرم یا یه نوشیدنی داغ خیلی می‌چسبه.",
                    "$who امروز پریود می‌شه" to "با مهربونی کنارش باش؛ کم‌توقع و آروم.",
                )
                EventType.OVULATION, EventType.PERIOD_LATE -> null
            }
            Rel.SISTER -> when (type) {
                EventType.PMS_TOMORROW -> pick(
                    "فردا PMS $who شروع می‌شه" to "یه پیام صمیمی از طرفت حالش رو بهتر می‌کنه 🤍",
                    "$who فردا حساس‌تر می‌شه" to "شکلات یادت نره، شاید هم یه خنده‌ی خواهرونه 🍫",
                )
                EventType.PMS_STARTS -> pick(
                    "PMS $who امروز شروع شد" to "اگه غر زد به دل نگیر؛ تقصیر هورمون‌هاست 😅",
                    "امروز $who تو فاز PMS ـه" to "یه «چطوری؟» خواهرونه بفرست.",
                )
                EventType.PERIOD_SOON -> pick(
                    "دو روز تا پریود $who" to "اگه خواست، کیسه‌آب‌گرم و شکلات از طرف تو عالیه 🍫",
                    "پریود $who نزدیکه" to "یه پیام گرم بفرست و بگو هستی.",
                )
                EventType.PERIOD_TODAY -> pick(
                    "امروز احتمالاً پریود $who شروع می‌شه" to "یه چای گرم یا یه تماس کوتاه ازت می‌چسبه ☕",
                    "$who امروز پریود می‌شه" to "نازش کن و بپرس چیزی لازم داره یا نه.",
                )
                EventType.OVULATION, EventType.PERIOD_LATE -> null
            }
            Rel.FRIEND -> when (type) {
                EventType.PMS_TOMORROW -> pick(
                    "فردا PMS $who شروع می‌شه" to "یه پیام رفیقانه بفرست؛ حالش رو خوب می‌کنه 🤍",
                    "فردا مود $who ممکنه کمی طوفانی بشه" to "یه جوک خوب آماده کن 😄",
                )
                EventType.PMS_STARTS -> pick(
                    "PMS $who امروز شروع شد" to "اگه سر به سرش نذاری، رفیق شفیق می‌مونی 😅",
                    "$who امروز مود حساسی داره" to "یه «کجایی رفیق؟» کلی ارزش داره.",
                )
                EventType.PERIOD_SOON -> pick(
                    "دو روز تا پریود $who" to "اگه خواست، یه قرار آروم و یه خوراکی خوشمزه عالیه 🍰",
                    "پریود $who نزدیکه" to "یه پیام کوتاه بفرست و بگو هستی.",
                )
                EventType.PERIOD_TODAY -> pick(
                    "امروز احتمالاً پریود $who شروع می‌شه" to "یه حال‌پرسی کوتاه بکن؛ لازم نیست چیزی بگی.",
                    "$who امروز پریود می‌شه" to "اگه حوصله داشت، یه چای و یه فیلم با هم ☕",
                )
                EventType.OVULATION, EventType.PERIOD_LATE -> null
            }
            else -> when (type) {
                EventType.PMS_TOMORROW -> pick(
                    "فردا PMS $who شروع می‌شه" to "اگه می‌تونی، یه حمایت کوچیک بکن",
                    "PMS $who از فردا شروع می‌شه" to "کمی صبر و مهربونی خیلی کمک می‌کنه",
                )
                EventType.PMS_STARTS -> pick(
                    "PMS $who امروز شروع شد" to "صبور و مهربون باش",
                    "روزای حساس $who شروع شد" to "اگه زودرنج بود، به دل نگیر.",
                )
                EventType.PERIOD_SOON -> pick(
                    "دو روز دیگه $who پریود می‌شه" to "شاید خوشحال بشه اگه حالش رو بپرسی.",
                    "پریود $who نزدیکه" to "یه پیام مهربون الان خیلی می‌چسبه",
                )
                EventType.PERIOD_TODAY -> pick(
                    "$who امروز احتمالاً پریود می‌شه" to "یه پیام مهربون روزش رو بهتر می‌کنه.",
                    "پریود $who شروع می‌شه" to "کم‌توقع و مهربون باش",
                )
                EventType.OVULATION, EventType.PERIOD_LATE -> null
            }
        }
    }

    fun notif(type: EventType, herName: String, forHer: Boolean): Pair<String, String> {
        return if (forHer) when (type) {
            EventType.PMS_TOMORROW -> pick(
                "فردا PMS میاد" to "به همه‌ی دنیا حق بده، به خودت حق بده، به شکلات هم",
                "هوی! فردا PMS استارت می‌خوره" to "امشب آخرین شبه که آدم حسابی‌ای",
                "PMS داره میاد" to "از همین حالا بستنی و شکلات رو ذخیره کن",
                "فردا هورمون‌ها شورش می‌کنن" to "برنامه‌ی فردات رو سبک بچین.",
                "یه خبر: فردا PMS شروع می‌شه" to "امشب زود بخواب و به خودت مهربون باش",
                "آماده‌باش! PMS یک روز دیگه‌ست" to "یه کم صبر، یه عالمه شکلات",
                "فردا مود تو ممکنه کمی طوفانی بشه" to "فقط یادت باشه: تقصیر هورمون‌هاست!",
            )
            EventType.PMS_STARTS -> pick(
                "PMS استارت خورد" to "امروز رسماً مجازی هرچی دلت خواست بخوری!",
                "حالت دفاعی فعال شد" to "هورمون‌ها مسئولن، نه تو. شکلات یادت نره",
                "PMS رسید" to "امروز هر غری که خواستی بزن؛ مجازی!",
                "خوش اومدی به فصل حساسیت" to "به خودت سخت نگیر، به پارتنرت هم نگو «مقصری»",
                "امروز مود تو دست هورمون‌هاست" to "نفس عمیق، آب، شکلات. تکرار کن.",
                "هشدار! PMS فعال شد" to "به خودت یه استراحت بده",
                "هورمون‌ها دارن میان" to "امروز اجازه داری دلت هر چی خواست بخوای.",
            )
            EventType.PERIOD_SOON -> pick(
                "۲ روز دیگه پریودی" to "نوار بهداشتی تو کیفته یا باز می‌خوای شاکی شی؟",
                "پریود داره میاد" to "دو روز مونده؛ مسکن و کیسه‌آب‌گرم رو آماده کن.",
                "دو روز تا پریود" to "یه چیزی بخر که خوشحالت کنه؛ لیاقتش رو داری",
                "پریود نزدیکه" to "کیف خودت رو چک کن و برنامه‌ات رو سبک‌تر بچین.",
                "کم‌کم آماده شو، ۲ روز مونده" to "شکلات و مسکن ذخیره‌ست؟",
                "پریود داره در می‌زنه" to "دو روز دیگه؛ از همین حالا مهربون‌تر با خودت باش",
            )
            EventType.PERIOD_TODAY -> pick(
                "امروز روز پریوده" to "اگه شروع شد تو برنامه ثبتش کن؛ بقیشو بسپار به من.",
                "الو؟ پریود دم دره" to "اگه اومد ثبتش کن و آقاتو بفرست شکلات بخره",
                "امروز احتمالاً پریود می‌شی" to "کیسه‌آب‌گرم رو آماده کن و به خودت استراحت بده.",
                "پریود امروز میاد" to "اگه شروع شد، تو برنامه ثبت کن؛ من حواسم هست.",
                "ماه به ماه، امروز هم نوبت اونه" to "یه چای گرم و یه پتو منتظرته",
                "پریودت رسید یا در راهه؟" to "اگه شروع شد برنامه رو آپدیت کن.",
            )
            EventType.OVULATION -> pick(
                "تخمک‌گذاری امروزه" to "اوج پنجره‌ی باروری؛ حواست به خودت و آقات باشه",
                "امروز روز تخمک‌گذاریه" to "اگه آماده‌ی بچه نیستی، احتیاط یادت نره",
                "اوج چرخه‌ست" to "انرژیت بالاست؛ ازش لذت ببر ولی مراقب باش.",
                "تخمک‌گذاری امروز تخمین زده می‌شه" to "یه روز عالی برای کارای مهمه",
            )
            EventType.PERIOD_LATE -> pick(
                "پریودت دیر کرده" to "هول نکن، شاید استرس باشه. اگه شروع شد تو برنامه ثبت کن.",
                "هنوز خبری از پریود نیست ⏳" to "ممکنه چرخه‌ات کمی جابه‌جا شده باشه؛ آروم باش.",
                "پریودت از موعدش گذشته" to "نفس عمیق؛ استرس و خواب می‌تونه تاثیر بذاره",
                "چند روزه دیر کرده" to "اگه نگرانی، یه تست یا مشورت با پزشک آرومت می‌کنه",
            )
        } else when (type) {
            EventType.PMS_TOMORROW -> pick(
                "هوی! فردا PMS $herName شروع می‌شه" to "کلاه‌خودتو بذار سرت و شکلات بخر",
                "فردا مود $herName وارد فصل جدید می‌شه" to "کمربندتو ببند مرد حسابی.",
                "خبر فوری: فردا PMS $herName استارت می‌خوره" to "امشب ذخیره‌ی شکلات رو چک کن",
                "فردا هورمون‌های $herName اعلام جنگ می‌کنن" to "تو فقط سپر باش و لبخند بزن",
                "یه روز مونده تا PMS $herName" to "امشب سنگ‌هات رو وا بکن، فردا باید صبور باشی.",
                "هشدار سطح نارنجی" to "فردا PMS $herName شروع می‌شه؛ بستنی خریدن یادت نره",
                "فردا $herName ممکنه حساس‌تر باشه" to "امشب یه بغل بیشتر بهش بده.",
            )
            EventType.PMS_STARTS -> pick(
                "PMS $herName امروز استارت خورد" to "حالت دفاعی فعال؛ فقط بغل و شکلات، توضیح ممنوع",
                "هشدار قرمز $herName تو فاز PMS ـه" to "قانون اول: بحث نکن. قانون دوم: به قانون اول برگرد",
                "امروز PMS $herName شروع شد" to "هر چی گفت بگو «حق با توئه». جون سالم به در می‌بری",
                "$herName وارد منطقه‌ی حساس شد" to "قدم‌هات رو آروم بردار و دست‌خالی نرو خونه",
                "PMS $herName رسید" to "امروز تو نقش ابرقهرمان صبوری؛ لباست رو بپوش",
                "امروز ازش نپرس «چته؟»" to "PMS $herName شروع شده؛ فقط بغل و شکلات.",
                "حالت اضطراری فعال شد" to "$herName امروز نیاز به صبر و آغوش داره",
            )
            EventType.PERIOD_SOON -> pick(
                "۲ روز دیگه $herName پریود می‌شه" to "کیسه‌آب‌گرم و شکلات رو آماده کن مرد حسابی.",
                "هوی! دو روز تا پریود $herName" to "برو مسکن و خوراکی بخر، منتظر چی هستی؟",
                "پریود $herName نزدیکه" to "یه ذخیره‌ی شکلات و مسکن، جونت رو نجات می‌ده",
                "کم‌کم آماده شو، ۲ روز مونده ⏳" to "پریود $herName میاد؛ مهربونی‌ت رو ارتقا بده",
                "دو روز تا روزای سخت $herName" to "از همین حالا یه کار خونه بردار، امتیاز بگیر",
                "هشدار زرد" to "پریود $herName نزدیکه؛ ملحفه‌ی تمیز و بغل آماده کن.",
            )
            EventType.PERIOD_TODAY -> pick(
                "هوی مرد حسابی! زن خوشگلت امروز پریود می‌شه" to "شکلات، مسکن، کیسه‌آب‌گرم؛ صفر بحث. قهرمان باش",
                "$herName امروز احتمالاً پریود شده" to "بدو یه شکلات بخر؛ مرگ و زندگیه",
                "امروز روز پریود $herName ـه" to "هر چی خواست، بی‌چون‌وچرا؛ امروز نوبت مهربونیه",
                "پریود $herName امروز میاد" to "یه چای داغ و یه بغل بلند، شروع خوبیه",
                "کد قرمز" to "$herName امروز پریود می‌شه؛ تو نقش پرستار رو بازی کن",
                "امروز نوبت توئه که ستاره بشی" to "پریود $herName شروع می‌شه؛ ظرف‌ها با تو، لبخندها هم با تو.",
            )
            EventType.OVULATION -> pick(
                "تخمک‌گذاری $herName امروزه" to "اگه آماده‌ی بابا شدن نیستی، دقت کن",
                "امروز روز تخمک‌گذاری $herName ـه" to "حواست باشه، بعداً نگی نگفتی",
                "اوج باروری $herName" to "اگه برنامه‌ای نداری، محافظت یادت نره",
                "هشدار بیولوژیک" to "امروز تخمک‌گذاری $herName ـه؛ عاقل باش.",
            )
            EventType.PERIOD_LATE -> pick(
                "پریود $herName دیر کرده" to "هول نکن، شاید فقط استرس باشه. آروم و مهربون باش.",
                "هنوز خبری از پریود $herName نیست ⏳" to "حرف نزن، فقط آروم کنارش باش",
                "چرخه‌ی $herName کمی جابه‌جا شده" to "نگران نباش؛ همراه و مهربون بمون",
                "پریود $herName از موعد گذشته" to "الان وقت شوخی نیست؛ آرامش بده.",
            )
        }
    }

    /** What the partner sees when she records her mood (mood = 1..5, see [moods]). */
    fun moodNotif(mood: Int, herName: String, partnerTone: Boolean, rel: Rel = Rel.OTHER): Pair<String, String> {
        val m = mood.coerceIn(1, 5)
        return if (partnerTone) when (m) {
            1 -> pick(
                "$herName امروز حالش خیلی بده" to "زنگ بزن یا بغلش کن؛ الان بیشتر از همیشه بهت نیاز داره",
                "حال‌وهوای $herName امروز ثبت شد: خیلی بد" to "هر کاری داری بذار کنار و برو سراغش",
                "$herName خیلی ناراحته" to "نصیحت نکن، فقط گوش بده و کنارش باش.",
                "هشدار قلبی" to "$herName امروز حالش اصلاً خوب نیست؛ بهش پیام بده",
                "$herName دلش گرفته" to "یه پیام مهربون یا یه شکلات می‌تونه روزش رو نجات بده",
            )
            2 -> pick(
                "$herName امروز حالش خوب نیست" to "یه «حالت چطوره؟» ساده می‌تونه کلی کمک کنه",
                "حال $herName یه کم بده" to "بهش یه پیام مهربون بده؛ نیاز داره بدونه کنارشی.",
                "$herName امروز مود خوبی نداره" to "شاید یه تماس کوتاه یا یه خوراکی مورد علاقه‌اش حالش رو بهتر کنه.",
                "حال‌وهوای $herName پایینه" to "کم‌سؤال و مهربون باش؛ فقط حضورت کافیه",
            )
            3 -> pick(
                "$herName امروز حالش معمولیه" to "یه پیام کوچولو بفرست تا حس کنه یادشی",
                "حال‌وهوای $herName: معمولی" to "شاید با یه شوخی یا یه خوراکی روزش رنگی بشه",
                "$herName امروز نه خوبه نه بد" to "یه «دوستت دارم» ساده کار رو درست می‌کنه",
            )
            4 -> pick(
                "$herName امروز حالش خوبه" to "فرصت خوبیه که یه برنامه‌ی دونفره بچینی",
                "حال‌وهوای $herName ثبت شد: خوب" to "از مود خوبش استفاده کن و یه پیام شاد بفرست",
                "خبر خوب" to "$herName امروز سرحاله؛ یه لبخند بهش هدیه بده.",
            )
            else -> pick(
                "$herName امروز عالیه" to "مود فوق‌العاده‌ست؛ یه شب خاص بچین",
                "حال $herName عالیه" to "بیا از این روز استفاده کنیم؛ یه برنامه‌ی باحال بچین!",
                "$herName سرحال و شاده" to "تو هم شاد باش و بهش بگو چقدر خوشحالی",
            )
        } else supportMoodNotif(m, herName, rel)
    }

    /** Mood alert for a mother / sister / friend / other: warm and short, never "partner" wording. */
    private fun supportMoodNotif(m: Int, herName: String, rel: Rel): Pair<String, String> {
        val who = whoOf(herName, rel)
        val title = when (m) {
            1 -> "$who امروز حالش خیلی بده"
            2 -> "$who امروز حالش خوب نیست"
            3 -> "$who امروز حالش معمولیه"
            4 -> "$who امروز حالش خوبه"
            else -> "$who امروز حالش عالیه"
        }
        val bodies = when (rel) {
            Rel.MOTHER -> listOf(
                "یه زنگ یا یه بغل مادرونه الان خیلی می‌چسبه 🤍", "یه پیام مهربون بفرست؛ نیاز داره بدونه کنارشی",
                "شاید یه سلام گرم دلش رو شاد کنه", "خوشحال باش که سرحاله 😊", "یه تبریک کوچیک یا یه دعای خوب بفرست 🌸",
            )
            Rel.SISTER -> listOf(
                "بهش زنگ بزن یا یه پیام صمیمی بفرست 🤍", "یه «چطوری؟» خواهرونه کلی کمک می‌کنه",
                "یه پیام کوچیک شاید روزش رو بهتر کنه", "خوبه! یه پیام شاد بفرست 😊", "از این مودش لذت ببر و بهش بگو چقدر خوشحالی 🎉",
            )
            Rel.FRIEND -> listOf(
                "یه «کجایی رفیق؟» ساده کلی کمک می‌کنه 🤍", "اگه تونستی بهش زنگ بزن؛ حضورت مهمه",
                "یه جوک یا یه پیام کوتاه شاید روزش رو بسازه", "خبر خوبیه! یه پیام شاد بفرست 😊", "بریم جشن بگیریم؟ یه پیام شاد بفرست 🎉",
            )
            else -> listOf(
                "اگه می‌تونی، یه پیام مهربون بفرست", "یه احوال‌پرسی گرم می‌تونه کمک کنه",
                "اگه دلت خواست، یه سلام گرم بفرست", "خوبه که حالش خوبه 😊", "یه پیام شاد می‌چسبه 🎉",
            )
        }
        return title to bodies[(m - 1).coerceIn(0, 4)]
    }

    val moodNames = listOf("خیلی بد", "بد", "معمولی", "خوب", "عالی")
    val energyNames = listOf("کم", "متوسط", "زیاد")

    val symptoms = listOf(
        "cramps" to "گرفتگی", "headache" to "سردرد", "backpain" to "کمردرد", "bloating" to "نفخ",
        "tender" to "حساسیت سینه", "acne" to "جوش", "fatigue" to "خستگی", "insomnia" to "بی‌خوابی",
        "cravings" to "هوس خوراکی", "nausea" to "تهوع", "irritable" to "زودرنجی", "sad" to "غمگینی",
    )
    fun symptomName(id: String) = symptoms.firstOrNull { it.first == id }?.second ?: flowName(id)

    /** A section of the quick-message screen. [id] is stable, [title] is what the user sees. */
    data class MsgCategory(val id: String, val title: String, val items: List<String>)

    /** What she can send (to her partner / the people she shares with). */
    val herMessageCategories = listOf(
        MsgCategory("love", "عاشقانه", listOf(
            "دلم برات تنگ شده 💕", "امشب بیشتر از همیشه دوستت دارم ❤️", "تو بهترین اتفاق زندگی منی 🥰",
            "بغلت رو می‌خوام، همین الان 🤍", "ممنون که کنارمی، قدرت رو دوست دارم 💖", "با تو همه‌چی قشنگ‌تره 🌷",
            "زود بیا خونه، دلم بی‌قراره 💌", "عاشقتم، حتی وقتی غر می‌زنم 😘",
        )),
        MsgCategory("sad", "غمگین", listOf(
            "امروز دلم گرفته 😔", "حالم خوب نیست، فقط کنارم باش 🥺", "یه ذره گریه‌م گرفته، بغلم کن 😢",
            "حوصله‌ی هیچی رو ندارم 🫠", "امروز خیلی حساسم، آروم باش باهام 💔", "فقط گوش بده، راه‌حل نمی‌خوام 🤍",
            "دلم یه آغوش آروم می‌خواد 🫂",
        )),
        MsgCategory("spicy", "سکسی", listOf(
            "امشب یه سورپرایز برات دارم 😏🔥", "بدجوری هوات رو کردم 😈", "زود بیا خونه، منتظرتم... 😉",
            "امشب فقط من و تو 🔥", "یه چیزی تو فکرمه که روم نمی‌شه بنویسم 🙈😏", "همون لباسی که دوست داری رو پوشیدم 😘",
            "امشب شمع روشن می‌کنیم، موافقی؟ 🕯️😉",
        )),
        MsgCategory("fun", "فان", listOf(
            "اگه غر زدم، تقصیر هورمون‌هاست 😅", "هشدار: مود من در حال بارگذاری... ⏳😂", "امروز بهم نگو «چته؟»، خودمم نمی‌دونم 🤷‍♀️😂",
            "کد قرمز! هر چی گفتم بگو «چشم» 🚨", "امشب شبِ فیلمه و هیچی نگی 🎬🍿", "من آرومم... تا وقتی که نباشم 😁",
            "یه کم غر می‌زنم، بعد حالم خوب می‌شه 😜",
        )),
        MsgCategory("care", "مراقبت", listOf(
            "کیسه‌آب‌گرمم رو بیار لطفاً 🌡️", "یه چای داغ بیار تا زنده بمونم ☕", "گرفتگی دارم، کمکم کن 😣",
            "سرم درد می‌کنه، آروم‌تر 🤕", "امروز نوبت توئه آشپزی کنی 👨‍🍳", "حالم بهتره، ممنون که صبوری 🙏",
            "یه کم تنها می‌خوام، قهر نیستما 🌙", "همه‌چی اوکیه، نگران نباش ✅", "یه پیام مهربون بفرست، حالم بهتر می‌شه 📩",
        )),
        MsgCategory("food", "خوراکی", listOf(
            "شکلات بیار، جون خودت 🍫", "دلم یه پیتزا می‌خواد، همین 🍕", "بستنی نذر کن بیار 🍦",
            "یه چای داغ و شیرینی می‌چسبه ☕🍰", "امشب سفارش غذا با تو 🍔",
        )),
    )

    /** What he can send to her (partner role with a partner/spouse connection). */
    val partnerMessageCategories = listOf(
        MsgCategory("love", "عاشقانه", listOf(
            "عشقم دوستت دارم ❤️", "دلم برات تنگ شده 🥰", "تو قوی‌ترین و قشنگ‌ترین آدم دنیایی 💪💖",
            "فقط خواستم بگم خیلی دوستت دارم 💌", "بغل می‌خوای؟ آماده‌م 🤗", "هر وقت خواستی حرف بزنی، آماده‌م 🤍",
            "کنارتم، همیشه 🌹", "تو بهترین بخش روزمی 🌟",
        )),
        MsgCategory("sad", "غمگین", listOf(
            "ناراحتی‌ت رو حس می‌کنم، کنارتم 🥺", "نمی‌خوام ناراحت باشی، بغلت می‌کنم 🫂", "بیا درد و دل کنیم، من هستم 💔",
            "اگه گریه‌ت گرفته، بذار گریه کنی؛ من هستم 😢🤍", "امروز دلم گرفته، یه حرف مهربون لازم دارم 😔",
            "دوری ازت سخته، دلم گرفته 🥀", "نگران نباش، همه‌چی درست می‌شه 🌈",
        )),
        MsgCategory("spicy", "سکسی", listOf(
            "امشب برنامه‌ی ویژه‌ای برات دارم 😏🔥", "بدجوری هوات رو کردم 😈", "زود برمی‌گردم؛ تو فقط آماده باش 😉",
            "امشب ماساژ و شمع با من، تو فقط لم بده 🕯️😌", "دلم یه شب فقط دونفره می‌خواد 😏💋", "یه نگاه‌ت کافیه که کار دستم بده 🔥",
        )),
        MsgCategory("fun", "فان", listOf(
            "حرف بزنی گوشم با توئه؛ «نه» نداریم 😄", "امروز ظرف‌ها با من، تو فقط ملکه باش 👑🍽️", "هر چی بخوای، بی‌چون‌وچرا! 🫡",
            "گزارش وضعیت: شکلات در راه است 🍫🚚", "قول می‌دم بحث نکنم؛ فقط بگو چی بیارم 😅", "کد آبی! مرد خونه آماده‌ی خدمته 🚨😂",
            "پرچم سفید بالاست، صلح؟ 🏳️😁",
        )),
        MsgCategory("care", "مراقبت", listOf(
            "حالت چطوره ملکه‌ی من؟ 👑", "کیسه‌آب‌گرمت رو آماده کردم 🌡️", "مسکن و آب گرم بیارم؟ 💊",
            "خسته نباشی عزیزم، استراحت کن 🛋️", "یه کار بگو بکنم، بی‌تعارف 🙌", "چای یا قهوه؟ بگو تا بیارم ☕",
            "اگه حوصله نداری، کنارتم؛ هیچی نمی‌گم 🤍", "دارم میام پیشت 🚶",
        )),
        MsgCategory("food", "خوراکی", listOf(
            "شکلات خریدم، تو راهم 🍫", "بستنی بیارم؟ 🍦", "پیتزا سفارش بدم؟ 🍕",
            "امشب شام با من، «نه» نداریم 🍝", "امشب فیلم و خوراکی با من 🍿🎬", "امروز مهمون من، دعوتت می‌کنم بیرون 🍽️",
        )),
    )

    /** For mother / sister / friend / other connections: no romantic or spicy sections. */
    val supportMessageCategories = listOf(
        MsgCategory("kind", "مهربانی", listOf(
            "حالت چطوره؟ 🤍", "کنارتم، هر وقت خواستی حرف بزنی 🫶", "نگران نباش، همه‌چی درست می‌شه 🌈",
            "دلم برات تنگ شده 🥰", "به فکرتم 💐",
        )),
        MsgCategory("sad", "غمگین", listOf(
            "اگه دلت گرفته، گوشم با توئه 🤍", "گریه کنی هم اشکال نداره، من هستم 🫂", "این روزا هم می‌گذره، کنارتم 🌿",
            "نمی‌خوام تنها باشی، بیا حرف بزنیم 💬",
        )),
        MsgCategory("fun", "فان", listOf(
            "اگه غر زدی، تقصیر هورمون‌هاست؛ من نمی‌رنجم 😅", "هر چی لازم داشتی، پشتتم 💪😄", "امروز مهمون من، یه چیز خوشمزه 🍰😋",
            "پرچم صلح بالاست 🏳️😁",
        )),
        MsgCategory("care", "مراقبت", listOf(
            "چیزی لازم داری؟ بگو برات بیارم 🙌", "یه چای گرم برات بیارم؟ ☕", "دارم میام پیشت 🚶",
            "استراحت کن، خسته نباشی 🛋️", "یه کار بگو بکنم، بی‌تعارف 🤝",
        )),
        MsgCategory("food", "خوراکی", listOf(
            "شکلات یا بستنی بیارم؟ 🍫🍦", "امشب شام با من 🍲", "برات یه چیز خوشمزه می‌خوام بیارم 🍰",
        )),
    )

    /** Local calendar day of an ISO timestamp, or null if it can't be parsed. */
    fun dayOf(iso: String): LocalDate? =
        runCatching { java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDate() }.getOrNull()

    /** Local time of day (HH:mm, Persian digits) of an ISO timestamp. */
    fun hm(iso: String): String =
        runCatching { digits(java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))) }.getOrDefault("")

    fun ago(iso: String): String {
        val t = runCatching { java.time.OffsetDateTime.parse(iso).toInstant() }.getOrNull() ?: return ""
        val m = java.time.Duration.between(t, java.time.Instant.now()).toMinutes().coerceAtLeast(0)
        return when {
            m < 1 -> "همین الان"
            m < 60 -> "${n(m.toInt())} دقیقه پیش"
            m < 60 * 24 -> "${n((m / 60).toInt())} ساعت پیش"
            else -> "${n((m / 1440).toInt())} روز پیش"
        }
    }

    fun range(d: LocalDate, v: Int): String =
        if (v <= 0) date(d) else "${date(d.minusDays(v.toLong()))} تا ${date(d.plusDays(v.toLong()))}"

    fun hour(h: Int) = digits("$h:00")
}
