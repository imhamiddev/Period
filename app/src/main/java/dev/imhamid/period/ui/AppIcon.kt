package dev.imhamid.period.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import dev.imhamid.period.engine.Phase

/**
 * Launcher icon that follows the tracked person's state (like Duolingo): one <activity-alias> per state in the
 * manifest, exactly one of them enabled at a time. PMS = purple mascot, period = magenta mascot, and so on.
 */
object AppIcon {
    private val keys = listOf("default", "period", "follicular", "fertile", "ovulation", "luteal", "pms")
    private const val PREFS = "app_icon"

    fun keyOf(p: Phase?): String = when (p) {
        null -> "default"
        Phase.MENSTRUAL -> "period"
        Phase.FOLLICULAR -> "follicular"
        Phase.FERTILE -> "fertile"
        Phase.OVULATION -> "ovulation"
        Phase.LUTEAL -> "luteal"
        Phase.PMS -> "pms"
    }

    private fun component(ctx: Context, key: String) =
        ComponentName(ctx.packageName, "dev.imhamid.period.Icon" + key.replaceFirstChar { it.uppercase() })

    /** Remembers which icon should be shown; it is only switched once the user has left the app (see [applyPending]). */
    fun want(ctx: Context, key: String) {
        if (key !in keys) return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("want", key).apply()
    }

    /** Called from Activity.onStop: switching while the app is on screen can make some launchers close it. */
    fun applyPending(ctx: Context) {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = sp.getString("want", null) ?: return
        apply(ctx, key)
    }

    /** Switches the launcher icon to [key]; does nothing when it is already the active one. */
    private fun apply(ctx: Context, key: String) {
        if (key !in keys) return
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (sp.getString("active", null) == key) return
        val pm = ctx.packageManager
        runCatching {
            // enable the new entry first so the app never has zero launcher entries
            pm.setComponentEnabledSetting(component(ctx, key), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            keys.filter { it != key }.forEach {
                pm.setComponentEnabledSetting(component(ctx, it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            }
            sp.edit().putString("active", key).apply()
        }
    }
}
