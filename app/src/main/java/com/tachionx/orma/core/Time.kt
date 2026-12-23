package com.tachionx.orma.core

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

/** Something the user keeps time of. */
data class Task(val id: String, val name: String, val color: Int = 0, val sort: Int = 0, val hidden: Boolean = false)

/** An activity that was named but does not exist yet. [start] is minutes from midnight, or -1; [run] starts it now. */
class NewTask(val name: String, val start: Int, val minutes: Int, val run: Boolean)

/** Time totals. Activities may overlap: [sum] adds them up, [union] is the time that really went by. */
object TimeStats {
    class Span(val task: String, val a: Long, val b: Long)
    fun spans(l: List<Entry>, now: Long) = l.filter { it.kind == Entry.TIME }.map { Span(it.cat, it.t, if (it.end == 0L) max(now, it.t) else it.end) }
    fun sum(l: List<Span>, a: Long, b: Long): Long { var s = 0L; for (x in l) { val d = min(x.b, b) - max(x.a, a); if (d > 0) s += d }; return s }
    fun union(l: List<Span>, a: Long, b: Long): Long {
        var s = 0L; var end = a
        for (x in l.filter { it.b > a && it.a < b }.sortedBy { it.a }) { val from = max(x.a, end); val to = min(x.b, b); if (to > from) { s += to - from; end = to } }
        return s
    }
    fun at(d: LocalDate, z: ZoneId) = d.atStartOfDay(z).toInstant().toEpochMilli()
}

/** Clock times and durations inside a sentence whose numbers are already digits. */
object TimeTalk {
    /** [start] minutes from midnight or -1; [text] is what is left once the time words are taken out. */
    class Found(val start: Int, val minutes: Int, val text: String)
    private const val CLOCK = "(?:ore )?(\\d{1,2})\\b(?:[:.,](\\d{2})\\b|[.](5)\\b| (?:e|and) (\\d{1,2})\\b(?! ?(?:min|ore|ora|h\\b|hour))| (e|and|meno) 1 quarto\\b)?(?: ?(am|pm|a m|p m|di mattina|del mattino|in the morning|di sera|in the evening|di pomeriggio|del pomeriggio|in the afternoon|di notte|at night)\\b)?"
    private const val FROM = "(?:dalle|dall|dal|da|from|between|tra|fra|since|iniziat[oa] (?:alle|all|a)|cominciat[oa] (?:alle|all|a)|iniziando (?:alle|all)|started at|starting at|alle|all|at|verso)"
    private const val TO = "(?:(?:e|and|ed) )?(?:fino (?:alle|all|a)|alle|all|al|a|to|until|till|finit[oa] (?:alle|all|a)|terminat[oa] (?:alle|all|a)|finished at|ended at)"
    private val RANGE = Regex("\\b$FROM (?:le |l )?$CLOCK ?,? ?\\b$TO (?:le |l )?$CLOCK")
    private val BETWEEN = Regex("\\b(?:tra|fra|between) (?:le |l )?$CLOCK (?:e|and) (?:le |l )?$CLOCK")
    private val START = Regex("\\b$FROM (?:le |l )?$CLOCK")
    private val END = Regex("\\b(?:fino (?:alle|all|a)|until|till|finit[oa] (?:alle|all|a)|terminat[oa] (?:alle|all|a)|finished at|ended at) (?:le |l )?$CLOCK")
    val DUR = Regex("\\b(?:per |for |x )?(?:(\\d+(?:[.,]\\d+)?) ?(?:ore|ora|h|hours?|hrs?)\\b(?: ?(?:e|and)? ?(\\d+) ?(?:minuti|minuto|min|minutes?|mins|m)\\b)?|(\\d+) ?(?:minuti|minuto|min|minutes?|mins)\\b)")
    private val PM = Regex("\\b(?:sera|stasera|pomeriggio|evening|afternoon|tonight)\\b"); private val AM = Regex("\\b(?:mattin[ao]|stamattina|stamani|morning)\\b")
    private val SP = Regex("\\s+")

