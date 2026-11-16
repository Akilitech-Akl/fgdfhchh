package com.akilitech.discipline.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.akilitech.discipline.data.Rule
import com.akilitech.discipline.data.Store
import com.akilitech.discipline.engine.AppCatalog
import com.akilitech.discipline.engine.BlockEngine
import java.time.Duration
import java.time.LocalDateTime

class BlockActivity : ComponentActivity() {

    private var blockedPkg by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(this)
        blockedPkg = intent?.getStringExtra(EXTRA_PKG)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
        setContent {
            DisciplineTheme {
                BlockScreen(blockedPkg, onHome = ::goHome, onClose = ::finish)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        blockedPkg = intent.getStringExtra(EXTRA_PKG)
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    companion object {
        const val EXTRA_PKG = "blocked_pkg"
    }
}

private const val EMERGENCY_PHRASE = "Je choisis consciemment de faire une pause"

@Composable
private fun BlockScreen(blockedPkg: String?, onHome: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val version by Store.version.collectAsState()
    val now = rememberNow(1000)
    val state = remember(version, now / 1000) { BlockEngine.evaluate() }
    var confirmTask by remember { mutableStateOf<Rule?>(null) }
    var showEmergency by remember { mutableStateOf(false) }
    val blockedLabel = remember(blockedPkg) { blockedPkg?.let { AppCatalog.label(ctx, it) } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1A1030), Bg, Bg)))
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(40.dp))

            if (!state.blocked) {
                // ---------- Déverrouillé ----------
                Box(
                    Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(Good.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Default.Check, null, tint = Good, modifier = Modifier.size(44.dp)) }
                Spacer(Modifier.height(20.dp))
                Text("Déverrouillé", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Bien joué. Utilise ce temps intelligemment.",
                    color = Muted, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(28.dp))
                Button(
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Good, contentColor = Bg),
                ) { Text("Continuer", fontWeight = FontWeight.Bold) }
                return@Column
            }

            // ---------- Bloqué ----------
            Box(
                Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(Accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.Lock, null, tint = Accent, modifier = Modifier.size(42.dp)) }
            Spacer(Modifier.height(20.dp))
            Text("Pas maintenant.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            if (blockedLabel != null) {
                Text("$blockedLabel est bloqué.", color = Muted, textAlign = TextAlign.Center)
            }

            if (state.pendingTasks.isNotEmpty()) {
                SectionTitle("D'abord, ceci", Modifier.fillMaxWidth())
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.pendingTasks.forEach { t ->
                        CardBox {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(t.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Button(
                                    onClick = { confirmTask = t },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF2A1E00)),
                                ) { Text("C'est fait") }
                            }
                        }
                    }
                }
            }

            if (state.sessions.isNotEmpty() || state.focusUntil > 0) {
                SectionTitle("En cours", Modifier.fillMaxWidth())
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.sessions.forEach { s ->
                        val left = Duration.between(LocalDateTime.now(), s.endsAt).toMillis()
                        CountdownCard(s.rule.name, left)
                    }
                    if (state.focusUntil > 0) CountdownCard("Focus", state.focusUntil - now)
                }
            }

            // ---------- Apps disponibles ----------
            val usable = remember(version, state.extraAllowed) {
                (Store.allowedApps() + state.extraAllowed + AppCatalog.alwaysAllowed(ctx))
                    .filter { it != ctx.packageName && it !in AppCatalog.SETTINGS_PACKAGES && AppCatalog.isLaunchable(ctx, it) }
                    .map { it to AppCatalog.label(ctx, it) }
                    .sortedBy { it.second.lowercase() }
            }
            if (usable.isNotEmpty()) {
                SectionTitle("Tu peux utiliser", Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                    items(usable, key = { it.first }) { (pkg, label) ->
                        Column(
                            Modifier
                                .width(68.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    ctx.packageManager.getLaunchIntentForPackage(pkg)?.let {
                                        ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AppIcon(pkg, 48.dp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = Muted,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
            OutlinedButton(
                onClick = onHome,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Retour à l'accueil") }

            if (Store.emergencyEnabled) {
                val left = Store.EMERGENCY_PER_DAY - Store.emergenciesUsedToday()
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { showEmergency = true }, enabled = left > 0) {
                    Text(
                        if (left > 0) "Urgence ($left restante${if (left > 1) "s" else ""} aujourd'hui)"
                        else "Plus de pause d'urgence aujourd'hui",
                        color = Muted,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    confirmTask?.let { t ->
        ConfirmTaskDialog(t.name, onDismiss = { confirmTask = null }) {
            Store.setCompleted(t.id, true)
            confirmTask = null
        }
    }
    if (showEmergency) EmergencyDialog(onDismiss = { showEmergency = false }) {
        Store.useEmergency()
        showEmergency = false
        onClose()
    }
}

@Composable
private fun CountdownCard(name: String, leftMs: Long) {
    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                formatRemaining(leftMs),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Accent,
            )
        }
    }
}

@Composable
private fun EmergencyDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val ok = text.trim().replace(Regex("\\s+"), " ").equals(EMERGENCY_PHRASE, ignoreCase = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pause d'urgence") },
        text = {
            Column {
                Text("${Store.EMERGENCY_MINUTES} minutes de pause. Recopie exactement :")
                Spacer(Modifier.height(8.dp))
                Text("« $EMERGENCY_PHRASE »", fontWeight = FontWeight.SemiBold, color = Accent)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = onConfirm, enabled = ok) { Text("Faire une pause") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Non, je reste concentré") } },
    )
}

