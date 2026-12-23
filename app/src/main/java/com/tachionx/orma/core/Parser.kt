package com.tachionx.orma.core

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * What a sentence said. Until the store gives them a real date, the items' [Entry.t] is the minute of the day plus one,
 * or 0 if no time was said; for activities [Entry.minutes] is the duration.
 */
class Parsed(
    val items: List<Entry>, val unknown: List<String>, val dayOffset: Int,
    val start: List<String> = emptyList(), val stop: List<String>? = null,       // stop: an empty list means everything
    val startSport: String? = null, val stopSport: Boolean = false, val newTask: NewTask? = null, val at: Int = -1,   // at: minute the timer started or stopped, if said
)

/** Understands one spoken or typed sentence, offline. Behaviour is pinned by golden.tsv. */
class Parser(private val foods: FoodBook) {

    fun parse(text: String, lang: String, today: LocalDate, kg: Double, learned: Map<String, String> = emptyMap(), tasks: TaskNames = NO_TASKS, nowMin: Int = 720): Parsed {
        var s = Txt.norm(text)
        s = VIRG.replace(s, "$1,$2")
        s = FIRST.replace(TimeTalk.early(s), "1 ")
        s = HALF_H.replace(s, "30 min"); s = ONE_H.replace(s, "1 ora")
        s = H_HALF.replace(s, "$1 e 30 min"); s = H_QUART.replace(s, "$1 e 15 min")
        s = A_HUND.replace(s, "one $1")
        s = Numbers.digits(s, lang); s = POINT.replace(s, "$1,$2")
        s = UNIT_HALF.replace(s) { m -> Numbers.str(m.groupValues[1].toDouble() + .5) + " " + m.groupValues[2] }
        s = TimeTalk.tidy(s); val whole = s
        val (rest, off) = whenDay(s, today, lang); s = rest; val now = if (off == 0) nowMin else -1
        command(s, text, tasks, off, whole, now)?.let { return it }

        val res = ArrayList<Entry>(); val unk = ArrayList<String>()
        val cut = cuts(s, tasks, whole, now)
        val waiting = ArrayList<String>(); var fresh: NewTask? = null
        val clauses = ArrayList<Pair<String?, String>>()
        if (cut.isEmpty() || cut[0].first > 0) {
            val h = s.substring(0, if (cut.isEmpty()) s.length else cut[0].first)
            if (GLUE.replace(h, "").isNotBlank()) clauses.add(null to h)
        }
        cut.forEachIndexed { i, c -> clauses.add(c.second to s.substring(c.first, cut.getOrNull(i + 1)?.first ?: s.length)) }

        for ((k0, c0) in clauses) {
            var kind = k0; val c = TAIL.replace(c0, "").trim(); if (c.isEmpty()) continue
            val cur = HASCUR.containsMatchIn(c)
            if (!cur && kind != "food" && kind != "out" && kind != "inn") {
                val (ids, left) = tasks.find(c); val tm = TimeTalk.find(c, whole, now)
                if (tm != null && (ids.isNotEmpty() || waiting.isNotEmpty())) {
                    (waiting + ids).distinct().forEach { res.add(Entry(kind = Entry.TIME, cat = it, t = tm.start + 1L, minutes = tm.minutes)) }; waiting.clear()
                    res.addAll(move(c, kg, whole, now)); continue      // an activity that is also a sport burns calories too
                }
                if (ids.isNotEmpty() && ONLY_GLUE.matches(left) && eat(c, lang).first.isEmpty()) { waiting.addAll(ids); continue }
            }
            val g = WEIGH.find(c)
            if (g != null && !cur) { val x = Txt.num(g.groupValues[1]); if (x > 25 && x < 300) { res.add(Entry(kind = Entry.WEIGHT, kg = x)); continue } }
            if (kind == "out" || kind == "inn") {
                val r = money(c, if (kind == "inn") 1 else -1, learned); if (r.isNotEmpty()) { res.addAll(r); continue }; kind = null
            }
            if (kind == "move" || kind == null) {
                val r = move(c, kg, whole, now)
                if (r.isNotEmpty() && !cur) {
                    res.addAll(r)
                    if (kind == null) res.addAll(eat(KM_ONLY.replace(DUR.replaceFirst(c, " "), " "), lang).first)
                    continue
                }
                val span = if (!cur && fresh == null) TimeTalk.find(c, whole, now) else null
                if (span != null && span.start >= 0) { fresh = NewTask(nameOf(span.text, text), span.start, span.minutes, false); continue }
                kind = null
            }
            if (cur) money(c, -1, learned).forEach { res.add(if (kind == "food" && it.cat in setOf("altro", "alimentari")) it.copy(cat = "bar") else it) }
            if (!cur || kind == "food") {
                var t = c; var at = 0L
                if (kind == "food") {
                    t = PRICE.replace(t, " ")
                    TimeTalk.clock(t, whole, now)?.let { (m, x) -> at = m + 1L; t = x }
                    for ((_, re) in ACT_IN_FOOD) { val r = re.find(t); if (r != null) { res.addAll(move(r.value, kg, whole, now)); t = t.replaceFirst(r.value, " ") } }
                }
                val (items, u) = eat(t, lang)
                if (items.isNotEmpty()) { res.addAll(items.map { it.copy(t = at) }); unk.addAll(u) }
                else if (!cur) {
                    val r = if (kind != "food" && c.any { it.isDigit() }) money(c, -1, learned).filter { it.cat != "altro" } else emptyList()
                    val tm = if (r.isEmpty() && kind != "food" && fresh == null) TimeTalk.find(c, whole, now) else null
                    if (r.isNotEmpty()) res.addAll(r) else if (tm != null) fresh = NewTask(nameOf(tm.text, text), tm.start, tm.minutes, false) else unk.addAll(u.ifEmpty { listOf(c) })
                }
            }
        }
        // give descriptions back their accents
        val orig = HashMap<String, String>(); text.split(WORDS).forEach { orig.putIfAbsent(Txt.norm(it), it.lowercase()) }
        val out = res.map { e -> if (e.kind != Entry.MONEY) e else e.copy(note = Txt.cap(e.note.removePrefixRe(ONE).split(' ').joinToString(" ") { w -> orig[Txt.norm(w)] ?: w })) }
        // a short form of an activity that exists is that activity, not a new one
        var made = fresh; val short = made?.let { tasks.loose(it.name) }
        val all = if (made != null && short != null) { val f = made; made = null; out + Entry(kind = Entry.TIME, cat = short, t = f.start + 1L, minutes = f.minutes) } else out
        // an activity said alone starts its timer
        return Parsed(all, unk.distinct(), off, start = if (off == 0) waiting.distinct() else emptyList(), newTask = made)
    }

