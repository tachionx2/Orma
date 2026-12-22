package com.tachionx.orma.core

/** Numbers written in words, Italian and English, 0 to 9999. */
object Numbers {
    private val it = HashMap<String, Double>(); private val en = HashMap<String, Double>()
    init {
        val u = listOf("", "uno", "due", "tre", "quattro", "cinque", "sei", "sette", "otto", "nove", "dieci", "undici", "dodici", "tredici", "quattordici", "quindici", "sedici", "diciassette", "diciotto", "diciannove")
        val d = listOf("", "", "venti", "trenta", "quaranta", "cinquanta", "sessanta", "settanta", "ottanta", "novanta")
        fun i99(n: Int) = if (n < 20) u[n] else (if (n % 10 == 1 || n % 10 == 8) d[n / 10].dropLast(1) else d[n / 10]) + u[n % 10]
        fun i999(n: Int) = if (n < 100) i99(n) else (if (n < 200) "" else u[n / 100]) + "cento" + i99(n % 100)
        val e = listOf("", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen")
        val t = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
        fun e99(n: Int) = if (n < 20) e[n] else t[n / 10] + e[n % 10]
        for (n in 1..9999) {
            val k = n / 1000; val v = n.toDouble()
            it[(if (k == 0) "" else if (k == 1) "mille" else u[k] + "mila") + i999(n % 1000)] = v
            val h = n % 1000 / 100; val r = n % 100
            val p = (if (k > 0) e[k] + "thousand" else "") + (if (h > 0) e[h] + "hundred" else "")
            en[p + e99(r)] = v
            if (p.isNotEmpty() && r > 0) en[p + "and" + e99(r)] = v
        }
        it["un"] = 1.0; it["una"] = 1.0; it["zero"] = 0.0; it["mezzo"] = .5; it["mezza"] = .5
        en["half"] = .5; en["zero"] = 0.0; en["an"] = 1.0; en["a"] = 1.0
    }
    private val LAST = Regex("^([a-z]+)([.,;:!?]*)$"); private val WORD = Regex("^[a-z-]+$"); private val ART = setOf("un", "una", "a", "an")
    private val AND_HALF = Regex("(\\d+) (?:e|and) (?:a )?0\\.5\\b")

    fun str(x: Double): String = if (x == Math.floor(x)) x.toLong().toString() else x.toString()

    fun digits(s: String, lang: String): String {
        val w = s.split(' '); val o = ArrayList<String>(); val dict = if (lang == "it") it else en
        var i = 0
        while (i < w.size) {
            var hit = false
            for (n in minOf(7, w.size - i) downTo 1) {
                val raw = w.subList(i, i + n)
                val last = LAST.find(raw[n - 1]) ?: continue
                if (raw.subList(0, n - 1).any { !WORD.matches(it) }) continue
                if (n > 1 && raw[0] in ART) continue
                val key = (raw.subList(0, n - 1).joinToString("") + last.groupValues[1]).replace("-", "")
                val v = dict[key] ?: continue
                o.add(str(v) + last.groupValues[2]); i += n; hit = true; break
            }
            if (!hit) o.add(w[i++])
        }
        return AND_HALF.replace(o.joinToString(" ")) { m -> str(m.groupValues[1].toDouble() + .5) }
    }
}
