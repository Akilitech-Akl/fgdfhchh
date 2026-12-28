package com.akilitech.discipline.service

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.KeyEvent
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
        runCatching {
            when (event.eventType) {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                    val pkg = event.packageName?.toString() ?: return
                    val cls = event.className?.toString()
                    // Les toasts et petites fenêtres d'apps en arrière-plan ne changent pas l'app au premier plan.
                    if (cls != null && (cls.endsWith("Toast") || cls.contains("Toast$"))) return
                    // Blocage total : on referme le volet de notifications (pas pendant une sonnerie).
                    if (pkg == "com.android.systemui" && overlay != null && Build.VERSION.SDK_INT >= 31 && !isRinging()) {
                        val st0 = BlockEngine.evaluate()
                        if (st0.blocked && st0.total) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                    }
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
    }

    private var topWindowId = -1
    private var topWindowPkg: String? = null

    /** Application réellement au premier plan, d'après la liste des fenêtres (lecture coûteuse mise en cache). */
    private fun topAppPackage(): String? = runCatching {
        val w = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .maxByOrNull { it.layer } ?: return@runCatching null
        if (w.id != topWindowId || topWindowPkg == null) {
            topWindowId = w.id
            topWindowPkg = w.root?.packageName?.toString()
        }
        topWindowPkg
    }.getOrNull()

    private val windowPkgCache = HashMap<Int, String?>()

    private fun visibleBlockedPackage(state: com.akilitech.discipline.engine.BlockState): String? = runCatching {
        val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        if (apps.size < 2) return@runCatching null
        val ids = apps.map { it.id }.toSet()
        windowPkgCache.keys.retainAll(ids)
        apps.firstNotNullOfOrNull { w ->
            val pkg = windowPkgCache.getOrPut(w.id) { w.root?.packageName?.toString() } ?: return@firstNotNullOfOrNull null
            pkg.takeIf { AppCatalog.verdict(this, it, null, state) == Verdict.BLOCK }
        }
    }.getOrNull()

    /** Petite période de grâce après « ouvrir une app » / « appel d'urgence » pour éviter le clignotement. */
    private var graceUntil = 0L

    private fun reevaluate(fromTick: Boolean) {
        val state = BlockEngine.evaluate()
        // On ne retire le blocage que pendant la SONNERIE (pour pouvoir décrocher).
        // Une fois en communication, l'appli d'appel est autorisée de toute façon : le reste reste bloqué.
        if (!state.blocked || isKeyguardLocked() || isRinging()) {
            hideOverlay(); return
        }
        if (android.os.SystemClock.elapsedRealtime() < graceUntil) return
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
        // Écran partagé / fenêtre pop-up : si UNE des fenêtres visibles est interdite, on bloque.
        if (fromTick) {
            visibleBlockedPackage(state)?.let { showOverlay(it); return }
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
                runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                currentPkg = pkg
                currentCls = null
                startGrace()
            }
        }

        override fun goHome() {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }

        override fun callPass() {
            if (!Store.canUseCallPass()) return
            Store.useCallPass()
            performGlobalAction(GLOBAL_ACTION_HOME)
            handler.post { hideOverlay() }
        }

        override fun emergencyCall() {
            runCatching {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            startGrace()
        }

        override fun pause() {
            Store.useEmergency()
            handler.post { hideOverlay() }
        }

        override fun refresh() {
            handler.post { runCatching { reevaluate(fromTick = false) } }
        }
    }

    private fun startGrace() {
        graceUntil = android.os.SystemClock.elapsedRealtime() + 1_500
        handler.post { hideOverlay() }
    }

    private var focusRequest: AudioFocusRequest? = null

    private fun showOverlay(pkg: String) {
        blockedPkg.value = pkg
        if (overlay != null) return
        // L'app bloquée passe en arrière-plan (plus de son, plus de « retour » qui lui parvient).
        if (!AppCatalog.isLauncher(this, pkg)) performGlobalAction(GLOBAL_ACTION_HOME)
        // Coupe la vidéo / musique qui jouait (y compris en mode image dans l'image).
        runCatching {
            val am = getSystemService(AudioManager::class.java)
            am?.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
            am?.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
        }
        if (Build.VERSION.SDK_INT >= 26) {
            runCatching {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).build()
                getSystemService(AudioManager::class.java)?.requestAudioFocus(req)
                focusRequest = req
            }
        }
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
        focusRequest?.let { r ->
            runCatching { getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(r) }
            focusRequest = null
        }
        val v = overlay ?: return
        runCatching { getSystemService(WindowManager::class.java)?.removeView(v) }
        owner?.stop()
        overlay = null
        owner = null
    }

    // ---------- Appels & verrouillage ----------

    /** Un appel sonne (téléphone ou appli). */
    private fun isRinging(): Boolean {
        val am = getSystemService(AudioManager::class.java)
        if (am?.mode == AudioManager.MODE_RINGTONE) return true
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            @Suppress("DEPRECATION")
            val cs = runCatching { getSystemService(TelephonyManager::class.java)?.callState }.getOrNull()
            if (cs == TelephonyManager.CALL_STATE_RINGING) return true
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