    /** Where each part of the sentence begins: at its verb, or at an activity that has a time of its own. */
    private fun cuts(s: String, tasks: TaskNames, whole: String, now: Int): List<Pair<Int, String>> {
        val v = VERBS.findAll(s).map { (it.range.first + it.groupValues[1].length) to KIND.getValue(it.groupValues[2]) }.toList()
        val any = tasks.any ?: return v
        val lead = Regex("^(?:(?:ho |i )?(?:fatto |did )?)?(?:${TimeTalk.DUR.pattern} ?(?:di |of |al |alla |a |on )?)?(?:${any.pattern})")
        val t = SEP.findAll(s).map { it.range.last + 1 }.plus(0).filter { p -> p < s.length && lead.containsMatchIn(s.substring(p)) }.distinct().sorted().toList()
        val at = v.map { it.first }.toSet(); val own = t.filter { p -> p !in at && TimeTalk.find(s.substring(p, (t + v.map { it.first }).filter { it > p }.minOrNull() ?: s.length), whole, now) != null }
        return (v + own.map { it to "time" }).sortedBy { it.first }
    }

    /** "inizio studio", "finisco studio", "ferma tutto", "inizio lavoro in clean room". */
    private fun command(s: String, text: String, tasks: TaskNames, off: Int, whole: String, now: Int): Parsed? {
        if (off != 0 || HASCUR.containsMatchIn(s) || TimeTalk.find(s, whole, now) != null) return null
        fun more(left: String) = left.split(NOTWORD_SP).any { it.isNotEmpty() && it !in NAME_SKIP && it !in FILLER }      // words that say something
        fun sport(x: String) = Body.acts.firstOrNull { a -> a.re.find(x)?.let { m -> !more(x.removeRange(m.range)) } == true }
        STOP.find(s)?.let { m ->
            val q = m.groupValues[1].trim(); val ck = TimeTalk.clock(q, whole, now); val x = ck?.second ?: q; val at = ck?.first ?: -1; val ids = tasks.find(x).first
            if (ids.isNotEmpty()) return Parsed(emptyList(), emptyList(), 0, stop = ids, at = at)
            if (ALL.matches(x)) return Parsed(emptyList(), emptyList(), 0, stop = emptyList())
            tasks.loose(x)?.let { return Parsed(emptyList(), emptyList(), 0, stop = listOf(it), at = at) }
            return if (sport(x) != null) Parsed(emptyList(), emptyList(), 0, stopSport = true) else null
        }
        START.find(s)?.let { m ->
            val q = m.groupValues[1].trim(); val ck = TimeTalk.clock(q, whole, now); val x = ck?.second ?: q; val at = ck?.first ?: -1; if (x.isEmpty() || x[0].isDigit()) return null
            val (ids, left) = tasks.find(x)
            // "inizio lavoro in clean room" is not "Lavoro": what is left over makes it another activity
            if (ids.isNotEmpty() && !more(left)) return Parsed(emptyList(), emptyList(), 0, start = ids, at = at)
            tasks.loose(x)?.let { return Parsed(emptyList(), emptyList(), 0, start = listOf(it), at = at) }
            if (ids.isEmpty()) sport(x)?.let { return Parsed(emptyList(), emptyList(), 0, startSport = it.id) }
            return Parsed(emptyList(), emptyList(), 0, newTask = NewTask(nameOf(x, text), at, 0, true))
        }
        return null
    }

