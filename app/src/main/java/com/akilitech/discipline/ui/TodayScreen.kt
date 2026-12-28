package com.akilitech.discipline.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akilitech.discipline.data.Rule
import com.akilitech.discipline.data.RuleType
import com.akilitech.discipline.data.Store
import com.akilitech.discipline.data.hhmm
import com.akilitech.discipline.engine.BlockEngine
import com.akilitech.discipline.service.GuardService
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(onOpenProgram: () -> Unit) {
    val ctx = LocalContext.current
    val version by Store.version.collectAsState()
    val now = rememberNow(1000)
    val state = remember(version, now / 1000) { BlockEngine.evaluate() }
    val guardOn = remember(now / 2000) { GuardService.isEnabled(ctx) }
    val today = LocalDate.now()
    val nowDt = LocalDateTime.now()
    val rules = remember(version) { Store.rules() }
    val done = remember(version, today) { Store.completed(today) }
    val todayTasks = rules.filter { it.enabled && it.type == RuleType.TASK && BlockEngine.isScheduledOn(it, today) }
        .sortedBy { it.startMin }
    val todaySessions = rules.filter { it.enabled && it.type == RuleType.SESSION && BlockEngine.isScheduledOn(it, today) }
        .sortedBy { it.startMin }
    val streak = remember(version, today) { BlockEngine.streak() }
    val next = remember(version, now / 30_000) { BlockEngine.nextUp() }
    var confirmTask by remember { mutableStateOf<Rule?>(null) }
    var confirmStep by remember { mutableStateOf(ConfirmStep.ASK1) }
    var showFocus by remember { mutableStateOf(false) }
    var uncheckTask by remember { mutableStateOf<Rule?>(null) }
    BackHandler(enabled = showFocus || confirmTask != null) {
        showFocus = false; confirmTask = null
    }
    val locked = Store.strictMode && state.restricted
    val doneCount = todayTasks.count { it.id in done }

    fun startedSomething() {
        GuardService.poke()
        // On quitte l'appli : le verrouillage plein écran prend le relais immédiatement.
        (ctx as? Activity)?.moveTaskToBack(true)
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(20.dp))
            val dateStr = today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH))
                .replaceFirstChar { it.uppercase() }
            Text(dateStr, color = Muted, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    greeting(nowDt.hour),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (streak > 0) Pill("🔥 $streak jour${if (streak > 1) "s" else ""}", Accent)
            }

            if (!guardOn) {
                Spacer(Modifier.height(16.dp))
                SetupCard()
            }

            // ---------- Focus travail ----------
            Spacer(Modifier.height(16.dp))
            val focusRunning = state.focusUntil > 0
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF3A2A75), Color(0xFF1E1A3E))))
                    .clickable(enabled = !focusRunning) { showFocus = true }
                    .padding(20.dp)
            ) {
                if (focusRunning) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val total = (state.focusUntil - state.focusStart).coerceAtLeast(1)
                        ProgressRing(1f - (state.focusUntil - now).toFloat() / total, 84.dp, 8.dp, Accent) {
                            Text(formatRemaining(state.focusUntil - now), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text("FOCUS EN COURS", color = Accent, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.5.sp)
                            Text(state.focusLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            if (!Store.strictMode) {
                                Text(
                                    "Arrêter", color = Muted,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { Store.focusUntil = 0 }.padding(vertical = 12.dp, horizontal = 4.dp),
                                )
                            }
                        }
                    }
                } else {
                    Column {
                        Text("FOCUS", color = Accent, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.5.sp)
                        Text("Focus travail", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Choisis ta durée, ton téléphone se verrouille entièrement.",
                            color = Ink.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(14.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Accent)
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                        ) { Text("Lancer un focus", color = OnAccent, fontWeight = FontWeight.Bold) }
                    }
                }
            }

            // ---------- État ----------
            Spacer(Modifier.height(12.dp))
            val statusColor = when {
                state.blocked -> Danger
                state.paused -> Accent
                else -> Good
            }
            CardBox(color = statusColor.copy(alpha = 0.10f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(statusColor.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (state.restricted) Icons.Default.Lock else Icons.Default.Check, null, tint = statusColor)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                state.paused -> "Pause d'urgence"
                                state.blocked -> "Téléphone verrouillé"
                                else -> "Téléphone libre"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                        )
                        Text(statusDetail(state, now, next), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // ---------- Tâches ----------
            Row(verticalAlignment = Alignment.Bottom) {
                SectionTitle("Tâches du jour", Modifier.weight(1f))
                if (todayTasks.isNotEmpty()) {
                    Text("$doneCount / ${todayTasks.size}", color = Muted, modifier = Modifier.padding(bottom = 8.dp, end = 4.dp))
                }
            }
            if (todayTasks.isEmpty()) {
                CardBox(onClick = onOpenProgram) {
                    Text("Aucune tâche aujourd'hui. Ajoute-en dans Programme.", color = Muted)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                todayTasks.forEach { task ->
                    val isDone = task.id in done
                    val blocking = !isDone && BlockEngine.taskStarted(task, nowDt)
                    val working = state.timerTask?.id == task.id
                    TaskRow(task, isDone, blocking, working, onClick = {
                        if (!isDone) {
                            // Valider en avance : seulement dans les 2 h avant l'heure. Sinon, on propose de s'y mettre.
                            val early = task.startMin - (nowDt.hour * 60 + nowDt.minute) > 120
                            confirmStep = if (early) ConfirmStep.ENCOURAGE else ConfirmStep.ASK1
                            confirmTask = task
                        } else if (!locked) uncheckTask = task
                    })
                }
            }

            // ---------- Sessions ----------
            if (todaySessions.isNotEmpty()) {
                SectionTitle("Sessions bloquées")
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    todaySessions.forEach { s ->
                        val active = state.sessions.firstOrNull { it.rule.id == s.id }
                        CardBox(color = if (active != null) Violet.copy(alpha = 0.14f) else Card1) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.name, fontWeight = FontWeight.SemiBold)
                                    Text("${s.startMin.hhmm()} – ${s.endMin.hhmm()}", color = Muted)
                                }
                                if (active != null) {
                                    val left = java.time.Duration.between(LocalDateTime.now(), active.endsAt).toMillis()
                                    Pill("encore ${formatRemaining(left)}", Violet)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }

        uncheckTask?.let { t ->
            AlertDialog(
                onDismissRequest = { uncheckTask = null },
                title = { Text("Décocher « ${t.name} » ?") },
                text = { Text("La tâche redeviendra à faire (et peut reverrouiller le téléphone).") },
                confirmButton = {
                    TextButton(onClick = { Store.setCompleted(t.id, false); uncheckTask = null }) { Text("Décocher") }
                },
                dismissButton = { TextButton(onClick = { uncheckTask = null }) { Text("Annuler") } },
            )
        }
        if (showFocus) {
            FocusSetupSheet(
                guardOn = guardOn,
                onDismiss = { showFocus = false },
                onStart = { min, label, total ->
                    Store.startFocus(min, label, total)
                    showFocus = false
                    startedSomething()
                },
            )
        }
        confirmTask?.let { t ->
            TaskConfirmSheet(
                task = t,
                initialStep = confirmStep,
                onDismiss = { confirmTask = null },
                onConfirmed = { day ->
                    Store.setCompleted(t.id, true, day)
                    confirmTask = null
                },
                onStartTimer = { min ->
                    Store.startTaskTimer(t.id, min)
                    confirmTask = null
                    startedSomething()
                },
            )
        }
    }
}

private fun greeting(hour: Int) = when (hour) {
    in 4..11 -> "Bonjour"
    in 12..17 -> "Bon après-midi"
    else -> "Bonsoir"
}

private fun statusDetail(
    state: com.akilitech.discipline.engine.BlockState,
    now: Long,
    next: Rule?,
): String {
    if (state.paused) return "Reprise du blocage dans ${formatRemaining(state.pauseUntil - now)}"
    val parts = mutableListOf<String>()
    if (state.pendingTasks.isNotEmpty()) parts += "À faire : " + state.pendingTasks.joinToString(", ") { it.name }
    state.sessions.forEach { parts += "${it.rule.name} jusqu'à ${it.endsAt.toLocalTime().toString().take(5)}" }
    if (state.focusUntil > 0) parts += "Focus : encore ${formatRemaining(state.focusUntil - now)}"
    state.timerTask?.let { parts += "${it.name} : encore ${formatRemaining(state.timerUntil - now)}" }
    if (parts.isNotEmpty()) return parts.joinToString("\n")
    return if (next != null) "Prochain : ${next.name} à ${next.startMin.hhmm()}" else "Rien de prévu pour le reste de la journée."
}

@Composable
private fun TaskRow(task: Rule, isDone: Boolean, blocking: Boolean, working: Boolean, onClick: () -> Unit) {
    val color = when {
        isDone -> Good
        blocking -> Danger
        else -> Muted
    }
    CardBox(onClick = onClick, color = if (blocking) Danger.copy(alpha = 0.10f) else Card1) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (isDone) Good else Color.Transparent)
                    .border(2.dp, color, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (isDone) Icon(Icons.Default.Check, null, tint = Bg, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    task.name,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (isDone) TextDecoration.LineThrough else null,
                    color = if (isDone) Muted else Ink,
                )
                Text("dès ${task.startMin.hhmm()}", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            when {
                isDone -> Pill("Fait", Good)
                working -> Pill("En cours", Good)
                blocking -> Pill("Bloque le téléphone", Danger)
                else -> Pill("Plus tard", Muted)
            }
        }
    }
}

@Composable
private fun SetupCard() {
    val ctx = LocalContext.current
    CardBox(color = Accent.copy(alpha = 0.12f)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, null, tint = Accent)
                Spacer(Modifier.width(10.dp))
                Text("Protection désactivée", fontWeight = FontWeight.Bold, color = Accent)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Pour que Discipline puisse bloquer les applications, active son service d'accessibilité :",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            if (Build.VERSION.SDK_INT >= 33) {
                Text(
                    "1. Infos de l'appli → menu ⋮ en haut à droite → « Autoriser les paramètres restreints ».",
                    color = Muted, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "2. Accessibilité → Applications installées → Discipline → Activer.",
                    color = Muted, style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        ctx.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("1. Ouvrir les infos de l'appli") }
            } else {
                Text(
                    "Accessibilité → Discipline → Activer.",
                    color = Muted, style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(12.dp))
            }
            Button(
                onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Accent),
                shape = RoundedCornerShape(14.dp),
            ) { Text(if (Build.VERSION.SDK_INT >= 33) "2. Ouvrir l'accessibilité" else "Ouvrir l'accessibilité") }
        }
    }
}
