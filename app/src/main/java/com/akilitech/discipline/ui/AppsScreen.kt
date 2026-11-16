package com.akilitech.discipline.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.akilitech.discipline.data.Store
import com.akilitech.discipline.engine.BlockEngine

@Composable
fun AppsScreen() {
    val version by Store.version.collectAsState()
    val now = rememberNow(5000)
    val allowed = remember(version) { Store.allowedApps() }
    val state = remember(version, now / 5000) { BlockEngine.evaluate() }
    val locked = Store.strictMode && state.restricted

    AppList(
        selected = allowed,
        onToggle = { pkg, on -> Store.setAllowed(pkg, on) },
        canEnable = !locked,
        header = {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(20.dp))
                Text("Apps autorisées", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Ces applications restent utilisables pendant les blocages. Tout le reste (YouTube, Instagram, TikTok…) est bloqué.",
                    color = Muted,
                )
                Spacer(Modifier.height(8.dp))
                InfoLine("Toujours autorisés automatiquement : appels téléphoniques, SMS par défaut, clavier, écran d'accueil, urgences.")
                if (locked) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Mode strict : pendant un blocage tu peux retirer des apps, mais pas en ajouter.",
                        color = Danger,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        },
    )
}