    /** A readable name from what is left of the sentence, with its accents and capitals. Little words stay inside it. */
    private fun nameOf(s: String, text: String): String {
        val orig = HashMap<String, String>(); text.split(WORDS).forEach { orig.putIfAbsent(Txt.norm(it), it) }
        val w = s.split(' ').map { x -> x.trim { !it.isLetterOrDigit() } }.filter { it.isNotEmpty() }.dropWhile { it in NAME_SKIP }.dropLastWhile { it in NAME_SKIP }
        if (w.size == 1) SPOKEN[w[0]]?.let { return it }
        return Txt.cap(w.joinToString(" ") { orig[it] ?: it }).take(40)
    }

    private fun String.removePrefixRe(r: Regex) = r.replaceFirst(this, "")

    /* ---- date ---- */
    private fun whenDay(s0: String, today: LocalDate, lang: String): Pair<String, Int> {
        var s = s0; var d = 0; val ago = AGO.find(s)
        if (BEFORE.containsMatchIn(s)) { d = -2; s = BEFORE.replaceFirst(s, " ") }
        else if (ago != null) { d = -(ago.groupValues[1].toIntOrNull() ?: 0).coerceAtMost(3660); s = s.replaceFirst(ago.value, " ") }
        else if (YEST.containsMatchIn(s)) { d = -1; s = YEST.replaceFirst(s, " ") }
        else if (dated(s, today)?.also { (x, n) -> s = x; d = n } != null) { DOW.getValue(lang).forEach { s = it.replaceFirst(s, " ") } }
        else {
            val i = DOW.getValue(lang).indexOfFirst { it.containsMatchIn(s) }
            if (i >= 0) { val back = (today.dayOfWeek.value % 7 - i + 7) % 7; d = -(if (back == 0) 7 else back); s = DOW.getValue(lang)[i].replaceFirst(s, " ") }
        }
        s = TODAY.replaceFirst(s, " ")
        return SP.replace(s, " ").trim() to d
    }

