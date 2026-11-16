package com.akilitech.discipline.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.akilitech.discipline.data.Store
import com.akilitech.discipline.engine.AppCatalog
import com.akilitech.discipline.engine.BlockEngine
import com.akilitech.discipline.ui.BlockActivity

/**
 * Surveille l'application au premier plan. Si un blocage est actif et que l'app
 * n'est pas autorisée, on renvoie à l'accueil et on affiche l'écran de blocage.
 */
class GuardService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastBlockAt = 0L

    // Vérification périodique : si tu es déjà dans YouTube quand une session commence,
    // le blocage tombe quand même au bout de quelques secondes.
    private val tick = object : Runnable {
        override fun run() {
            checkForeground()
            handler.postDelayed(this, 4_000)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Store.init(this)
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        enforce(pkg)
    }

    private fun checkForeground() {
        val pkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull() ?: return
        enforce(pkg)
    }

    private fun enforce(pkg: String) {
        if (pkg == packageName) return
        val state = BlockEngine.evaluate()
        if (!state.blocked) return
        if (AppCatalog.isAllowed(this, pkg, state)) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastBlockAt < 700) return
        lastBlockAt = now
        performGlobalAction(GLOBAL_ACTION_HOME)
        startActivity(
            Intent(this, BlockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(BlockActivity.EXTRA_PKG, pkg)
        )
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    companion object {
        fun isEnabled(ctx: Context): Boolean {
            val list = Settings.Secure.getString(
                ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val me = ComponentName(ctx, GuardService::class.java)
            return list.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
