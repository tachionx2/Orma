package com.tachionx.orma.core

import kotlin.math.max

class Act(val id: String, val en: String, val met: Double, words: String) {
    val re = Regex("\\b($words)\\b")
    fun name(lang: String) = if (lang == "it") Txt.cap(id) else en
}

data class Me(
    val sex: String = "m", val age: Int = 40, val h: Double = 175.0, val w: Double = 75.0,
    val mode: String = "lose", val target: Double = 72.0, val rate: Double = .5, val fixedKcal: Int = 2000,
)

object Body {
    val acts = listOf(
        Act("corsa", "Running", 9.3, "corsa|corso|correre|corsetta|jogging|run|ran|running"),
        Act("camminata", "Walking", 3.8, "camminata|camminato|camminare|passeggiata|passeggiato|walk|walked|walking"),
        Act("bici", "Cycling", 6.8, "bici|bicicletta|pedalato|pedalata|ciclismo|bike|biking|cycling|cycled|spinning"),
        Act("nuoto", "Swimming", 6.0, "nuoto|nuotato|nuotata|nuotare|swim|swam|swimming"),
        Act("pesi", "Weights", 5.0, "pesi|palestra|sala pesi|gym|weights|weightlifting"),
        Act("escursione", "Hiking", 5.3, "escursione|trekking|montagna|hike|hiked|hiking"),
        Act("yoga", "Yoga", 2.5, "yoga|stretching"), Act("pilates", "Pilates", 3.0, "pilates"),
        Act("calcio", "Football", 7.0, "calcio|calcetto|football|soccer"), Act("tennis", "Tennis", 7.3, "tennis"),
        Act("padel", "Padel", 6.0, "padel|paddle"), Act("basket", "Basketball", 6.5, "basket|pallacanestro|basketball"),
        Act("volley", "Volleyball", 4.0, "pallavolo|volley|beach volley|volleyball"), Act("sci", "Skiing", 7.0, "sci|sciato|snowboard|ski|skied|skiing"),
        Act("danza", "Dance", 5.0, "danza|ballo|ballato|zumba|dance|danced|dancing"), Act("hiit", "HIIT", 8.0, "hiit|crossfit|circuito"),
        Act("ellittica", "Elliptical", 5.0, "ellittica|elliptical"), Act("boxe", "Boxing", 7.8, "boxe|arti marziali|karate|judo|boxing"),
        Act("arrampicata", "Climbing", 5.8, "arrampicata|climbing"), Act("remo", "Rowing", 6.0, "remo|canottaggio|vogatore|rowing"),
    )
    val usual = mapOf("corsa" to 9.5, "camminata" to 4.8, "bici" to 18.0, "nuoto" to 2.5, "escursione" to 3.8)
    fun act(id: String) = acts.firstOrNull { it.id == id }

    /** ACSM equations for walking and running, Compendium METs for the rest. */
    fun met(id: String, kmh: Double): Double = when {
        id == "corsa" && kmh > 0 -> (.2 * kmh * 1000 / 60 + 3.5) / 3.5
        id == "camminata" && kmh > 0 -> (.1 * kmh * 1000 / 60 + 3.5) / 3.5
        id == "bici" && kmh > 0 -> if (kmh < 16) 4.0 else if (kmh < 19) 6.8 else if (kmh < 22.5) 8.0 else if (kmh < 25.7) 10.0 else 12.0
        else -> act(id)?.met ?: 4.0
    }
    /** Net of resting burn, which the daily target already counts. */
    fun sport(id: String, min: Double, km: Double, kg: Double): Double =
        max(0.0, (met(id, if (km > 0 && min > 0) km / (min / 60) else 0.0) - 1) * kg * min / 60)

    private fun stride(u: Me) = u.h * (if (u.sex == "f") .413 else .415) / 100
    const val RUN_STRIDE = 1.45    // a running step is about this much longer than a walking one
    fun stepKm(n: Int, fast: Int, u: Me) = ((n - fast) + fast * RUN_STRIDE) * stride(u) / 1000
    fun stepKcal(n: Int, fast: Int, u: Me) = u.w * stride(u) / 1000 * (.5 * (n - fast) + 1.0 * fast * RUN_STRIDE)

    fun bmr(u: Me) = 10 * u.w + 6.25 * u.h - 5 * u.age + (if (u.sex == "f") -161 else 5)   // Mifflin-St Jeor
    fun minWeight(u: Me) = 18.5 * (u.h / 100) * (u.h / 100)                                 // lower edge of healthy BMI

    class Goal(val base: Double, val kcal: Double, val slowed: Boolean, val weeks: Int, val target: Double)
    fun goal(u: Me): Goal {
        val rest = bmr(u); val base = rest * 1.2
        if (u.mode == "fixed") return Goal(base, max(1200.0, u.fixedKcal.toDouble()), u.fixedKcal < 1200, 0, u.w)
        val tw = max(u.target, minWeight(u)); val lose = u.w > tw + .05
        val want = base - (if (lose) u.rate * 1100 else 0.0)
        val g = maxOf(want, rest, 1200.0); val real = (base - g) / 1100
        return Goal(base, g, lose && g > want + 1, if (lose && real > .02) Math.ceil((u.w - tw) / real).toInt() else 0, tw)
    }

    class Need(val prot: Double, val fib: Double, val max: Map<String, Double>, val min: Map<String, Double>)
    /** EFSA reference values for adults; WHO limits for free sugars, saturated fat and sodium. */
    fun need(u: Me, kcal: Double): Need {
        val m = u.sex != "f"; val mj = kcal * .004184
        return Need(.83 * u.w, 25.0, linkedMapOf("free" to .1 * kcal / 4, "sat" to .1 * kcal / 9, "na" to 2000.0), linkedMapOf(
            "A" to (if (m) 750.0 else 650.0), "B1" to .1 * mj, "B2" to 1.6, "B3" to 1.6 * mj, "B6" to (if (m) 1.7 else 1.6), "fol" to 330.0, "B12" to 4.0,
            "C" to (if (m) 110.0 else 95.0), "D" to 15.0, "E" to (if (m) 13.0 else 11.0), "K" to 70.0,
            "ca" to (if (u.age < 25) 1000.0 else 950.0), "fe" to (if (!m && u.age < 50) 16.0 else 11.0), "pot" to 3500.0, "mg" to (if (m) 350.0 else 300.0), "zn" to (if (m) 11.7 else 9.3)))
    }
}