    /** "il 15 dicembre", "15/12/2026", "December 15", "il 15 dalle 9". Without a year, the last one gone by. */
    private fun dated(s: String, today: LocalDate): Pair<String, Int>? {
        fun out(m: MatchResult, day: Int, month: Int, year: Int?): Pair<String, Int>? {
            val y = year?.let { if (it < 100) 2000 + it else it }
            val x = runCatching { LocalDate.of(y ?: today.year, month, day) }.getOrNull()?.let { if (y == null && it.isAfter(today)) runCatching { it.minusYears(1) }.getOrNull() else it } ?: return null
            val n = java.time.temporal.ChronoUnit.DAYS.between(today, x).toInt(); return if (n in -36500..0) s.replaceRange(m.range, " ") to n else null
        }
        DAY_MONTH.find(s)?.let { m -> return out(m, m.groupValues[1].toInt(), MONTHS.indexOfFirst { m.groupValues[2].startsWith(it) } % 12 + 1, m.groupValues[3].toIntOrNull()) }
        MONTH_DAY.find(s)?.let { m -> return out(m, m.groupValues[2].toInt(), MONTHS.indexOfFirst { m.groupValues[1].startsWith(it) } % 12 + 1, m.groupValues[3].toIntOrNull()) }
        SLASH.find(s)?.let { m -> return out(m, m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toIntOrNull()) }
        THE_DAY.find(s)?.let { m -> val n = m.groupValues[1].toInt(); if (n !in 1..31) return null; var x = today; repeat(62) { if (x.dayOfMonth == n) return out(m, n, x.monthValue, x.year); x = x.minusDays(1) } }
        return null
    }

    /* ---- money ---- */
    private class Amt(val i: Int, val end: Int, val cur: Boolean, val v: Double, val next: String)
    private fun tidy(s: String) = SP.replace(NOTWORD.replace(CLEAN.replace(s, " "), " "), " ").trim()
    private fun money(s: String, sign: Int, learned: Map<String, String>): List<Entry> {
        val all = ArrayList<Amt>(); var pos = 0
        while (pos <= s.length) {
            val m = AMT.find(s, pos) ?: break
            var end = m.range.last + 1; val rest = s.substring(end); pos = max(end, pos + 1)
            val cur = m.groupValues[1].isNotEmpty() || m.groupValues[3].isNotEmpty()
            if (!cur && NOTMONEY.containsMatchIn(rest)) continue
            val c = m.groupValues[4]; var cents = 0.0
            if (c.isNotEmpty()) { if (cur) cents = c.toDouble() / (if (c.length == 1) 10 else 100) else { end = m.range.first + m.value.lastIndexOf(c); pos = end } }
            all.add(Amt(m.range.first, end, cur, Txt.num(m.groupValues[2]) + cents, rest))
        }
        var l: List<Amt> = if (all.any { it.cur }) all.filter { it.cur || FOLLOW.containsMatchIn(it.next) } else all
        l = l.filter { it.v > 0 && it.v < 1e8 }; if (l.isEmpty()) return emptyList()
        val before = tidy(s.substring(0, l[0].i))
        val pre = before.length > 1 && (l.size > 1 || tidy(s.substring(l[0].end)).isEmpty())
        return l.mapIndexed { i, x ->
            val d = tidy(if (l.size == 1) before + " " + tidy(s.substring(x.end))
                else if (pre) s.substring(if (i > 0) l[i - 1].end else 0, x.i) else s.substring(x.end, l.getOrNull(i + 1)?.i ?: s.length))
            Entry(kind = Entry.MONEY, amount = Math.round(x.v * 100) * sign, cat = if (sign > 0) Cats.INCOME else Cats.of(d, learned, foods), note = Txt.cap(d))
        }
    }

    /* ---- movement ---- */
    private fun move(s: String, kg: Double, whole: String, now: Int): List<Entry> {
        val o = ArrayList<Entry>(); val st = STEPS.find(s)
        if (st != null) o.add(Entry(kind = Entry.STEPS, steps = NODIGIT.replace(st.groupValues[1], "").toIntOrNull()?.coerceAtMost(200000) ?: 0))
        val a = Body.acts.mapNotNull { x -> x.re.find(s)?.let { it.range.first to x } }.minByOrNull { it.first }?.second ?: return o
        val d = DUR.find(s); val km = KM.find(s)?.let { Txt.num(it.groupValues[1]) } ?: 0.0
        var mn = d?.let { if (it.groupValues[3].isNotEmpty()) it.groupValues[3].toDouble() else Txt.num(it.groupValues[1]) * 60 + (it.groupValues[2].toDoubleOrNull() ?: 0.0) } ?: 0.0
        val clock = TimeTalk.find(s, whole, now)?.takeIf { it.start >= 0 }; if (mn == 0.0 && clock != null) mn = clock.minutes.toDouble()
        if (mn == 0.0 && km == 0.0) return o
        if (mn == 0.0) mn = round(km / (Body.usual[a.id] ?: 6.0) * 60)
        mn = mn.coerceAtMost(1440.0)
        if (mn > 0) o.add(Entry(kind = Entry.SPORT, t = if (clock != null) clock.start + 1L else 0L, act = a.id, minutes = Math.round(mn).toInt(), km = km, kcal = Math.round(Body.sport(a.id, mn, km, kg)).toInt()))
        return o
    }

