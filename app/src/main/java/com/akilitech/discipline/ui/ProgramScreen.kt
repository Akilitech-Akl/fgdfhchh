package com.akilitech.discipline.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.akilitech.discipline.data.Rule
import com.akilitech.discipline.data.RuleType
import com.akilitech.discipline.data.Store
import com.akilitech.discipline.data.dayLetter
import com.akilitech.discipline.data.daysSummary
import com.akilitech.discipline.data.hhmm
import com.akilitech.discipline.engine.AppCatalog
import com.akilitech.discipline.engine.BlockEngine

@Composable
fun ProgramScreen() {
    val version by Store.version.collectAsState()
    val now = rememberNow(5000)
    val rules = remember(version) { Store.rules() }
    val state = remember(version, now / 5000) { BlockEngine.evaluate() }
    val locked = Store.strictMode && state.restricted
    var editing by remember { mutableStateOf<Rule?>(null) }
    var creating by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(20.dp))
            Text("Programme", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Ton programme journalier. Modifiable à volonté (hors blocage).", color = Muted)

            if (locked) {
                Spacer(Modifier.height(12.dp))
                CardBox(color = Danger.copy(alpha = 0.12f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, null, tint = Danger)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Mode strict : le programme ne peut pas être modifié pendant un blocage. Tu peux seulement ajouter des règles.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            SectionTitle("Tâches à cocher")
            InfoLine("À partir de l'heure indiquée, le téléphone est bloqué tant que la tâche n'est pas cochée.")
            Spacer(Modifier.height(8.dp))
            RuleList(rules.filter { it.type == RuleType.TASK }, locked) { editing = it }

            SectionTitle("Sessions bloquées")
            InfoLine("Pendant la plage horaire, seules les apps autorisées fonctionnent.")
            Spacer(Modifier.height(8.dp))
            RuleList(rules.filter { it.type == RuleType.SESSION }, locked) { editing = it }
            Spacer(Modifier.height(100.dp))
        }
        ExtendedFloatingActionButton(
            onClick = { creating = true },
            icon = { Icon(Icons.Default.Add, null) },
            text = { Text("Ajouter") },
            containerColor = Accent,
            contentColor = Color(0xFF2A1E00),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        )
    }

    if (creating) {
        RuleEditor(initial = null, locked = false, appsLocked = locked, onDismiss = { creating = false }, onSave = {
            Store.saveRule(it); creating = false
        }, onDelete = null)
    }
    editing?.let { r ->
        RuleEditor(initial = r, locked = locked, appsLocked = locked, onDismiss = { editing = null }, onSave = {
            Store.saveRule(it); editing = null
        }, onDelete = { Store.deleteRule(r.id); editing = null })
    }
}

