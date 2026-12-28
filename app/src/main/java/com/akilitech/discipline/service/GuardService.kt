package com.akilitech.discipline.service

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.akilitech.discipline.data.Store
import com.akilitech.discipline.engine.AppCatalog
import com.akilitech.discipline.engine.BlockEngine
import com.akilitech.discipline.engine.Verdict
import com.akilitech.discipline.ui.BlockActions
import com.akilitech.discipline.ui.BlockOverlay
import com.akilitech.discipline.ui.DisciplineTheme

/**
 * Surveille l'application au premier plan. Pendant un blocage, si l'app n'est pas autorisée,
 * un calque plein écran (fenêtre d'accessibilité) recouvre TOUT : applis, écran d'accueil,
 * barre de navigation. Il se retire seul pendant un appel et sur l'écran de verrouillage.
 */
class GuardService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var overlay: ComposeView? = null
    private var owner: OverlayOwner? = null
    private val blockedPkg = mutableStateOf<String?>(null)

    private var currentPkg: String? = null
    private var currentCls: String? = null

    private val tick = object : Runnable {
        override fun run() {
            runCatching { reevaluate(fromTick = true) }
            handler.postDelayed(this, if (isInteractive()) 1_000 else 5_000)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Store.init(this)
        instance = this
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val pkg = event.packageName?.toString() ?: return
                val cls = event.className?.toString()
                val st = BlockEngine.evaluate()
                // On mémorise la dernière « vraie » application (pas le volet, le clavier ou notre calque).
                if (AppCatalog.verdict(this, pkg, cls, st) != Verdict.NEUTRAL) {
                    currentPkg = pkg
                    currentCls = cls
                }
                reevaluate(fromTick = false)
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> reevaluate(fromTick = false)
        }
    }

    /** Application réellement au premier plan, d'après la liste des fenêtres. */
    private fun topAppPackage(): String? = runCatching {
        windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .maxByOrNull { it.layer }
            ?.root?.packageName?.toString()
    }.getOrNull()

    private fun reevaluate(fromTick: Boolean) {
        val state = BlockEngine.evaluate()
        if (!state.blocked || isKeyguardLocked() || isInCall()) {
            hideOverlay(); return
        }
        if (fromTick) {
            val top = topAppPackage()
            if (top != null && top != currentPkg && top != packageName) {
                val v = AppCatalog.verdict(this, top, null, state)
                if (v != Verdict.NEUTRAL) {
                    currentPkg = top
                    currentCls = null
                }
            }
        }
        val pkg = currentPkg ?: return
        when (AppCatalog.verdict(this, pkg, currentCls, state)) {
            Verdict.ALLOW -> hideOverlay()
            Verdict.BLOCK -> showOverlay(pkg)
            Verdict.NEUTRAL -> Unit
        }
    }

    // ---------- Calque plein écran ----------

    private val actions = object : BlockActions {
        override fun launch(pkg: String) {
            packageManager.getLaunchIntentForPackage(pkg)?.let {
                startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }

        override fun goHome() {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }

        override fun callPass() {
            Store.callPassUntil = System.currentTimeMillis() + 45_000
            performGlobalAction(GLOBAL_ACTION_HOME)
            hideOverlay()
        }

        override fun emergencyCall() {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            hideOverlay()
        }

        override fun pause() {
            Store.useEmergency()
            hideOverlay()
        }

        override fun refresh() {
            handler.post { reevaluate(fromTick = false) }
        }
    }

    private fun showOverlay(pkg: String) {
        blockedPkg.value = pkg
        if (overlay != null) return
        val wm = getSystemService(WindowManager::class.java) ?: return
        val o = OverlayOwner().also { it.start() }
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(o)
            setViewTreeSavedStateRegistryOwner(o)
            setViewTreeViewModelStoreOwner(o)
            setContent { DisciplineTheme { BlockOverlay(blockedPkg.value, actions) } }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching {
            wm.addView(view, params)
            overlay = view
            owner = o
        }.onFailure { o.stop() }
    }

    private fun hideOverlay() {
        val v = overlay ?: return
        runCatching { getSystemService(WindowManager::class.java)?.removeView(v) }
        owner?.stop()
        overlay = null
        owner = null
    }

    // ---------- Appels & verrouillage ----------

    private fun isInCall(): Boolean {
        val am = getSystemService(AudioManager::class.java)
        val mode = am?.mode ?: AudioManager.MODE_NORMAL
        if (mode == AudioManager.MODE_RINGTONE || mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION
        ) return true
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            @Suppress("DEPRECATION")
            val cs = runCatching { getSystemService(TelephonyManager::class.java)?.callState }.getOrNull()
            if (cs != null && cs != TelephonyManager.CALL_STATE_IDLE) return true
        }
        return false
    }

    private fun isKeyguardLocked(): Boolean =
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun isInteractive(): Boolean =
        getSystemService(PowerManager::class.java)?.isInteractive != false

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        hideOverlay()
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: GuardService? = null

        fun isEnabled(ctx: Context): Boolean {
            val list = Settings.Secure.getString(
                ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val me = ComponentName(ctx, GuardService::class.java)
            return list.split(':').any { ComponentName.unflattenFromString(it) == me }
        }

        /** Demande une réévaluation immédiate (ex. un focus vient de démarrer). */
        fun poke() {
            instance?.let { s -> s.handler.post { runCatching { s.reevaluate(fromTick = true) } } }
        }
    }
}
