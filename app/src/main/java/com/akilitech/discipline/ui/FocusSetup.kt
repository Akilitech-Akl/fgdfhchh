package com.akilitech.discipline.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.akilitech.discipline.data.Store
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val FOCUS_LABELS = listOf("Travail", "Étude", "Lecture", "Écriture", "Prière", "Sport")

/** Panneau « Focus travail » : tu choisis toi-même la durée. */
@Composable
fun FocusSetupSheet(guardOn: Boolean, onDismiss: () -> Unit, onStart: (minutes: Int, label: String, total: Boolean) -> Unit) {
    var minutes by remember { mutableIntStateOf(Store.lastFocusMinutes.coerceIn(1, 600)) }
    var label by remember { mutableStateOf(Store.focusLabel.takeIf { it in FOCUS_LABELS } ?: "Travail") }
    var total by remember { mutableStateOf(Store.focusTotal) }
    val now = rememberNow(15_000)
    val endTime = remember(minutes, now / 15_000) {
        LocalTime.now().plusMinutes(minutes.toLong()).format(DateTimeFormatter.ofPattern("HH:mm"))
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Annuler", color = Muted,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onDismiss).padding(10.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text("Focus travail", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = Ink)
            Text(
                "Tu choisis la durée. Ton téléphone se tait : tout est bloqué sauf les appels.",
                color = Muted,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(Modifier.height(28.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FOCUS_LABELS.forEach { l -> Chip(l, l == label) { label = l } }
            }

            Spacer(Modifier.height(30.dp))
            MinutesPicker(minutes, { minutes = it }, presets = listOf(10, 20, 30, 45, 60, 90, 120, 180))
            Spacer(Modifier.height(10.dp))
            Text("Fin à $endTime", color = Accent, fontWeight = FontWeight.SemiBold)

            Spacer(Modifier.height(28.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Card1)
                    .clickable { total = !total }
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Blocage total", fontWeight = FontWeight.SemiBold, color = Ink)
                    Text(
                        if (total) "Tout est bloqué, même l'écran d'accueil. Seuls les appels passent."
                        else "Les apps autorisées (WhatsApp, Chrome…) restent utilisables.",
                        color = Muted, style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = total, onCheckedChange = { total = it })
            }

            if (!guardOn) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "⚠️ La protection n'est pas activée : rien ne sera bloqué. Active-la depuis l'écran Aujourd'hui.",
                    color = Danger, style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(Modifier.height(28.dp))
            BigButton("Démarrer · $minutes min") { onStart(minutes, label, total) }
            Spacer(Modifier.height(10.dp))
            Text(
                if (Store.strictMode) "Mode strict : impossible d'arrêter avant la fin." else "Tu pourras arrêter depuis l'appli.",
                color = Muted, style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

