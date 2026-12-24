package com.tachionx.orma.data

import com.tachionx.orma.core.Me
import org.json.JSONObject

data class Settings(
    val setUp: Boolean = false, val lang: String = "it", val theme: String = "auto", val start: Long = 0, val first: Int = 1,
    val me: Me = Me(), val addBurned: Boolean = true, val stepGoal: Int = 8000, val trackSteps: Boolean = false,
    val nMoney: Boolean = false, val nFood: Boolean = false, val nSit: Boolean = false, val sitMin: Int = 60, val nEvening: Boolean = false,
    val runAct: String = "", val runStart: Long = 0, val runSteps: Int = 0,
    val lastBackup: Long = 0, val backupSnooze: Long = 0, val pocket: Boolean = true,
    /** Off unless asked for: a monthly cap for each category (cents) and the history of one category alone. */
    val byCat: Boolean = false, val caps: Map<String, Long> = emptyMap(),
    /** Saving goals are off unless asked for; [cal] copies reminders into the phone's calendar; [glasses] is the water aim for a day. */
    val goals: Boolean = false, val cal: Boolean = false, val lead: Int = 0, val glasses: Int = 8,
) {
    fun json() = JSONObject().apply {
        put("setUp", setUp); put("lang", lang); put("theme", theme); put("start", start); put("first", first)
        put("sex", me.sex); put("age", me.age); put("h", me.h); put("w", me.w); put("mode", me.mode); put("target", me.target); put("rate", me.rate); put("fixedKcal", me.fixedKcal)
        put("addBurned", addBurned); put("stepGoal", stepGoal); put("trackSteps", trackSteps)
        put("nMoney", nMoney); put("nFood", nFood); put("nSit", nSit); put("sitMin", sitMin); put("nEvening", nEvening)
        put("runAct", runAct); put("runStart", runStart); put("runSteps", runSteps)
        put("lastBackup", lastBackup); put("backupSnooze", backupSnooze); put("pocket", pocket)
        put("goals", goals); put("cal", cal); put("lead", lead); put("glasses", glasses); put("byCat", byCat); put("caps", JSONObject().also { o -> caps.forEach { (k, v) -> o.put(k, v) } })
    }
    companion object {
        fun of(j: JSONObject): Settings { val d = Settings(); val m = d.me; return Settings(
            j.optBoolean("setUp"), j.optString("lang", d.lang), j.optString("theme", d.theme), j.optLong("start"), j.optInt("first", 1).coerceIn(1, 28),
            Me(j.optString("sex", m.sex), j.optInt("age", m.age), j.optDouble("h", m.h), j.optDouble("w", m.w), j.optString("mode", m.mode), j.optDouble("target", m.target), j.optDouble("rate", m.rate), j.optInt("fixedKcal", m.fixedKcal)),
            j.optBoolean("addBurned", true), j.optInt("stepGoal", d.stepGoal), j.optBoolean("trackSteps"),
            j.optBoolean("nMoney"), j.optBoolean("nFood"), j.optBoolean("nSit"), j.optInt("sitMin", d.sitMin), j.optBoolean("nEvening"),
            j.optString("runAct"), j.optLong("runStart"), j.optInt("runSteps"),
            j.optLong("lastBackup"), j.optLong("backupSnooze"), j.optBoolean("pocket", true),
            j.optBoolean("byCat"), j.optJSONObject("caps")?.let { o -> o.keys().asSequence().filter { o.optLong(it) > 0 }.associateWith { o.optLong(it) } } ?: emptyMap(),
            j.optBoolean("goals"), j.optBoolean("cal"), j.optInt("lead"), j.optInt("glasses", 8).coerceIn(1, 30)) }
    }
}
