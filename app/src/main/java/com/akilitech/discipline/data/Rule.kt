package com.akilitech.discipline.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * TASK    = tâche à cocher : à partir de l'heure de début, le téléphone est bloqué
 *           tant qu'elle n'est pas cochée (ex. « Prier » à 05:00).
 * SESSION = plage horaire bloquée (ex. « Lecture » de 21:00 à 22:00).
 */
enum class RuleType { TASK, SESSION }

data class Rule(
    val id: String = UUID.randomUUID().toString(),
    val type: RuleType,
    val name: String,
    /** Jours actifs : 1 = lundi … 7 = dimanche. */
    val days: Set<Int> = (1..7).toSet(),
    /** Minutes depuis minuit. */
    val startMin: Int,
    /** Fin (sessions uniquement). Peut être < startMin pour passer minuit. */
    val endMin: Int = startMin,
    /** Applications autorisées en plus pendant cette règle (ex. Claude pour l'anglais). */
    val extraApps: Set<String> = emptySet(),
    val enabled: Boolean = true,
    /** true = blocage total (seuls les appels passent). false = les apps autorisées restent utilisables. */
    val totalBlock: Boolean = true,
    /** Jour de création (epochDay) : la série ne compte pas les jours d'avant. 0 = inconnu. */
    val createdDay: Long = java.time.LocalDate.now().toEpochDay(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("name", name)
        put("days", JSONArray(days.sorted()))
        put("start", startMin)
        put("end", endMin)
        put("apps", JSONArray(extraApps.toList()))
        put("enabled", enabled)
        put("total", totalBlock)
        put("created", createdDay)
    }

    companion object {
        fun fromJson(o: JSONObject): Rule {
            val daysArr = o.getJSONArray("days")
            val appsArr = o.optJSONArray("apps")
            return Rule(
                id = o.getString("id"),
                type = RuleType.valueOf(o.getString("type")),
                name = o.getString("name"),
                days = (0 until daysArr.length()).map { daysArr.getInt(it) }.toSet(),
                startMin = o.getInt("start"),
                endMin = o.optInt("end", o.getInt("start")),
                extraApps = if (appsArr == null) emptySet()
                else (0 until appsArr.length()).map { appsArr.getString(it) }.toSet(),
                enabled = o.optBoolean("enabled", true),
                totalBlock = o.optBoolean("total", true),
                createdDay = o.optLong("created", 0L),
            )
        }
    }
}

fun Int.hhmm(): String = "%02d:%02d".format(this / 60, this % 60)

private val DAY_LETTERS = listOf("L", "M", "M", "J", "V", "S", "D")
fun dayLetter(day: Int): String = DAY_LETTERS[day - 1]

fun daysSummary(days: Set<Int>): String = when {
    days.size == 7 -> "Tous les jours"
    days == setOf(1, 2, 3, 4, 5) -> "En semaine"
    days == setOf(6, 7) -> "Le week-end"
    days.isEmpty() -> "Aucun jour"
    else -> days.sorted().joinToString(" ") { dayLetter(it) }
}