@Composable
private fun RuleList(rules: List<Rule>, locked: Boolean, onEdit: (Rule) -> Unit) {
    if (rules.isEmpty()) {
        CardBox { Text("Rien pour l'instant.", color = Muted) }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rules.sortedBy { it.startMin }.forEach { r ->
            CardBox(onClick = { onEdit(r) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.name, fontWeight = FontWeight.SemiBold, color = if (r.enabled) Ink else Muted)
                        val time = if (r.type == RuleType.TASK) "dès ${r.startMin.hhmm()}"
                        else "${r.startMin.hhmm()} – ${r.endMin.hhmm()}"
                        Text(
                            "$time · ${daysSummary(r.days)} · ${if (r.totalBlock) "blocage total" else "souple"}",
                            color = Muted, style = MaterialTheme.typography.bodySmall,
                        )
                        if (r.extraApps.isNotEmpty()) {
                            Text(
                                "+ ${r.extraApps.size} app${if (r.extraApps.size > 1) "s" else ""} autorisée${if (r.extraApps.size > 1) "s" else ""}",
                                color = Accent, style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Switch(
                        checked = r.enabled,
                        onCheckedChange = { Store.saveRule(r.copy(enabled = it)) },
                        // En mode strict pendant un blocage : on peut activer, pas désactiver.
                        enabled = !locked || !r.enabled,
                    )
                }
            }
        }
    }
}

@Composable
fun RuleEditor(
    initial: Rule?,
    locked: Boolean,
    /** Pendant un blocage strict, impossible d'ajouter des apps autorisées (même à une nouvelle règle). */
    appsLocked: Boolean,
    onDismiss: () -> Unit,
    onSave: (Rule) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val ctx = LocalContext.current
    var type by remember { mutableStateOf(initial?.type ?: RuleType.TASK) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var start by remember { mutableStateOf(initial?.startMin ?: (8 * 60)) }
    var end by remember { mutableStateOf(initial?.takeIf { it.type == RuleType.SESSION }?.endMin ?: (9 * 60)) }
    var days by remember { mutableStateOf(initial?.days ?: (1..7).toSet()) }
    var apps by remember { mutableStateOf(initial?.extraApps ?: emptySet()) }
    var total by remember { mutableStateOf(initial?.totalBlock ?: true) }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    var pickApps by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val readOnly = locked && initial != null
    val valid = name.isNotBlank() && days.isNotEmpty() && (type == RuleType.TASK || start != end)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Fermer") }
                    Text(
                        if (initial == null) "Nouvelle règle" else if (readOnly) "Règle (verrouillée)" else "Modifier",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(16.dp))

                Text("Type", color = Muted, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TypeChoice(
                        "Tâche à cocher", "Bloque jusqu'à ce que tu coches",
                        type == RuleType.TASK, !readOnly, Modifier.weight(1f),
                    ) { type = RuleType.TASK }
                    TypeChoice(
                        "Session", "Bloque sur une plage horaire",
                        type == RuleType.SESSION, !readOnly, Modifier.weight(1f),
                    ) { type = RuleType.SESSION }
                }

                Spacer(Modifier.height(20.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (type == RuleType.TASK) "Nom (ex. Prier, Sport…)" else "Nom (ex. Lecture, Écriture…)") },
                    singleLine = true,
                    enabled = !readOnly,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                )

                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TimeBox(
                        if (type == RuleType.TASK) "Bloque à partir de" else "Début",
                        start, !readOnly, Modifier.weight(1f),
                    ) { pickStart = true }
                    if (type == RuleType.SESSION) {
                        TimeBox("Fin", end, !readOnly, Modifier.weight(1f)) { pickEnd = true }
                    }
                }
                if (type == RuleType.SESSION && end < start) {
                    Spacer(Modifier.height(6.dp))
                    InfoLine("La session se termine le lendemain à ${end.hhmm()}.")
                }

                Spacer(Modifier.height(20.dp))
                Text("Jours", color = Muted, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (1..7).forEach { d ->
                        val sel = d in days
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (sel) Accent else Card1)
                                .border(1.dp, if (sel) Accent else Card2, CircleShape)
                                .clickable(enabled = !readOnly) { days = if (sel) days - d else days + d },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                dayLetter(d),
                                color = if (sel) Color(0xFF2A1E00) else Ink,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text("Niveau de blocage", color = Muted, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TypeChoice(
                        "Total", "Tout est bloqué, même l'accueil. Seuls les appels passent.",
                        total, !readOnly, Modifier.weight(1f),
                    ) { total = true }
                    TypeChoice(
                        "Souple", "Les apps autorisées (WhatsApp, Chrome…) restent ouvertes.",
                        !total, !readOnly, Modifier.weight(1f),
                    ) { total = false }
                }

                Spacer(Modifier.height(20.dp))
                Text("Applications en plus", color = Muted, style = MaterialTheme.typography.labelLarge)
                InfoLine("Utilisables pendant cette règle en plus des apps autorisées (ex. Claude pour l'anglais, une app de Coran pour la prière).")
                Spacer(Modifier.height(8.dp))
                if (apps.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        apps.forEach { p ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AppIcon(p, 28.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(AppCatalog.label(ctx, p))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (appsLocked) {
                    InfoLine("Verrouillé pendant le blocage en cours (mode strict).")
                    Spacer(Modifier.height(6.dp))
                }
                OutlinedButton(onClick = { pickApps = true }, enabled = !readOnly && !appsLocked) {
                    Text(if (apps.isEmpty()) "Choisir des applications" else "Modifier la liste")
                }

                Spacer(Modifier.height(28.dp))
                Button(
                    onClick = {
                        onSave(
                            (initial ?: Rule(type = type, name = "", startMin = start)).copy(
                                type = type,
                                name = name.trim(),
                                startMin = start,
                                endMin = if (type == RuleType.SESSION) end else start,
                                days = days,
                                extraApps = apps,
                                totalBlock = total,
                            )
                        )
                    },
                    enabled = valid && !readOnly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF2A1E00)),
                ) { Text("Enregistrer", fontWeight = FontWeight.Bold) }
                if (onDelete != null && !readOnly) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Supprimer cette règle", color = Danger)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (pickStart) TimePickDialog(start, "Heure", { pickStart = false }) { start = it; pickStart = false }
    if (pickEnd) TimePickDialog(end, "Fin", { pickEnd = false }) { end = it; pickEnd = false }
    if (pickApps) {
        Dialog(onDismissRequest = { pickApps = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = Bg) {
                Column {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { pickApps = false }) { Icon(Icons.Default.Close, "Fermer") }
                        Text(
                            "Apps en plus pour cette règle",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { pickApps = false }) { Text("OK") }
                    }
                    AppList(selected = apps, onToggle = { p, on -> apps = if (on) apps + p else apps - p })
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer « ${initial?.name} » ?") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete?.invoke() }) { Text("Supprimer", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun TypeChoice(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Accent.copy(alpha = 0.14f) else Card1)
            .border(1.5.dp, if (selected) Accent else Card2, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(14.dp)
    ) {
        Text(title, fontWeight = FontWeight.SemiBold, color = if (selected) Accent else Ink)
        Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TimeBox(label: String, minutes: Int, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Card1)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(14.dp)
    ) {
        Text(label, color = Muted, style = MaterialTheme.typography.bodySmall)
        Text(minutes.hhmm(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    }
}