    /* ---- food ---- */
    private fun gramsOf(u: String, f: Food): Double {
        u.toDoubleOrNull()?.let { return it }; val k = f.key
        return when (u) {
            "glass" -> if (LONG_DRINK.containsMatchIn(f.it.joinToString(" ") + " ")) 200.0 else if (f.portion < 60) f.portion else min(f.portion, 200.0)
            "slice" -> if (k == "pizza") 100.0 else if (k.startsWith("pane") && k != "panettone") 30.0 else if (f.piece < f.portion) f.piece else if (f.portion >= 200) 120.0 else f.portion
            "bottle" -> if (k == "birra") 330.0 else if (k == "vino" || k == "vino bianco") 750.0 else 500.0
            "u" -> f.piece
            else -> f.portion
        }
    }

    fun eat(t: String, lang: String): Pair<List<Entry>, List<String>> {
        val w = SP.split(PUNCT.replace(GLUED.replace(Txt.norm(t), "$1 $2"), " $1 ")).filter { it.isNotEmpty() }
        val out = ArrayList<Entry>(); val unk = ArrayList<String>(); val other = if (lang == "it") "en" else "it"
        var n: Double? = null; var u: String? = null; var m = 1.0; var half = false; var dish = false; var skip = false; var box = false
        var i = 0
        while (i < w.size) {
            val x = w[i]
            if (x == "," || x == ";" || x == ".") { if (x != ",") { dish = false; box = false }; n = null; u = null; m = 1.0; half = false; skip = false; i++; continue }
            if (x == "senza" || x == "without" || x == "no") { skip = true; i++; continue }
            if (NUMBER.matches(x)) { n = Txt.num(x); u = null; i++; continue }
            var f: Food? = null; var len = 0
            for (c in min(6, w.size - i) downTo 1) {
                val key = w.subList(i, i + c).joinToString(" ")
                f = foods.exact(key, lang) ?: (if (c > 1 || x.length > 3) foods.find(key, lang) else null)
                    ?: (if (x !in FILL && x.length > 3) foods.exact(key, other) else null)
                if (f != null) { len = c; break }
            }
            if (f == null) {
                val un = UNITS[x]
                if (un != null && !(x == "l" && n == null)) { u = un; if (n == null) n = 1.0; i++; continue }
                if (x == "paio" || x == "couple") { n = 2.0; i++; continue }
                if (x == "po" || x == "bit") { half = true; n = null; i++; continue }
                val z = SIZES[x]
                if (z != null) {
                    val nx = w.getOrNull(i + 1) ?: ""
                    if (out.isNotEmpty() && n == null && u == null && nx != "di" && nx != "of" && foods.find(nx, lang) == null) { val e = out.removeAt(out.size - 1); out.add(e.copy(grams = Math.round(e.grams * z).toDouble())) } else m *= z
                    i++; continue
                }
                if (box && x in WITH) { dish = true; i++; continue }
                if (x !in FILL && !x[0].isDigit()) unk.add(x)
                i++; continue
            }
            i += len
            if (skip) { skip = false; n = null; u = null; continue }
            val cont = f.key in BOXES
            if (cont) { box = true; dish = false } else if (!dish) box = false
            val g = if (u != null) (n ?: 1.0) * gramsOf(u, f) else if (n != null) n * f.piece else if (half) f.portion * .5 else if (dish) f.inDish else f.portion
            out.add(Entry(kind = Entry.FOOD, food = f.key, grams = Math.round(g * m).coerceIn(1, 20000).toDouble()))
            n = null; u = null; m = 1.0; half = false
        }
        return out to unk
    }

