package com.tachionx.orma.data

import com.tachionx.orma.core.Goal
import com.tachionx.orma.core.Med
import com.tachionx.orma.core.Note
import com.tachionx.orma.core.Repeat
import org.json.JSONArray
import org.json.JSONObject

/** Goals, repeated costs, reminders and medicines: few and small, so they live in one document beside the settings. */
data class Extra(val goals: List<Goal> = emptyList(), val repeats: List<Repeat> = emptyList(), val notes: List<Note> = emptyList(), val meds: List<Med> = emptyList(), val taken: Set<String> = emptySet()) {
    /** True while something here needs the clock: a reminder to give, a medicine to announce, a cost to write down. */
    val busy get() = notes.any { !it.done } || meds.any { it.on && it.times.isNotEmpty() } || repeats.any { it.on }
    fun json() = JSONObject().apply {
        put("goals", JSONArray(goals.map { JSONArray(listOf(it.id, it.name, it.target, it.saved, it.due)) }))
        put("repeats", JSONArray(repeats.map { JSONArray(listOf(it.id, it.note, it.amount, it.cat, it.day, it.months, it.next, it.on)) }))
        put("notes", JSONArray(notes.map { JSONArray(listOf(it.id, it.text, it.at, it.lead, it.done, it.told, it.event, it.every, it.days, it.until, it.step, it.nth, JSONArray(it.skips))) }))
        put("meds", JSONArray(meds.map { JSONArray(listOf(it.id, it.name, JSONArray(it.times), it.on)) }))
        put("taken", JSONArray(taken.toList()))
    }
    companion object {
        private fun rows(j: JSONObject, k: String): List<JSONArray> = j.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONArray(it) } } ?: emptyList()
        /** Reads what it can: one broken row never loses the others. */
        fun of(j: JSONObject?): Extra { if (j == null) return Extra()
            fun <T> all(k: String, f: (JSONArray) -> T): List<T> = rows(j, k).mapNotNull { runCatching { f(it) }.getOrNull() }
            return Extra(
                all("goals") { Goal(it.getString(0), it.getString(1), it.getLong(2), it.getLong(3), it.getLong(4)) },
                all("repeats") { Repeat(it.getString(0), it.getString(1), it.getLong(2), it.getString(3), it.getInt(4), it.getInt(5), it.getLong(6), it.getBoolean(7)) },
                all("notes") { Note(it.getString(0), it.getString(1), it.getLong(2), it.getInt(3), it.getBoolean(4), it.getBoolean(5), it.optLong(6), it.optInt(7), it.optInt(8), it.optLong(9), it.optInt(10, 1).coerceAtLeast(1), it.optInt(11), it.optJSONArray(12)?.let { a -> (0 until a.length()).map { i -> a.getLong(i) } } ?: emptyList()) },
                all("meds") { a -> Med(a.getString(0), a.getString(1), a.getJSONArray(2).let { t -> (0 until t.length()).map { t.getInt(it) } }, a.getBoolean(3)) },
                j.optJSONArray("taken")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet())
        }
    }
}
