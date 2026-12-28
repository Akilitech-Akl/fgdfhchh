package com.akilitech.discipline.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.akilitech.discipline.data.Store
import com.akilitech.discipline.engine.BlockEngine
import com.akilitech.discipline.service.GuardService

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val version by Store.version.collectAsState()
    val now = rememberNow(2000)
    val state = remember(version, now / 2000) { BlockEngine.evaluate() }
    val guardOn = remember(now / 2000) { GuardService.isEnabled(ctx) }
    val locked = Store.strictMode && state.restricted
    val phoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(20.dp))
        Text("Réglages", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        SectionTitle("Protection")
        CardBox(color = (if (guardOn) Good else Danger).copy(alpha = 0.12f)) {
            Column {
                Text(
                    if (guardOn) "Service de blocage actif" else "Service de blocage inactif",
                    fontWeight = FontWeight.Bold,
                    color = if (guardOn) Good else Danger,
                )
                Text(
                    if (guardOn) "Discipline surveille les applications ouvertes et bloque celles qui ne sont pas autorisées."
                    else "Rien n'est bloqué tant que le service d'accessibilité n'est pas activé.",
                    color = Muted, style = MaterialTheme.typography.bodySmall,
                )
                if (!guardOn) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { Text("Ouvrir l'accessibilité") }
                }
            }
        }

        SectionTitle("Appels")
        CardBox {
            Column {
                Text("Les appels passent toujours", fontWeight = FontWeight.SemiBold)
                Text(
                    "Pendant un appel (téléphone ou WhatsApp), l'écran de blocage se retire tout seul. " +
                        "Autorise la détection des appels pour que ça marche aussi quand ça sonne.",
                    color = Muted, style = MaterialTheme.typography.bodySmall,
                )
                val phoneGranted = remember(now / 2000) {
                    ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
                }
                Spacer(Modifier.height(10.dp))
                if (phoneGranted) {
                    Text("✓ Détection des appels activée", color = Good, fontWeight = FontWeight.SemiBold)
                } else {
                    OutlinedButton(onClick = { phoneLauncher.launch(Manifest.permission.READ_PHONE_STATE) }) {
                        Text("Autoriser la détection des appels")
                    }
                }
            }
        }

        SectionTitle("Anti-triche")
        if (locked) {
            Text(
                "Blocage en cours : ces réglages ne peuvent être que renforcés.",
                color = Danger, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )
        }
        CardBox {
            Column {
                SettingSwitch(
                    "Mode strict",
                    "Pendant un blocage : impossible de modifier le programme, de désactiver une règle, d'autoriser une app ou d'arrêter un focus.",
                    Store.strictMode, enabled = !locked || !Store.strictMode,
                ) { Store.strictMode = it }
                Spacer(Modifier.height(14.dp))
                SettingSwitch(
                    "Bloquer les Paramètres",
                    "Pendant un blocage, les Paramètres du téléphone et la désinstallation sont bloqués (pour ne pas pouvoir désactiver Discipline).",
                    Store.blockSettings, enabled = !locked || !Store.blockSettings,
                ) { Store.blockSettings = it }
                Spacer(Modifier.height(14.dp))
                SettingSwitch(
                    "Pause d'urgence",
                    "Depuis l'écran de blocage : ${Store.EMERGENCY_MINUTES} minutes de pause, ${Store.EMERGENCY_PER_DAY} fois par jour maximum, en maintenant le bouton 10 secondes.",
                    Store.emergencyEnabled, enabled = !locked || Store.emergencyEnabled,
                ) { Store.emergencyEnabled = it }
            }
        }

        SectionTitle("Comment ça marche")
        CardBox {
            Column {
                Text("• Tâche à cocher : dès son heure, tout l'écran est verrouillé jusqu'à ce que tu la valides deux fois (honnêtement). Si ce n'est pas fait, « Je m'y mets » lance un minuteur, même d'1 minute.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                Text("• Session : le téléphone est bloqué pendant la plage horaire (ex. Lecture 21:00–22:00).", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                Text("• Pendant un blocage, seules les apps de l'onglet Apps (+ celles ajoutées à la règle) s'ouvrent. Les appels marchent toujours.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                Text("• Tu peux cocher une tâche en avance (ex. prier avant l'heure) : elle ne bloquera pas.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun SettingSwitch(title: String, desc: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(desc, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
