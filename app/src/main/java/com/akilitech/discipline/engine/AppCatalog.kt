package com.akilitech.discipline.engine

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import com.akilitech.discipline.data.Store

data class AppInfo(val pkg: String, val label: String)

object AppCatalog {

    /** Paramètres & désinstallation : bloqués pendant un blocage (anti-triche) si l'option est active. */
    val SETTINGS_PACKAGES = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.miui.securitycenter",
        "com.coloros.safecenter",
    )

    /** Toujours autorisés : système, appels, urgences, permissions. */
    private val SYSTEM_ALWAYS = setOf(
        "android",
        "com.android.systemui",
        "com.android.server.telecom",
        "com.android.phone",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.dialer",
        "com.android.emergency",
        "com.google.android.apps.safetyhub",
        "com.android.stk",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
    )

    private var cache: Set<String>? = null
    private var cacheAt = 0L

    fun alwaysAllowed(ctx: Context): Set<String> {
        val now = SystemClock.elapsedRealtime()
        cache?.let { if (now - cacheAt < 60_000) return it }
        val s = SYSTEM_ALWAYS.toMutableSet()
        s.add(ctx.packageName)
        val pm = ctx.packageManager
        // Écran d'accueil (launcher)
        runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                .forEach { s.add(it.activityInfo.packageName) }
        }
        // Claviers
        runCatching {
            ctx.getSystemService(InputMethodManager::class.java)?.enabledInputMethodList
                ?.forEach { s.add(it.packageName) }
        }
        // Téléphone et SMS par défaut
        runCatching { ctx.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { s.add(it) } }
        runCatching { Telephony.Sms.getDefaultSmsPackage(ctx)?.let { s.add(it) } }
        cache = s
        cacheAt = now
        return s
    }

    fun isAllowed(ctx: Context, pkg: String, state: BlockState): Boolean {
        if (pkg == ctx.packageName) return true
        if (pkg in SETTINGS_PACKAGES) return !Store.blockSettings
        if (pkg in alwaysAllowed(ctx)) return true
        return pkg in Store.allowedApps() || pkg in state.extraAllowed
    }

    fun launchableApps(ctx: Context): List<AppInfo> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.pkg }
            .filter { it.pkg != ctx.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun label(ctx: Context, pkg: String): String = runCatching {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    fun icon(ctx: Context, pkg: String): Drawable? =
        runCatching { ctx.packageManager.getApplicationIcon(pkg) }.getOrNull()

    fun isLaunchable(ctx: Context, pkg: String): Boolean =
        ctx.packageManager.getLaunchIntentForPackage(pkg) != null
}