    companion object {
        private val NO_TASKS = TaskNames(emptyList())
        private val SEP = Regex("[,;.]\\s*|\\b(?:e|ed|and|poi|then)\\s+"); private val ONLY_GLUE = Regex("(?:(?:ho|fatto|e|ed|and|i|did|di|a|al|alla|il|la|lo|l|un|una|1|su|the|of|on|in)?[\\s,.]*)*")
        private const val LINK = "(?:(?:a|ad|al|alla|con|il|la|lo|l|le|i|the|timer|cronometro|il timer|attivita|activity|di|del|della|per|for|to|on)\\s+)*"
        private val START = Regex("^(?:ho |sto |i )?(?:inizia|iniziato|cominciato|iniziamo|inizio|iniziando|avvia|avvio|comincia|comincio|riprendi|riprendo|parti|fai partire|start|started|starting|begin|resume)\\s+$LINK(.+)$"); private val STOP = Regex("^(?:ho |i )?(?:ferma|fermo|fermati|finito|finisco|finisci|fine|terminato|termino|termina|smetto|smetti|smesso|concludo|concludi|stop|stoppa|chiudi|chiudo|interrompi|interrompo|end|ended|finish|finished|stopped|done)(?:\\s+$LINK(.*))?$")
        private val NOTWORD_SP = Regex("[^a-z0-9]+"); private val FILLER = "adesso ora subito now please grazie favore qui con with".split(' ').toSet()
        private val ALL = Regex("(?:tutto|tutti|tutte|all|everything|timer|cronometro|attivita)?")
        private val NAME_SKIP = "ho fatto e ed and i di a al alla il la lo l le un una 1 su the of on in per for ho sono stato stata did was iniziato finito attivita activity timer dalle alle".split(' ').toSet()
        private val SPOKEN = mapOf("lavorato" to "Lavoro", "studiato" to "Studio", "letto" to "Lettura", "cucinato" to "Cucina", "pulito" to "Pulizie", "guidato" to "Guida", "suonato" to "Musica", "dormito" to "Sonno", "worked" to "Work", "studied" to "Study", "read" to "Reading", "cooked" to "Cooking", "cleaned" to "Cleaning", "drove" to "Driving", "slept" to "Sleep")
        private val MONTHS = listOf("gen", "feb", "mar", "apr", "mag", "giu", "lug", "ago", "set", "ott", "nov", "dic", "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        private const val MN = "(gen(?:naio)?|feb(?:braio)?|mar(?:zo)?|apr(?:ile)?|mag(?:gio)?|giu(?:gno)?|lug(?:lio)?|ago(?:sto)?|set(?:tembre)?|ott(?:obre)?|nov(?:embre)?|dic(?:embre)?|january|february|march|april|may|june|july|august|september|october|november|december|jan|jun|jul|aug|sep|oct|dec)"
        private val FIRST = Regex("\\bprimo (?=$MN\\b)")
        private val DAY_MONTH = Regex("\\b(?:il |l |del |on |the )?(\\d{1,2})(?:st|nd|rd|th)? (?:of |di )?$MN\\b(?: (?:del )?(\\d{4}))?"); private val MONTH_DAY = Regex("\\b(?:on )?$MN (?:the )?(\\d{1,2})(?:st|nd|rd|th)?\\b(?:,? (\\d{4}))?")
        private val SLASH = Regex("\\b(?:il |on )?(?!(?:1/[2-4]|[23]/[34])\\b)(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}|\\d{2}))?\\b"); private val THE_DAY = Regex("\\b(?:il|on the) (\\d{1,2})(?:st|nd|rd|th)?(?= *(?:$|,|ho\\b|i\\b|dalle\\b|dall\\b|from\\b))")
        private const val CUR = "(?:€|euros?|eur|\\$|dollars?|dollari|£|pounds?|sterline|chf|franchi)"
        private const val NM = "(\\d{1,3}(?:\\.\\d{3})+(?:,\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)"
        private const val PRICE_SRC = "(?:$NM\\s*$CUR|(?:€|\\$|£)\\s*$NM)"
        private val HASCUR = Regex(PRICE_SRC); private val PRICE = Regex("(?:a|per|for)?\\s*$PRICE_SRC")
        private val AMT = Regex("(?:(€|\\$|£)\\s*)?$NM(?!\\d)\\s*($CUR)?(?:\\s*(?:e|and)\\s*(\\d{1,2})(?![\\d.,])(?!\\s*$CUR)(?:\\s*(?:centesimi|cents?))?)?")
        private val NOTMONEY = Regex("^\\s*(?:(?:kg|g|gr|grammi|chili|chilo|etti|etto|litri|litro|l|ml|km|minuti|min|ore|ora|persone|volte|passi|people|times|hours?|minutes?|giorni|days|steps)\\b|%)")
        private val FOLLOW = Regex("^\\s*(?:di|al|alla|allo|per|in|dal|dalla|for|on|at|of)\\b")
        private val CLEAN = Regex("\\b(?:ho|abbiamo|speso|spesi|pagato|comprato|acquistato|fatto|i|we|spent|paid|bought|of|di|del|della|dei|delle|dello|d|al|alla|allo|ai|in|per|il|la|lo|le|gli|un|una|the|for|at|on|a|an|some|e|ed|and|con|with|da|from|dal|dalla|nel|nella|got|my|mio|mia|ricevuto|incassato|guadagnato|received|earned|poi|then|circa|about|mangiato|bevuto|preso|ate|had|drank)\\b")
        private val NOTWORD = Regex("[^a-z0-9% ]+"); private val SP = Regex("\\s+"); private val ONE = Regex("^1 "); private val WORDS = Regex("[\\s,;.:!?’']+")
        private val NODIGIT = Regex("\\D")
        private val VIRG = Regex("\\b(\\d+) virgola (\\d+)\\b"); private val POINT = Regex("\\b(\\d+) (?:virgola|point) (\\d+)\\b")
        private val HALF_H = Regex("\\bmezz ora\\b|\\bhalf an hour\\b"); private val ONE_H = Regex("\\bun ora\\b|\\ban hour\\b")
        private val H_HALF = Regex("\\b(ora|ore|hours?) (?:e|and) (?:mezza|mezzo|a half)\\b"); private val H_QUART = Regex("\\b(ora|ore) e un quarto\\b")
        private val A_HUND = Regex("\\ba (hundred|thousand)\\b")
        private val UNIT_HALF = Regex("\\b(\\d+) (etto|chilo|litro|kg|kilo|litre|liter) (?:e|and) (?:a )?(?:0\\.5|half)\\b")
        private val VERB_LIST = mapOf(
            "out" to "ho speso|abbiamo speso|speso|spesi|spesa di|ho pagato|pagato|ho comprato|comprato|acquistato|i spent|spent|i paid|paid|i bought|bought",
            "inn" to "incassato|guadagnato|ricevuto|entrata|entrate|stipendio|rimborso|bonifico da|earned|received|salary|income|refund|got paid",
            "food" to "mangiato|bevuto|ate|eaten|drank|drunk|had", "move" to "fatto|corso|camminato|passeggiato|nuotato|pedalato|sciato|ran|walked|swam|cycled|hiked|did")
        private val KIND = VERB_LIST.flatMap { (k, v) -> v.split('|').map { it to k } }.toMap()
        private val VERBS = Regex("(^|[,;.]\\s*|\\b(?:e|ed|ho|abbiamo|poi|and|then|i|sono|also|anche)\\s+)(" + KIND.keys.sortedByDescending { it.length }.joinToString("|") + ")\\b")
        private val GLUE = Regex("\\b(?:ho|i|e|and|sono|abbiamo|poi|then)\\b"); private val TAIL = Regex("[\\s,;]+(?:e|ed|and|poi|then|ho|i|sono)?\\s*$")
        private val WEIGH = Regex("\\b(?:peso|pesavo|weigh|weight|weighed)\\s*(?:e|is|di|of|:)?\\s*(\\d+(?:[.,]\\d+)?)\\s*(?:kg|chili)?")
        private val DUR = Regex("(?:(\\d+(?:[.,]\\d+)?)\\s*(?:ore|ora|h|hours?|hrs?)\\b(?:\\s*(?:e|and)\\s*(\\d+)\\s*(?:minuti|min|minutes?)?)?)|(?:(\\d+)\\s*(?:minuti|minuto|min|minutes?|mins)\\b)")
        private val STEPS = Regex("(\\d{1,3}(?:[.,]\\d{3})+|\\d+)\\s*(?:passi|steps)\\b")
        private val KM = Regex("(\\d+(?:[.,]\\d+)?)\\s*(?:km|chilometri|kilometers|kilometres|k)\\b"); private val KM_ONLY = Regex("\\d+(?:[.,]\\d+)?\\s*km\\b")
        private val ACT_IN_FOOD = Body.acts.map { it.id to Regex("(?:e |and )?\\d+(?:[.,]\\d+)?\\s*(?:minuti|min|ore|ora|km|hours?|minutes?)\\s*(?:di |of |in )?" + it.re.pattern) }
        private val BEFORE = Regex("\\b(?:l altro ieri|altro ieri|avantieri|(?:the )?day before yesterday)\\b"); private val AGO = Regex("\\b(\\d+) (?:giorni fa|days ago)\\b")
        private val YEST = Regex("\\b(?:ieri|yesterday)(?: sera| mattina| evening| morning)?\\b"); private val TODAY = Regex("\\b(?:oggi|today|stamattina|stasera|this morning|this evening|tonight)\\b")
        private val DOW = mapOf("it" to listOf("domenica", "lunedi", "martedi", "mercoledi", "giovedi", "venerdi", "sabato"), "en" to listOf("sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday"))
            .mapValues { (_, v) -> v.map { Regex("\\b(?:on |last )?$it(?: scorso| scorsa)?\\b") } }
        private val GLUED = Regex("(\\d)(g|gr|ml|cl|kg|l)\\b"); private val PUNCT = Regex("([,;.])(?!\\d)"); private val NUMBER = Regex("^\\d+(?:[.,]\\d+)?$")
        private val LONG_DRINK = Regex("acqua|latte|succo|bibita|coca|te ")
        private val WITH = "con al allo alla all ai agli alle with".split(' ').toSet()
        private val BOXES = setOf("pane", "pane integrale", "piadina", "pasta", "riso", "insalata", "pizza", "pancarre", "farro", "quinoa", "couscous", "cracker", "yogurt", "yogurt greco", "focaccia", "insalata mista", "pasta integrale", "riso venere", "bulgur", "grano saraceno", "pane di segale", "bagel", "gallette", "crepe")
        private val FILL = "di d del della dello dei degli delle il lo la i gli le e ed con al allo alla all ai agli alle in un po ho hai abbiamo mangiato bevuto preso fatto of the some and with i ate had drank drunk eaten my for at to per a colazione pranzo cena merenda spuntino breakfast lunch dinner snack oggi ieri stamattina stasera today yesterday this morning evening then poi anche also bit circa about da nel nella mio mia bel bella buon buona fresco fresca fresh si mi sono ho l su qualche alcune alcuni more".split(' ').toSet()
        private val SIZES = mapOf("grande" to 1.4, "grandi" to 1.4, "large" to 1.4, "big" to 1.4, "abbondante" to 1.5, "piccolo" to .65, "piccola" to .65, "piccoli" to .65, "piccole" to .65, "small" to .65, "doppio" to 2.0, "doppia" to 2.0, "double" to 2.0)
        private val UNITS = HashMap<String, String>().apply {
            fun unit(v: String, k: String) = k.split(' ').forEach { this[it] = v }
            unit("1", "g gr grammi grammo grams gram ml pizzico pinch"); unit("100", "hg etto etti"); unit("1000", "kg chilo chili l litro litri liter litre"); unit("10", "cl")
            unit("glass", "bicchiere bicchieri calice calici glass glasses"); unit("240", "tazza tazze cup cups"); unit("30", "tazzina tazzine manciata manciate handful")
            unit("12", "cucchiaio cucchiai tablespoon tablespoons"); unit("5", "cucchiaino cucchiaini teaspoon teaspoons filo drizzle"); unit("slice", "fetta fette slice slices trancio")
            unit("p", "piatto piatti porzione porzioni plate plates portion serving servings bowl ciotola ciotole"); unit("u", "pezzo pezzi piece pieces")
            unit("330", "lattina lattine can cans"); unit("bottle", "bottiglia bottiglie bottle bottles"); unit("125", "vasetto vasetti pot"); unit("50", "pallina palline scoop scoops gusti")
            unit("8", "quadratino quadratini square squares"); unit("28", "oncia oz ounces")
        }
    }
}
