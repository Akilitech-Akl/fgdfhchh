package com.akilitech.discipline.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Violet = Color(0xFF8E7CFF)
val OnAccent = Color(0xFF2A1E00)

/** Anneau de progression (minuteur). */
@Composable
fun ProgressRing(
    progress: Float,
    diameter: Dp,
    stroke: Dp,
    color: Color,
    track: Color = Card2,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val arcSize = Size(size.width - s, size.height - s)
            val tl = Offset(s / 2, s / 2)
            drawArc(track, 0f, 360f, false, topLeft = tl, size = arcSize, style = Stroke(s))
            drawArc(
                brush = Brush.sweepGradient(listOf(color.copy(alpha = 0.55f), color, color.copy(alpha = 0.55f))),
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = tl,
                size = arcSize,
                style = Stroke(s, cap = StrokeCap.Round),
            )
        }
        content()
    }
}

/** Gros minuteur central. */
@Composable
fun TimerHero(caption: String, title: String, start: Long, end: Long, now: Long, color: Color = Accent) {
    val total = (end - start).coerceAtLeast(1L)
    val left = (end - now).coerceAtLeast(0L)
    val progress = 1f - left.toFloat() / total
    ProgressRing(progress, 260.dp, 14.dp, color) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
            Text(caption.uppercase(), color = Muted, style = MaterialTheme.typography.labelMedium, letterSpacing = 1.5.sp)
            Text(formatRemaining(left), fontSize = 54.sp, fontWeight = FontWeight.Bold, color = Ink)
            Text(
                title, style = MaterialTheme.typography.titleMedium, color = color,
                textAlign = TextAlign.Center, maxLines = 2,
            )
        }
    }
}

/** Cercle de respiration : 4 s inspire, 4 s expire. */
@Composable
fun Breathing(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "breath")
    val v by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart),
        label = "v",
    )
    val inhale = v < 0.5f
    val scale = if (inhale) 0.55f + 0.9f * v else 1f - 0.9f * (v - 0.5f)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(120.dp)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Violet.copy(alpha = 0.55f), Violet.copy(alpha = 0.08f))))
            )
            Text(if (inhale) "Inspire" else "Expire", color = Ink, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Bouton qu'il faut maintenir appuyé (anti-impulsion). */
@Composable
fun HoldButton(text: String, holdMs: Long, enabled: Boolean, color: Color = Danger, onComplete: () -> Unit) {
    var pressing by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val done by rememberUpdatedState(onComplete)
    LaunchedEffect(pressing) {
        if (pressing) {
            progress.animateTo(1f, tween(((1f - progress.value) * holdMs).toInt(), easing = LinearEasing))
            if (progress.value >= 1f) {
                done()
                progress.snapTo(0f)
            }
        } else {
            progress.animateTo(0f, tween(250))
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Card1)
            .border(1.dp, color.copy(alpha = if (enabled) 0.4f else 0.15f), RoundedCornerShape(16.dp))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(onPress = {
                    pressing = true
                    tryAwaitRelease()
                    pressing = false
                })
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.value)
                .background(color.copy(alpha = 0.28f))
        )
        Text(
            text,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            color = if (enabled) Ink else Muted,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
fun BigButton(text: String, color: Color = Accent, contentColor: Color = OnAccent, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (enabled) color else Card2)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) contentColor else Muted, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
fun GhostButton(text: String, color: Color = Ink, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, Card2, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Accent else Card2)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
    ) {
        Text(text, color = if (selected) OnAccent else Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
private fun RoundButton(symbol: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(60.dp)
            .clip(CircleShape)
            .background(Card2)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, fontSize = 30.sp, color = Ink, fontWeight = FontWeight.Light)
    }
}

/** Choix libre d'une durée en minutes : − / + et raccourcis. */
@Composable
fun MinutesPicker(value: Int, onChange: (Int) -> Unit, presets: List<Int>, max: Int = 600) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton("−") {
                val step = if (value <= 10) 1 else if (value <= 60) 5 else 15
                onChange((((value - 1) / step) * step).coerceAtLeast(1))
            }
            Column(Modifier.width(150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$value", fontSize = 60.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(if (value > 1) "minutes" else "minute", color = Muted)
            }
            RoundButton("+") {
                val step = if (value < 10) 1 else if (value < 60) 5 else 15
                onChange(((value + step) / step * step).coerceAtMost(max))
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { p -> Chip(if (p < 60 || p % 60 != 0) "$p min" else "${p / 60} h", value == p) { onChange(p) } }
        }
    }
}

val QUOTES = listOf(
    "La discipline, c'est choisir entre ce que tu veux maintenant et ce que tu veux le plus.",
    "Une petite action faite chaque jour vaut mieux qu'un grand projet jamais commencé.",
    "Ton téléphone peut attendre. Ta vie, non.",
    "Ce que tu répètes chaque jour finit par te construire.",
    "Commence petit. Commence maintenant.",
    "La fidélité dans les petites choses prépare les grandes.",
    "Chaque minute donnée à l'essentiel est une victoire.",
    "Tu n'as pas besoin de motivation. Tu as besoin d'un premier pas.",
    "Le scroll ne rend jamais le temps qu'il prend.",
    "Sois l'homme que tu veux devenir, une minute à la fois.",
)

val IDEAS = listOf(
    "Lis 5 pages d'un livre",
    "Bois un grand verre d'eau",
    "Fais 10 pompes",
    "Range ton bureau pendant 2 minutes",
    "Écris 3 choses pour lesquelles tu es reconnaissant",
    "Révise 5 mots d'anglais",
    "Prépare ta journée de demain sur papier",
    "Prie ou médite 2 minutes",
    "Étire-toi pendant 1 minute",
    "Ferme les yeux et respire 10 fois lentement",
)