    /** Rewrites the ways people say times into one form. */
    fun tidy(s0: String): String { var s = s0
        for ((r, w) in FIX) s = r.replace(s, w); return s }
    private val FIX = listOf(
        Regex("\\bmezzogiorno\\b|\\bnoon\\b") to "12", Regex("\\bmezzanotte\\b|\\bmidnight\\b") to "24", Regex(" ?\\bo clock\\b") to "", Regex("(\\d) ?h ?(\\d{2})\\b") to "$1 ore e $2 min", Regex("(\\d)(am|pm)\\b") to "$1 $2",
        Regex("\\b0\\.5 past (\\d+)") to "$1.5", Regex("\\b(?:1 )?quarter past (\\d+)") to "$1 e 1 quarto", Regex("\\b(?:1 )?quarter to (\\d+)") to "$1 meno 1 quarto", Regex("\\ba al(le|l)\\b") to "al$1")
    /** Before numbers become digits. */
    fun early(s: String) = QUARTERS.fold(s) { x, (r, w) -> r.replace(x, w) }
    private val QUARTERS = listOf(Regex("\\btre quarti d ora\\b|\\bthree quarters of an hour\\b") to "45 min", Regex("\\bun quarto d ora\\b|\\ba quarter of an hour\\b") to "15 min")

    private class Clk(val m: Int, val half: Int, val said: Boolean)   // half: 0 unknown, 1 morning, 2 afternoon
    private fun clk(g: List<String>, i: Int): Clk? {
        val h = g[i].toIntOrNull() ?: return null; if (h > 24) return null
        var m = h * 60 + when { g[i + 1].isNotEmpty() -> g[i + 1].toInt(); g[i + 2].isNotEmpty() -> 30; g[i + 3].isNotEmpty() -> g[i + 3].toInt(); g[i + 4] == "meno" -> -15; g[i + 4].isNotEmpty() -> 15; else -> 0 }
        if (m - h * 60 > 59 || m < 0) return null
        val q = g[i + 5]; val pm = q.startsWith("p") || "sera" in q || "pomeriggio" in q || "evening" in q || "afternoon" in q; val am = q.startsWith("a m") || q == "am" || "mattin" in q || "morning" in q; val night = "notte" in q || "night" in q
        if (pm && h < 12 || night && h in 7..11) m += 720; if ((am || night) && h == 12) m -= 720
        return Clk(m, if (pm) 2 else if (am || night) 1 else 0, q.isNotEmpty() || h > 12)
    }
    private fun halfOf(whole: String) = if (PM.containsMatchIn(whole)) 2 else if (AM.containsMatchIn(whole)) 1 else 0

    /** One time of day. Early hours said bare ("alle 3") mean the afternoon, unless that is still to come. */
    private fun one(c: Clk, hint: Int, nowMin: Int): Int = if (c.said || c.m >= 720) c.m else if (hint == 2) c.m + 720 else if (hint == 0 && c.m < 420 && (nowMin < 0 || c.m + 720 <= nowMin || c.m > nowMin)) c.m + 720 else c.m

    private fun pair(x: Clk, y: Clk, hint: Int, nowMin: Int): Pair<Int, Int> {
        // "dalle 2 alle 4 di pomeriggio": the word at the end speaks for both
        val h = if (y.half == 2 && !x.said && x.m < 720 && x.m + 720 < y.m) 2 else hint
        var a = one(x, h, nowMin); var b = y.m
        if (!y.said && b < 720 && a >= 720 && b + 720 > a) b += 720
        if (b <= a) b = if (!y.said && b < 720 && b + 720 > a) b + 720 else b + 1440
        if (a >= 1440) { a -= 1440; b -= 1440 }
        return a to b
    }

    /** [nowMin] is the present minute if the day is today, -1 otherwise. [whole] is the full sentence, for words like "stasera". */
    fun find(s: String, whole: String, nowMin: Int): Found? {
        val hint = halfOf(whole)
        fun cut(vararg r: IntRange): String { val c = s.toCharArray(); r.forEach { for (i in it) c[i] = ' ' }; return SP.replace(String(c), " ").trim() }
        (RANGE.find(s) ?: BETWEEN.find(s))?.let { m -> val x = clk(m.groupValues, 1); val y = clk(m.groupValues, 7)
            if (x != null && y != null) { val (a, b) = pair(x, y, hint, nowMin); val d = DUR.find(String(s.toCharArray().also { c -> for (i in m.range) c[i] = ' ' })); if (b - a in 1..1440) return Found(a, b - a, if (d != null) cut(m.range, d.range) else cut(m.range)) } }
        val d = DUR.find(s) ?: return null
        val mn = Math.round(if (d.groupValues[3].isNotEmpty()) d.groupValues[3].toDouble() else Txt.num(d.groupValues[1]) * 60 + (d.groupValues[2].toDoubleOrNull() ?: 0.0)).toInt(); if (mn !in 1..1440) return null
        val rest = String(s.toCharArray().also { c -> for (i in d.range) c[i] = ' ' })
        END.find(rest)?.let { m -> clk(m.groupValues, 1)?.let { c -> val e = one(c, hint, nowMin); return if (e >= mn) Found(e - mn, mn, cut(d.range, m.range)) else Found(-1, mn, cut(d.range, m.range)) } }
        START.find(rest)?.let { m -> clk(m.groupValues, 1)?.let { c -> return Found(one(c, hint, nowMin) % 1440, mn, cut(d.range, m.range)) } }
        return Found(-1, mn, cut(d.range))
    }

