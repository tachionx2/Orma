package com.tachionx.orma.core

/** One logged fact. A single flat type keeps storage, undo and backup simple. */
data class Entry(
    val id: Long = 0,
    val kind: String,
    val t: Long = 0,              // epoch millis
    val amount: Long = 0,         // cents, negative = expense
    val cat: String = "",
    val note: String = "",
    val food: String = "",        // stable food key
    val grams: Double = 0.0,
    val act: String = "",
    val minutes: Int = 0,
    val km: Double = 0.0,
    val kcal: Int = 0,
    val steps: Int = 0,           // steps logged by hand, or walked inside a sport session
    val kg: Double = 0.0,
    val photo: String = "",
    val end: Long = 0,            // time entries: when it stopped, 0 while it is running
) {
    companion object {
        const val MONEY = "money"; const val FOOD = "food"; const val SPORT = "sport"
        const val STEPS = "steps"; const val WEIGHT = "weight"; const val TIME = "time"
    }
}

class Food(
    val key: String, val it: List<String>, val en: List<String>, val nameIt: String, val nameEn: String,
    val portion: Double, val piece: Double, val inDish: Double, val v: DoubleArray, val src: String,
) {
    fun name(lang: String) = if (lang == "it") nameIt else nameEn
}

object N {
    val keys = listOf("kcal", "prot", "carb", "sug", "fat", "sat", "fib", "na", "A", "C", "D", "E", "K", "B1", "B2", "B3", "B6", "fol", "B12", "ca", "fe", "pot", "mg", "zn", "free")
    const val SIZE = 25
    fun i(k: String) = keys.indexOf(k)
}

/** Food table: base entries understood by voice, custom foods of the user, and the full USDA list for search. */
class FoodBook(base: String) {
    val base: List<Food> = base.lineSequence().filter { it.isNotBlank() }.map { parseLine(it) }.toList()
    private val byKey = HashMap<String, Food>()
    private val alias = mapOf("it" to HashMap<String, Food>(), "en" to HashMap<String, Food>())
    private val stems = mapOf("it" to HashMap<String, Food>(), "en" to HashMap<String, Food>())
    var custom: List<Food> = emptyList(); private set

    init { this.base.forEach { index(it, false) } }

    private fun index(f: Food, over: Boolean) {
        byKey[f.key] = f
        for ((l, names) in listOf("it" to f.it, "en" to f.en)) for (a in names) {
            val k = Txt.norm(a)
            if (over || k !in alias[l]!!) alias[l]!![k] = f
            val s = k.split(' ').joinToString(" ") { stem(it, l) }
            if (over || s !in stems[l]!!) stems[l]!![s] = f
        }
    }

    fun setCustom(list: List<Food>) { custom = list; list.forEach { index(it, true) } }
    fun remember(f: Food) { byKey[f.key] = f }
    operator fun get(key: String): Food? = byKey[key]
    fun exact(k: String, lang: String): Food? = alias[lang]!![k]
    fun find(k: String, lang: String): Food? = exact(k, lang) ?: stems[lang]!![k.split(' ').joinToString(" ") { stem(it, lang) }]

    companion object {
        private val IT_END = Regex("[aeiou]+$"); private val EN_END = Regex("(es|s)$")
        fun stem(w: String, l: String) = if (l == "it") { if (w.length > 4) w.replace(IT_END, "") else w } else w.replace(EN_END, "")
        fun vec(s: String): DoubleArray { val p = s.split(' '); return DoubleArray(N.SIZE) { p.getOrNull(it)?.toDoubleOrNull() ?: 0.0 } }
        fun parseLine(l: String): Food {
            val c = l.split('\t'); val it = c[0].split(';')
            return Food(it[0], it, c[1].split(';'), c[2], c[3], c[4].toDouble(), c[5].toDouble(), c[6].toDouble(), vec(c[7]), c[8])
        }
        /** A row of the full USDA list: id, name, nutrients per 100 g. */
        fun usda(l: String): Food {
            val c = l.split('\t')
            return Food("u:" + c[0], listOf(c[1]), listOf(c[1]), c[1], c[1], 100.0, 100.0, 50.0, vec(c[2]), c[0])
        }
    }
}

object Txt {
    private val MARK = Regex("\\p{M}+"); private val APO = Regex("[’'`]"); private val SP = Regex("\\s+")
    fun norm(s: String): String = java.text.Normalizer.normalize(s.lowercase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD)
        .replace(MARK, "").replace(APO, " ").replace(SP, " ").trim()
    fun cap(s: String) = if (s.isEmpty()) s else s.substring(0, 1).uppercase() + s.substring(1)
    private val TH_IT = Regex("^\\d{1,3}(\\.\\d{3})+(,\\d+)?$"); private val TH_EN = Regex("^\\d{1,3}(,\\d{3})+(\\.\\d+)?$")
    fun num(s: String): Double = when {
        TH_IT.matches(s) -> s.replace(".", "").replace(',', '.').toDouble()
        TH_EN.matches(s) -> s.replace(",", "").toDouble()
        else -> s.replace(',', '.').toDoubleOrNull() ?: 0.0
    }
}
