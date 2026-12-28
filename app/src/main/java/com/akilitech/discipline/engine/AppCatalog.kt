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

/** Décision pour l'application au premier plan. */
enum class Verdict {
    /** Autorisée : on retire l'écran de blocage. */
    ALLOW,
    /** Interdite : on affiche l'écran de blocage par-dessus. */
    BLOCK,
    /** Fenêtre système (volet de notifications, clavier…) : on ne change rien. */
    NEUTRAL,
}

object AppCatalog {

    /** Paramètres & désinstallation : bloqués pendant un blocage (anti-triche) si l'option est active. */
    val SETTINGS_PACKAGES = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.miui.securitycenter",
        "com.coloros.safecenter",
        "com.samsung.android.lool", // Entretien de l'appareil (Samsung)
        "com.samsung.android.sm.devicesecurity",
        "com.samsung.accessibility", // pages Accessibilité de One UI
        "com.samsung.android.forest", // Bien-être numérique (Samsung)
        "com.google.android.apps.wellbeing",
        "com.samsung.android.app.routines", // Modes et routines
    )

    /** Appels téléphoniques : toujours autorisés, même en blocage total. */
    private val CALL_PACKAGES = setOf(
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
        "com.sec.android.app.safetyassurance", // SOS Samsung
        "com.samsung.android.app.telephonyui",
    )

    /** Fenêtres système qui ne doivent ni bloquer ni débloquer. */
    private val NEUTRAL_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
    )

    private val VOIP_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

    private var cachedAt = 0L
    private var launchers: Set<String> = emptySet()
    private var keyboards: Set<String> = emptySet()
    private var defaultDialer: String? = null
    private var defaultSms: String? = null

    private fun refresh(ctx: Context) {
        val now = SystemClock.elapsedRealtime()
        if (now - cachedAt < 60_000 && cachedAt != 0L) return
        val pm = ctx.packageManager
        launchers = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                .map { it.activityInfo.packageName }
                .filter { it !in SETTINGS_PACKAGES } // « FallbackHome » des Paramètres
                .toSet()
        }.getOrDefault(emptySet())
        keyboards = runCatching {
            ctx.getSystemService(InputMethodManager::class.java)?.enabledInputMethodList
                ?.map { it.packageName }?.toSet()
        }.getOrNull() ?: emptySet()
        defaultDialer = runCatching { ctx.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
        defaultSms = runCatching { Telephony.Sms.getDefaultSmsPackage(ctx) }.getOrNull()
        cachedAt = now
    }

    fun isLauncher(ctx: Context, pkg: String): Boolean {
        refresh(ctx); return pkg in launchers
    }

    /** Paquets toujours utilisables (appels) — sert à l'affichage de l'écran de blocage. */
    fun callApps(ctx: Context): Set<String> {
        refresh(ctx)
        return CALL_PACKAGES + setOfNotNull(defaultDialer)
    }

    private fun looksLikeCallScreen(cls: String?): Boolean {
        val c = cls?.lowercase() ?: return false
        return "voip" in c || "call" in c
    }

    fun verdict(ctx: Context, pkg: String, cls: String?, state: BlockState): Verdict {
        refresh(ctx)
        if (pkg == ctx.packageName) {
            // Nos propres écrans (l'appli Discipline) sont autorisés ; notre calque de blocage est neutre.
            return if (cls != null && cls.startsWith("com.akilitech.discipline.ui.")) Verdict.ALLOW else Verdict.NEUTRAL
        }
        if (pkg in NEUTRAL_PACKAGES || pkg in keyboards) return Verdict.NEUTRAL
        if (pkg in CALL_PACKAGES || pkg == defaultDialer) return Verdict.ALLOW
        if (pkg in VOIP_PACKAGES && looksLikeCallScreen(cls)) return Verdict.ALLOW
        if (pkg in SETTINGS_PACKAGES) return if (Store.blockSettings) Verdict.BLOCK else Verdict.ALLOW
        if (pkg in state.extraAllowed) return Verdict.ALLOW
        if (pkg in launchers) {
            val callPass = Store.callPassUntil > System.currentTimeMillis()
            return if (!state.total || callPass) Verdict.ALLOW else Verdict.BLOCK
        }
        if (state.total) return Verdict.BLOCK
        if (pkg in Store.allowedApps() || pkg == defaultSms) return Verdict.ALLOW
        return Verdict.BLOCK
    }

    /** Apps qu'on peut ouvrir depuis l'écran de blocage. */
    fun usableApps(ctx: Context, state: BlockState): List<String> {
        refresh(ctx)
        val base = if (state.total) state.extraAllowed
        else Store.allowedApps() + state.extraAllowed + setOfNotNull(defaultSms)
        return (base + setOfNotNull(defaultDialer))
            .filter { it != ctx.packageName && it !in SETTINGS_PACKAGES && isLaunchable(ctx, it) }
            .distinct()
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