    /** "alle 8" next to a meal: the minute it happened and the sentence without it. */
    private val AT = Regex("\\b(?:alle|all|at|verso le|around) $CLOCK(?= *(?:$|[,;.]|ho\\b|i\\b|un\\b|una\\b|\\d|mangiato\\b|bevuto\\b))")
    fun clock(s: String, whole: String, nowMin: Int): Pair<Int, String>? { val m = AT.find(s) ?: return null; val c = clk(m.groupValues, 1) ?: return null
        var t = one(c, halfOf(whole), nowMin); if (nowMin >= 0 && !c.said && halfOf(whole) == 0 && c.m < 720 && c.m + 720 <= nowMin && c.m >= 420) t = c.m
        return t % 1440 to SP.replace(s.removeRange(m.range), " ").trim() }
}

/** Finds the user's activities in a sentence, also when they are said as a verb ("ho lavorato" for "Lavoro"). */
class TaskNames(tasks: List<Task>) {
    private class Name(val id: String, val re: Regex, val len: Int, val multi: Boolean)
    private val live = tasks.filter { !it.hidden }
    private val names = live.mapNotNull { t ->
        val w = words(t.name); if (w.isEmpty()) return@mapNotNull null
        val stem = w[0].replace(END, "")
        // long names: little words may be left out, and "clean room" may be heard as "cleanroom"
        val p = if (w.size > 1) w.drop(1).fold(w[0]) { a, x -> a + if (x in SMALL) "(?:[^a-z0-9]+$x)?" else "[^a-z0-9]*$x" }
            else if (stem.length >= 4) "$stem(?:[aeiou]{0,2}|[ai]?(?:ato|ata|are|ando|ere|endo|ire|ito|ita|uto)|ing|ed|s)" else w[0]
        Name(t.id, Regex("\\b$p\\b"), w.joinToString(" ").length, w.size > 1)
    }.sortedByDescending { it.len }
    private val exact = tasks.associate { it.id to Txt.norm(it.name) }
    private val sets = live.map { it.id to words(it.name).toSet() }
    val any: Regex? = if (names.isEmpty()) null else Regex(names.joinToString("|") { "(?:${it.re.pattern})" })

    /** Ids in the order they are said, and the sentence without their names. The longest name wins. */
    fun find(s: String): Pair<List<String>, String> {
        var x = s; var hit: List<Pair<Int, String>> = emptyList(); val sure = HashSet<String>()
        for (n in names) { val m = n.re.find(x) ?: continue; hit = hit + (m.range.first to n.id); if (n.multi || m.value == exact[n.id]) sure.add(n.id); x = x.replaceRange(m.range, " ".repeat(m.value.length)) }
        // "ho lavorato al Progetto Orma" is about the project, not about "Lavoro"
        if (sure.isNotEmpty()) hit = hit.filter { it.second in sure }
        return hit.sortedBy { it.first }.map { it.second } to x.trim()
    }

    /** A short form of a long name ("training" for "Training in clean room"), only when a single activity fits. */
    fun loose(s: String): String? {
        val w = words(s).filter { it.length >= 3 && it !in SMALL }; if (w.isEmpty()) return null
        return sets.filter { (_, set) -> w.all { it in set } }.singleOrNull()?.first
    }

    private companion object {
        val END = Regex("[aeiou]+$"); val SPLIT = Regex("[^a-z0-9]+")
        val SMALL = "in di a al alla allo ai alle da dal dalla del della dei delle il la lo le i gli e ed con per su the of and for at on to".split(' ').toSet()
        fun words(s: String) = Txt.norm(s).split(SPLIT).filter { it.isNotEmpty() }
    }
}
