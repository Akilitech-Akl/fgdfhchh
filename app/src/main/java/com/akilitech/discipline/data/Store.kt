package com.akilitech.discipline.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Stockage local (SharedPreferences). Tout reste sur le téléphone. */
object Store {
    private lateinit var prefs: SharedPreferences
    private val _version = MutableStateFlow(0)

    /** Change à chaque modification : l'interface s'en sert pour se rafraîchir. */
    val version: StateFlow<Int> = _version.asStateFlow()

    private var rulesCache: List<Rule>? = null

    val DEFAULT_ALLOWED = setOf(
        // Appels & messages
        "com.whatsapp", "com.whatsapp.w4b",
        "com.google.android.dialer", "com.samsung.android.dialer", "com.android.dialer",
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms",
        "com.google.android.contacts", "com.samsung.android.app.contacts", "com.android.contacts",
        // Recherche / lecture en ligne
        "com.android.chrome",
        // Réveil
        "com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.android.deskclock",
    )

    const val CLAUDE_PACKAGE = "com.anthropic.claude"

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("discipline", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("seeded", false)) seed()
    }

    private fun bump() {
        _version.value = _version.value + 1
    }

    private fun seed() {
        val rules = listOf(
            Rule(type = RuleType.TASK, name = "Prier", startMin = 5 * 60),
            Rule(
                type = RuleType.TASK, name = "Anglais avec Claude", startMin = 20 * 60,
                extraApps = setOf(CLAUDE_PACKAGE),
            ),
            Rule(
                type = RuleType.SESSION, name = "Lecture", startMin = 21 * 60 + 30,
                endMin = 22 * 60 + 30, enabled = false,
            ),
        )
        prefs.edit()
            .putString("rules", JSONArray(rules.map { it.toJson() }).toString())
            .putStringSet("allowed", DEFAULT_ALLOWED)
            .putBoolean("seeded", true)
            .apply()
    }

    // ---------- Règles ----------

    fun rules(): List<Rule> {
        rulesCache?.let { return it }
        val arr = runCatching { JSONArray(prefs.getString("rules", "[]")) }.getOrDefault(JSONArray())
        val list = (0 until arr.length()).mapNotNull {
            runCatching { Rule.fromJson(arr.getJSONObject(it)) }.getOrNull()
        }
        rulesCache = list
        return list
    }

    private fun writeRules(list: List<Rule>) {
        rulesCache = list
        prefs.edit().putString("rules", JSONArray(list.map { it.toJson() }).toString()).apply()
        bump()
    }

    fun saveRule(rule: Rule) {
        val list = rules().toMutableList()
        val i = list.indexOfFirst { it.id == rule.id }
        if (i >= 0) list[i] = rule else list.add(rule)
        writeRules(list)
    }

    fun deleteRule(id: String) = writeRules(rules().filterNot { it.id == id })

    // ---------- Applications autorisées ----------

    fun allowedApps(): Set<String> = prefs.getStringSet("allowed", emptySet())!!.toSet()

    fun setAllowed(pkg: String, allowed: Boolean) {
        val s = allowedApps().toMutableSet()
        if (allowed) s.add(pkg) else s.remove(pkg)
        prefs.edit().putStringSet("allowed", s).apply()
        bump()
    }

    // ---------- Tâches cochées ----------

    private fun completions(): JSONObject =
        runCatching { JSONObject(prefs.getString("done", "{}")!!) }.getOrDefault(JSONObject())

    fun completed(date: LocalDate = LocalDate.now()): Set<String> {
        val a = completions().optJSONArray(date.toString()) ?: return emptySet()
        return (0 until a.length()).map { a.getString(it) }.toSet()
    }

    fun setCompleted(ruleId: String, done: Boolean, date: LocalDate = LocalDate.now()) {
        val o = completions()
        val set = completed(date).toMutableSet()
        if (done) set.add(ruleId) else set.remove(ruleId)
        o.put(date.toString(), JSONArray(set.toList()))
        val cutoff = date.minusDays(120).toString()
        o.keys().asSequence().toList().filter { it < cutoff }.forEach { o.remove(it) }
        prefs.edit().putString("done", o.toString()).apply()
        bump()
    }

    // ---------- Focus immédiat & pause d'urgence ----------

    var focusUntil: Long
        get() = prefs.getLong("focusUntil", 0L)
        set(v) {
            prefs.edit().putLong("focusUntil", v).apply(); bump()
        }

    var pauseUntil: Long
        get() = prefs.getLong("pauseUntil", 0L)
        set(v) {
            prefs.edit().putLong("pauseUntil", v).apply(); bump()
        }

    const val EMERGENCY_PER_DAY = 2
    const val EMERGENCY_MINUTES = 5

    fun emergenciesUsedToday(): Int =
        if (prefs.getString("emDate", "") == LocalDate.now().toString()) prefs.getInt("emCount", 0) else 0

    fun useEmergency() {
        prefs.edit()
            .putString("emDate", LocalDate.now().toString())
            .putInt("emCount", emergenciesUsedToday() + 1)
            .putLong("pauseUntil", System.currentTimeMillis() + EMERGENCY_MINUTES * 60_000L)
            .apply()
        bump()
    }

    // ---------- Réglages ----------

    var blockSettings: Boolean
        get() = prefs.getBoolean("blockSettings", true)
        set(v) {
            prefs.edit().putBoolean("blockSettings", v).apply(); bump()
        }

    var strictMode: Boolean
        get() = prefs.getBoolean("strictMode", true)
        set(v) {
            prefs.edit().putBoolean("strictMode", v).apply(); bump()
        }

    var emergencyEnabled: Boolean
        get() = prefs.getBoolean("emergencyEnabled", true)
        set(v) {
            prefs.edit().putBoolean("emergencyEnabled", v).apply(); bump()
        }
}
