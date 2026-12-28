package com.akilitech.discipline.engine

import com.akilitech.discipline.data.Rule
import com.akilitech.discipline.data.RuleType
import com.akilitech.discipline.data.Store
import java.time.LocalDate
import java.time.LocalDateTime

data class ActiveSession(val rule: Rule, val endsAt: LocalDateTime)

data class BlockState(
    /** Une règle est en cours (tâche non cochée, session ou focus). */
    val restricted: Boolean,
    /** Pause d'urgence en cours. */
    val paused: Boolean,
    val pendingTasks: List<Rule>,
    val sessions: List<ActiveSession>,
    val focusUntil: Long,
    val pauseUntil: Long,
    val extraAllowed: Set<String>,
    /** Blocage total : rien ne passe à part les appels (et les apps propres à la règle). */
    val total: Boolean = true,
    /** Tâche sur laquelle tu es en train de travailler (« je m'y mets »). */
    val timerTask: Rule? = null,
    val timerStart: Long = 0L,
    val timerUntil: Long = 0L,
    val focusStart: Long = 0L,
    val focusLabel: String = "Focus",
) {
    val blocked: Boolean get() = restricted && !paused
}

object BlockEngine {

    private fun minutes(t: LocalDateTime) = t.hour * 60 + t.minute

    fun evaluate(now: LocalDateTime = LocalDateTime.now()): BlockState {
        val rules = Store.rules().filter { it.enabled }
        val done = Store.completed(now.toLocalDate())
        val pending = rules.filter { it.type == RuleType.TASK && taskStarted(it, now) && it.id !in done }
        val sessions = rules.filter { it.type == RuleType.SESSION }
            .mapNotNull { r -> sessionEnd(r, now)?.let { ActiveSession(r, it) } }
        val nowMs = System.currentTimeMillis()
        val focus = Store.focusUntil.takeIf { it > nowMs } ?: 0L
        val pause = Store.pauseUntil.takeIf { it > nowMs } ?: 0L
        val timerId = Store.taskTimerId
        val timerUntil = Store.taskTimerUntil
        val timerTask = if (timerId != null && timerUntil > nowMs && timerId !in done)
            rules.firstOrNull { it.id == timerId } else null
        val restricted = pending.isNotEmpty() || sessions.isNotEmpty() || focus > 0 || timerTask != null
        val extra = (pending.flatMap { it.extraApps } + sessions.flatMap { it.rule.extraApps } +
            (timerTask?.extraApps ?: emptySet())).toSet()
        val total = pending.any { it.totalBlock } || sessions.any { it.rule.totalBlock } ||
            (focus > 0 && Store.focusTotal) || timerTask != null
        return BlockState(
            restricted = restricted,
            paused = pause > 0,
            pendingTasks = pending,
            sessions = sessions,
            focusUntil = focus,
            pauseUntil = pause,
            extraAllowed = extra,
            total = total,
            timerTask = timerTask,
            timerStart = if (timerTask != null) Store.taskTimerStart else 0L,
            timerUntil = if (timerTask != null) timerUntil else 0L,
            focusStart = if (focus > 0) Store.focusStart else 0L,
            focusLabel = Store.focusLabel,
        )
    }

    fun isScheduledOn(rule: Rule, date: LocalDate) = date.dayOfWeek.value in rule.days

    fun taskStarted(rule: Rule, now: LocalDateTime) =
        isScheduledOn(rule, now.toLocalDate()) && minutes(now) >= rule.startMin

    /** Heure de fin si la session est en cours maintenant, sinon null. */
    fun sessionEnd(rule: Rule, now: LocalDateTime): LocalDateTime? {
        val today = now.toLocalDate()
        val m = minutes(now)
        val s = rule.startMin
        val e = rule.endMin
        if (s < e) {
            if (isScheduledOn(rule, today) && m >= s && m < e) return today.atStartOfDay().plusMinutes(e.toLong())
        } else if (s > e) { // passe minuit
            if (isScheduledOn(rule, today) && m >= s) return today.plusDays(1).atStartOfDay().plusMinutes(e.toLong())
            if (isScheduledOn(rule, today.minusDays(1)) && m < e) return today.atStartOfDay().plusMinutes(e.toLong())
        }
        return null
    }

    /** Prochaine règle qui va démarrer aujourd'hui. */
    fun nextUp(now: LocalDateTime = LocalDateTime.now()): Rule? {
        val m = minutes(now)
        val done = Store.completed(now.toLocalDate())
        return Store.rules()
            .filter { it.enabled && isScheduledOn(it, now.toLocalDate()) && it.startMin > m && it.id !in done }
            .minByOrNull { it.startMin }
    }

    /** Nombre de jours d'affilée où toutes les tâches ont été cochées. */
    fun streak(today: LocalDate = LocalDate.now()): Int {
        val tasks = Store.rules().filter { it.enabled && it.type == RuleType.TASK }
        if (tasks.isEmpty()) return 0
        fun tasksOn(d: LocalDate) = tasks.filter { isScheduledOn(it, d) && d.toEpochDay() >= it.createdDay }
        fun allDone(d: LocalDate): Boolean {
            val ts = tasksOn(d)
            return ts.isNotEmpty() && Store.completed(d).containsAll(ts.map { it.id })
        }
        var d = today
        if (!allDone(d)) d = d.minusDays(1)
        var count = 0
        var guard = 0
        while (guard++ < 120) {
            if (tasksOn(d).isEmpty()) {
                d = d.minusDays(1); continue
            }
            if (allDone(d)) {
                count++; d = d.minusDays(1)
            } else break
        }
        return count
    }
}
