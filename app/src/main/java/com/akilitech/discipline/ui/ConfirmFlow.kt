package com.akilitech.discipline.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akilitech.discipline.data.Rule
import kotlinx.coroutines.delay
import java.time.LocalDate

enum class ConfirmStep { ASK1, ASK2, ENCOURAGE }

/**
 * Double validation d'une tâche :
 * 1. « C'est vraiment fait ? »
 * 2. « En ton âme et conscience, et devant Dieu… »
 * Un « non » mène à l'encouragement : « prends même 1 minute, mais fais-le ».
 * Pas de Dialog Android ici : ce panneau doit aussi marcher dans le calque de blocage.
 */
@Composable
fun TaskConfirmSheet(
    task: Rule,
    initialStep: ConfirmStep,
    onDismiss: () -> Unit,
    onConfirmed: (day: LocalDate) -> Unit,
    onStartTimer: (Int) -> Unit,
) {
    // Le jour est fixé à l'ouverture : valider à 00:00:30 ne coche pas la tâche du lendemain.
    val day = remember(task.id) { LocalDate.now() }
    var step by remember(task.id, initialStep) { mutableStateOf(initialStep) }
    var minutes by remember { mutableIntStateOf(2) }
    // Étape 2 : 3 secondes pour vraiment réfléchir avant de pouvoir dire oui.
    var ready by remember(step) { mutableStateOf(step != ConfirmStep.ASK2) }
    LaunchedEffect(step) {
        if (step == ConfirmStep.ASK2) {
            delay(3000); ready = true
        }
    }
    val noRipple = remember { MutableInteractionSource() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xE6070912))
            .clickable(interactionSource = noRipple, indication = null) { },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(18.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(30.dp))
                .background(Card1)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedContent(
                targetState = step,
                transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.94f)) togetherWith fadeOut() },
                label = "step",
            ) { s ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    when (s) {
                        ConfirmStep.ASK1 -> {
                            Badge("1 / 2", Accent)
                            Title("Est-ce que tu l'as vraiment fait ?")
                            Body("« ${task.name} »\nPrends une seconde, honnêtement.")
                            Spacer(Modifier.height(24.dp))
                            BigButton("Oui, c'est fait") { step = ConfirmStep.ASK2 }
                            Spacer(Modifier.height(10.dp))
                            GhostButton("Pas encore") { step = ConfirmStep.ENCOURAGE }
                        }
                        ConfirmStep.ASK2 -> {
                            Badge("2 / 2", Violet)
                            Title("En ton âme et conscience, devant Dieu…")
                            Body("…as-tu vraiment fait « ${task.name} » ?\nIl n'y a que toi et Lui pour le savoir.")
                            Spacer(Modifier.height(24.dp))
                            HoldButton(
                                text = if (ready) "Maintiens : oui, je l'ai fait" else "Prends un instant…",
                                holdMs = 2_500,
                                enabled = ready,
                                color = Good,
                            ) { onConfirmed(day) }
                            Spacer(Modifier.height(10.dp))
                            GhostButton("Non, pas encore") { step = ConfirmStep.ENCOURAGE }
                        }
                        ConfirmStep.ENCOURAGE -> {
                            Badge("Courage", Good)
                            Title("Ce n'est pas grave. Commence maintenant.")
                            Body(
                                "Pas besoin d'une heure.\n" +
                                    "Prends 10 minutes. Même 2 minutes. Même 1 minute.\n\n" +
                                    "Tant que tu t'y consacres vraiment, c'est gagné."
                            )
                            Spacer(Modifier.height(20.dp))
                            MinutesPicker(minutes, { minutes = it }, presets = listOf(1, 2, 5, 10, 15, 30))
                            Spacer(Modifier.height(22.dp))
                            BigButton("Je commence · $minutes min") { onStartTimer(minutes) }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Plus tard",
                                color = Muted,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onDismiss)
                                    .padding(14.dp),
                            )
                        }
                    }
                }
            }
            if (step != ConfirmStep.ENCOURAGE) {
                Text(
                    "Fermer",
                    color = Muted,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onDismiss)
                        .padding(14.dp),
                )
            }
        }
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) { Text(text, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun Title(text: String) {
    Text(
        text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center, color = Ink,
    )
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun Body(text: String) {
    Text(text, color = Muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
}

