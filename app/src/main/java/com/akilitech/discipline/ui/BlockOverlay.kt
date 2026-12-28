package com.akilitech.discipline.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akilitech.discipline.data.Rule
import com.akilitech.discipline.data.Store
import com.akilitech.discipline.engine.AppCatalog
import com.akilitech.discipline.engine.BlockEngine
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.random.Random

/** Ce que l'écran de blocage peut demander au service. */
interface BlockActions {
    fun launch(pkg: String)
    fun goHome()
    fun callPass()
    fun emergencyCall()
    fun pause()
    fun refresh()
}

/** Écran plein écran affiché par-dessus tout pendant un blocage. */
@Composable
fun BlockOverlay(blockedPkg: String?, actions: BlockActions) {
    val ctx = LocalContext.current
    val version by Store.version.collectAsState()
    val now = rememberNow(1000)
    val state = remember(version, now / 1000) { BlockEngine.evaluate() }
    var confirmTask by remember { mutableStateOf<Rule?>(null) }
    var confirmStep by remember { mutableStateOf(ConfirmStep.ASK1) }
    var ideaIndex by remember { mutableIntStateOf(Random.nextInt(IDEAS.size)) }
    val blockedLabel = remember(blockedPkg) {
        blockedPkg?.takeIf { !AppCatalog.isLauncher(ctx, it) }?.let { AppCatalog.label(ctx, it) }
    }
    // Plus rien à bloquer : on prévient le service qui retirera le calque.
    LaunchedEffect(state.blocked) { if (!state.blocked) actions.refresh() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1B1238), Color(0xFF0D1024), Bg)))
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ---------- En-tête ----------
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("DISCIPLINE", color = Accent, fontWeight = FontWeight.Bold, letterSpacing = 3.sp, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    LocalTime.now(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")),
                    color = Muted, fontWeight = FontWeight.SemiBold,
                )
            }
            if (blockedLabel != null) {
                Spacer(Modifier.height(10.dp))
                Pill("$blockedLabel est bloqué", Danger)
            }
            Spacer(Modifier.height(26.dp))

            // ---------- Cœur de l'écran ----------
            val timer = state.timerTask
            val session = state.sessions.firstOrNull()
            when {
                timer != null -> {
                    TimerHero("Je m'y consacre", timer.name, state.timerStart, state.timerUntil, now, Good)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Rien d'autre que ça. Tu peux le faire.",
                        color = Muted, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(18.dp))
                    BigButton("J'ai terminé", color = Good, contentColor = Bg) {
                        confirmStep = ConfirmStep.ASK1; confirmTask = timer
                    }
                }
                state.focusUntil > 0 -> {
                    TimerHero("Focus", state.focusLabel, state.focusStart, state.focusUntil, now)
                    Spacer(Modifier.height(14.dp))
                    Text("Ton téléphone travaille pour toi : il se tait.", color = Muted, textAlign = TextAlign.Center)
                }
                session != null -> {
                    val durMin = ((session.rule.endMin - session.rule.startMin + 1440) % 1440).toLong()
                    val endMs = session.endsAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    TimerHero("Session", session.rule.name, endMs - durMin * 60_000, endMs, now, Violet)
                }
                state.pendingTasks.isEmpty() -> LockHero()
                else -> {
                    Text("Ce moment est réservé.", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Ink, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    Text("D'abord l'essentiel, ensuite le reste.", color = Muted, textAlign = TextAlign.Center)
                }
            }

            // ---------- Tâches à valider ----------
            if (timer == null && state.pendingTasks.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                SectionTitle("Pour déverrouiller", Modifier.fillMaxWidth())
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.pendingTasks.forEach { t ->
                        PendingTaskCard(
                            t,
                            onDone = { confirmStep = ConfirmStep.ASK1; confirmTask = t },
                            onStart = { confirmStep = ConfirmStep.ENCOURAGE; confirmTask = t },
                        )
                    }
                }
            }

            // ---------- Apps disponibles ----------
            val usable = remember(version, state.total, state.extraAllowed) {
                AppCatalog.usableApps(ctx, state).map { it to AppCatalog.label(ctx, it) }.sortedBy { it.second.lowercase() }
            }
            if (usable.isNotEmpty()) {
                SectionTitle(if (state.total) "Seulement pour ça" else "Tu peux utiliser", Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                    items(usable, key = { it.first }) { (pkg, label) ->
                        Column(
                            Modifier
                                .width(70.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { actions.launch(pkg) }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AppIcon(pkg, 50.dp)
                            Spacer(Modifier.height(4.dp))
                            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Muted)
                        }
                    }
                }
            }

            // ---------- Citation ----------
            Spacer(Modifier.height(24.dp))
            val quote = QUOTES[((now / 60_000) % QUOTES.size).toInt()]
            Text(
                "« $quote »",
                color = Ink.copy(alpha = 0.85f),
                fontStyle = FontStyle.Italic,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            // ---------- Quelque chose d'utile à faire ----------
            Spacer(Modifier.height(24.dp))
            CardBox(color = Card1.copy(alpha = 0.8f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Breathing(Modifier.size(120.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("En attendant, fais ceci :", color = Muted, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(4.dp))
                        Text(IDEAS[ideaIndex], fontWeight = FontWeight.SemiBold, color = Ink)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Autre idée →",
                            color = Accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { ideaIndex = (ideaIndex + 1) % IDEAS.size }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            }

            // ---------- Bas de l'écran ----------
            Spacer(Modifier.height(26.dp))
            if (!state.total) {
                GhostButton("Retour à l'accueil") { actions.goHome() }
                Spacer(Modifier.height(10.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                SmallAction(
                    if (Store.canUseCallPass()) "📞 Répondre\nà un appel" else "📞 Déjà utilisé\n(10 min)",
                    Modifier.weight(1f),
                ) { actions.callPass() }
                SmallAction("🚨 Appel\nd'urgence", Modifier.weight(1f)) { actions.emergencyCall() }
            }
            if (Store.emergencyEnabled) {
                val left = Store.EMERGENCY_PER_DAY - Store.emergenciesUsedToday()
                Spacer(Modifier.height(10.dp))
                HoldButton(
                    text = if (left > 0) "Maintiens 10 s pour une pause de ${Store.EMERGENCY_MINUTES} min ($left restante${if (left > 1) "s" else ""})"
                    else "Plus de pause aujourd'hui",
                    holdMs = 10_000,
                    enabled = left > 0,
                    onComplete = { actions.pause() },
                )
            }
            Spacer(Modifier.height(20.dp))
        }

        confirmTask?.let { t ->
            TaskConfirmSheet(
                task = t,
                initialStep = confirmStep,
                onDismiss = { confirmTask = null },
                onConfirmed = { day ->
                    Store.setCompleted(t.id, true, day)
                    confirmTask = null
                    actions.refresh()
                },
                onStartTimer = { min ->
                    Store.startTaskTimer(t.id, min)
                    confirmTask = null
                    actions.refresh()
                },
            )
        }
    }
}

@Composable
private fun LockHero() {
    val t = rememberInfiniteTransition(label = "lock")
    val pulse by t.animateFloat(
        initialValue = 0.92f, targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "p",
    )
    Box(
        Modifier
            .size(150.dp)
            .scale(pulse)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Accent.copy(alpha = 0.35f), Accent.copy(alpha = 0.04f)))),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Default.Lock, null, tint = Accent, modifier = Modifier.size(56.dp)) }
    Spacer(Modifier.height(20.dp))
    Text("Ce moment est réservé.", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Ink, textAlign = TextAlign.Center)
    Spacer(Modifier.height(6.dp))
    Text("D'abord l'essentiel, ensuite le reste.", color = Muted, textAlign = TextAlign.Center)
}

@Composable
private fun PendingTaskCard(task: Rule, onDone: () -> Unit, onStart: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Card1)
            .padding(18.dp)
    ) {
        Text(task.name, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Ink)
        Text("Une fois fait, ton téléphone se libère.", color = Muted, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { BigButton("C'est fait", onClick = onDone) }
            Box(Modifier.weight(1f)) { GhostButton("Je m'y mets", color = Good, onClick = onStart) }
        }
    }
}

@Composable
private fun SmallAction(text: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Card1)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, textAlign = TextAlign.Center)
    }
}
