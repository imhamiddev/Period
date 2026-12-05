package dev.imhamid.period.data

import dev.imhamid.period.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

const val ERR_INVALID = "ایمیل یا رمز عبور اشتباهه"
const val ERR_RATE = "خیلی سریع پشت‌هم زدی؛ چند لحظه صبر کن"
const val ERR_EXISTS = "این ایمیل قبلاً ثبت‌نام کرده"

class ApiException(val code: Int, message: String) : Exception(message)

object Api {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .build()

    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = true }
    private val JSON_MT = "application/json".toMediaType()

    val configured: Boolean get() = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_KEY.isNotBlank()

    suspend fun raw(
        method: String,
        path: String,
        body: String? = null,
        token: String? = null,
        headers: Map<String, String> = emptyMap(),
    ): String = withContext(Dispatchers.IO) {
        if (!configured) throw ApiException(0, "Supabase تنظیم نشده")
        val b = Request.Builder()
            .url(BuildConfig.SUPABASE_URL.trimEnd('/') + path)
            .header("apikey", BuildConfig.SUPABASE_KEY)
        if (token != null) b.header("Authorization", "Bearer $token")
        headers.forEach { (k, v) -> b.header(k, v) }
        val needsBody = method == "POST" || method == "PATCH" || method == "PUT"
        b.method(method, if (body != null) body.toRequestBody(JSON_MT) else if (needsBody) "".toRequestBody(JSON_MT) else null)
        try {
            http.newCall(b.build()).execute().use { r ->
                val s = r.body?.string().orEmpty()
                if (r.code == 429) throw ApiException(429, "تعداد درخواست‌ها زیاده؛ چند لحظه صبر کن و دوباره امتحان کن")
                if (!r.isSuccessful) throw ApiException(r.code, friendly(parseError(s)))
                s
            }
        } catch (e: java.io.IOException) {
            throw ApiException(-1, "اتصال اینترنت برقرار نیست")
        }
    }

    private fun parseError(s: String): String = runCatching {
        val o = json.parseToJsonElement(s).jsonObject
        (o["msg"] ?: o["message"] ?: o["error_description"] ?: o["error"])?.jsonPrimitive?.content
    }.getOrNull() ?: s

    fun friendly(m: String): String = when {
        m.contains("Invalid login credentials", true) -> ERR_INVALID
        m.contains("already registered", true) -> ERR_EXISTS
        m.contains("at least", true) && m.contains("password", true) -> "رمز عبور باید حداقل ۸ کاراکتر باشه"
        m.contains("valid email", true) || m.contains("invalid format", true) -> "ایمیل معتبر نیست"
        m.contains("invalid_code") -> "این کد وجود نداره"
        m.contains("self_code") -> "این کد خودته"
        m.contains("too_many_attempts") -> "تلاش‌های زیاد؛ چند دقیقه‌ی دیگه دوباره امتحان کن"
        m.contains("Email not confirmed", true) -> "تایید ایمیل در Supabase فعاله؛ غیرفعالش کن"
        m.contains("rate limit", true) -> "کمی صبر کن و دوباره تلاش کن"
        m.contains("not_enough_coins") -> "سکه‌ات کافی نیست"
        m.contains("no_pair") -> "برای خونه‌مون اول باید به پارتنرت وصل بشی"
        m.contains("not_owned") -> "این وسیله رو هنوز نخریدی"
        m.contains("already_owned") -> "این رو قبلاً خریدی"
        m.contains("nothing_to_sell") -> "چیزی برای فروش نیست؛ اول وسیله رو جمع کن"
        m.contains("banned", true) -> "این حساب مسدود شده"
        m.contains("forbidden") -> "این بخش فقط برای مدیره"
        m.contains("cannot_block_admin") -> "حساب مدیر رو نمی‌شه مسدود کرد"
        m.contains("bad_amount") -> "عدد سکه معتبر نیست"
        m.contains("not_found") -> "کاربر پیدا نشد"
        m.contains("Could not find the function", true) && m.contains("admin_") -> "برای پنل مدیریت باید migrations_012_admin.sql رو توی Supabase اجرا کنی"
        m.contains("too_many_messages") -> "پیام‌های زیادی فرستادی؛ چند دقیقه‌ی دیگه دوباره امتحان کن"
        m.contains("too_many_rows") -> "به سقف ذخیره‌ی اطلاعات رسیدی"
        m.contains("too_many_requests") -> "تعداد درخواست‌ها زیاده؛ چند لحظه صبر کن"
        m.contains("rate_limited") -> ERR_RATE
        m.contains("bad_day") -> "تاریخ معتبر نیست"
        m.contains("role_locked") -> "بعد از ساخت حساب، نقش قابل تغییر نیست"
        m.contains("Could not find the function", true) && (m.contains("home_plot") || m.contains("home_room") || m.contains("home_build")) ->
            "برای بزرگ‌کردن خونه باید migrations_014_house_world.sql رو توی Supabase اجرا کنی"
        m.contains("plot_taken") -> "این زمین قبلاً خریده شده"
        m.contains("plot_far") -> "زمین باید کنار خونه‌ت باشه"
        m.contains("plot_not_empty") -> "اول وسایل این اتاق رو جمع کن"
        m.contains("home_merge") && (m.contains("PGRST202") || m.contains("Could not find")) -> "ادغام هنوز آماده نیست؛ فایل migrations_015_house_merge.sql رو یک بار توی Supabase اجرا کن"
        m.contains("bad_room") || m.contains("bad_type") -> "این اتاق یا نوع اتاق معتبر نیست"
        m.contains("no_land") -> "اول این زمین رو بخر"
        m.contains("schema cache", true) || m.contains("Could not find the table", true) ->
            "دیتابیس کامل آماده نیست؛ فایل‌های migrations رو به ترتیب توی Supabase اجرا کن"
        m.contains("too_many") -> "از این وسیله به اندازه‌ی کافی داری"
        m.contains("Could not find the function", true) && m.contains("home_") -> "برای خونه‌مون باید migrations_007_house.sql رو توی Supabase اجرا کنی"
        else -> m.take(140)
    }
}
