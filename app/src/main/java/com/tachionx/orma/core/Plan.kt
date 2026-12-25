package com.tachionx.orma.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Things that look ahead: money to put aside, costs that come back, things to remember, medicines to take. */
data class Goal(val id: String, val name: String, val target: Long, val saved: Long = 0, val due: Long = 0)
/** [amount] in cents, negative for a cost and positive for an income; [next] is the day it is written down next. */
data class Repeat(val id: String, val note: String, val amount: Long, val cat: String, val day: Int, val months: Int = 1, val next: Long = 0, val on: Boolean = true)
/** [at] when it is due, [lead] how many minutes earlier to say so, [event] its row in the phone's calendar or 0. */
data class Note(val id: String, val text: String, val at: Long, val lead: Int = 0, val done: Boolean = false, val told: Boolean = false, val event: Long = 0,
    /** 0 once; 1 every day, 5 Monday to Friday, 7 every week, 14 every two weeks, 30 every month, 365 every year. Then [at] is the next time it comes. */
    val every: Int = 0,
    /** For a weekly rhythm on several days: the weekdays, bit 0 Monday. [until] is the last day of the series, 0 for no end. */
    val days: Int = 0, val until: Long = 0,
    /** [step] makes it every second, third… day, week, month or year. [nth] with a monthly rhythm keeps it on the first to fourth (1 to 4) or last (5) such weekday. */
    val step: Int = 1, val nth: Int = 0,
    /** Days of the series known in advance to be left out. */
    val skips: List<Long> = emptyList())
/** [times] are minutes from midnight, every day. */
data class Med(val id: String, val name: String, val times: List<Int>, val on: Boolean = true)

object Plan {
    /** What to put aside each month to reach a goal in time; 0 when it has no date or is reached. */
    fun monthly(g: Goal, today: LocalDate): Long {
        val left = g.target - g.saved; if (left <= 0 || g.due <= 0) return 0
        val m = ChronoUnit.MONTHS.between(today.withDayOfMonth(1), LocalDate.ofEpochDay(g.due).withDayOfMonth(1)).toInt().coerceAtLeast(0) + 1
        return (left + m - 1) / m
    }
    /** The first day on or after [from] that falls on day [day] of a month. */
    fun first(day: Int, from: LocalDate): LocalDate { val d = from.withDayOfMonth(day.coerceIn(1, 28)); return if (d.isBefore(from)) d.plusMonths(1) else d }
    /** The days a repeated cost is due up to [today], and the day after those. Never more than two years at once. */
    fun due(r: Repeat, today: LocalDate): Pair<List<LocalDate>, LocalDate> {
        val out = ArrayList<LocalDate>(); var d = LocalDate.ofEpochDay(r.next); val step = r.months.coerceIn(1, 12).toLong()
        while (!d.isAfter(today) && out.size < 24) { out.add(d); d = d.plusMonths(step).withDayOfMonth(r.day.coerceIn(1, 28)) }
        if (out.size == 24) while (!d.isAfter(today)) d = d.plusMonths(step)
        return out to d
    }
    /** The cost of everything that repeats, as cents a month (incomes left out). */
    fun perMonth(l: List<Repeat>): Long = l.filter { it.on && it.amount < 0 }.sumOf { -it.amount / it.months.coerceIn(1, 12) }
    /**
     * The day a repeated reminder comes again after [d]. [days] is a set of weekdays (bit 0 Monday) for a weekly rhythm kept on
     * more than one day; with a two-week rhythm the whole set comes every other week.
     */
    fun after(d: LocalDate, every: Int, days: Int = 0, step: Int = 1, nth: Int = 0): LocalDate {
        val n = step.coerceIn(1, 99).toLong(); val weeks = if (every == 14) 2L else n
        val mask = if (every == 5) 31 else if (every == 7 || every == 14) days and 127 else 0
        if (mask != 0) { fun has(x: LocalDate) = mask shr (x.dayOfWeek.value - 1) and 1 == 1
            var x = d.plusDays(1); while (x.dayOfWeek.value != 1) { if (has(x)) return x; x = x.plusDays(1) }
            if (every != 5) x = x.plusWeeks(weeks - 1); repeat(7) { if (has(x)) return x; x = x.plusDays(1) } }
        return when (every) { 7, 14 -> d.plusWeeks(weeks); 30 -> if (nth != 0) nthDay(d.withDayOfMonth(1).plusMonths(n), d.dayOfWeek, nth) else d.plusMonths(n); 365 -> d.plusYears(n); else -> d.plusDays(n) }
    }
    /** The [nth] given weekday of the month of [month]: 1 to 4, or 5 for the last one. */
    fun nthDay(month: LocalDate, dow: DayOfWeek, nth: Int): LocalDate {
        var x = month.withDayOfMonth(1); while (x.dayOfWeek != dow) x = x.plusDays(1)
        var k = 1; while (k < nth && x.plusDays(7).month == x.month) { x = x.plusDays(7); k++ }
        return x
    }
    /** Which one of its month a day is: 1 to 4, or 5 when it is the last of that weekday. */
    fun nthOf(d: LocalDate, last: Boolean = false): Int = if (d.plusDays(7).month != d.month && (last || d.dayOfMonth > 28)) 5 else ((d.dayOfMonth - 1) / 7 + 1).coerceAtMost(4)
    fun key(med: String, day: Long, minute: Int) = "$med|$day|$minute"
}

/** "ricordami di chiamare il medico domani alle 10": what to remember, and when. */
object Remind {
    class Said(val text: String, val day: LocalDate, val minute: Int, val timed: Boolean, val every: Int = 0, val days: Int = 0, val until: Long = 0, val step: Int = 1, val nth: Int = 0, val skips: List<Long> = emptyList())

    private val I = setOf(RegexOption.IGNORE_CASE)
    private val LEAD = Regex("^\\s*(?:per favore[, ]+|please[, ]+)?(?:ricordami|ricordati|ricordarmi|ricorda|(?:(?:nuovo|aggiungi|crea|metti|imposta|inserisci)\\s+(?:un\\s+)?)?promemoria|memo|avvisami|avvertimi|non\\s+dimenticar(?:e|ti|mi)|non\\s+farmi\\s+dimenticare|devo\\s+ricordarmi|da\\s+ricordare|remind me|(?:(?:set|add|create|new)\\s+(?:a\\s+)?)?reminder|remember|alert\\s+me|notify\\s+me|don['’]?t\\s+(?:let\\s+me\\s+)?forget|note\\s+to\\s+self)\\b[:, ]*(?:(?:di|che|to|that|about)\\b ?|(?:for|per)\\s+(?=(?:today|tomorrow|tonight|oggi|domani|dopodomani|stasera|luned|marted|mercoled|gioved|venerd|sabato|domenica|monday|tuesday|wednesday|thursday|friday|saturday|sunday|il\\s+\\d|the\\s+\\d|\\d)))?", I)
    /** "appuntamento dal dentista domani alle 10": the word says it is something to remember, and stays in its name. */
    private val NOUN = Regex("^\\s*(?:(?:nuovo|nuova|aggiungi|crea|metti|segna|segnami|inserisci|imposta|fissa|new|add|create|set|schedule)\\s+(?:un\\s+|una\\s+|un['’]\\s?|an?\\s+|the\\s+)?)?(appuntamento|impegno|evento|scadenza|appointment|event|deadline|commitment)\\b[:, ]*", I)
    private val MONEY = Regex("€|\\$|£|\\b(?:euro|eur|euros|dollar[is]?|dollaro|pounds?|sterline?)\\b", I)
    private const val WORDS = "una|un|uno|due|tre|quattro|cinque|sei|sette|otto|nove|dieci|undici|dodici|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|an|a"
    private val VALUE = mapOf("una" to 1, "un" to 1, "uno" to 1, "due" to 2, "tre" to 3, "quattro" to 4, "cinque" to 5, "sei" to 6, "sette" to 7, "otto" to 8, "nove" to 9, "dieci" to 10, "undici" to 11, "dodici" to 12,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "an" to 1, "a" to 1)
    private const val N = "(\\d{1,3}|$WORDS)"
    private fun num(s: String) = s.toIntOrNull() ?: VALUE[s.lowercase()] ?: 0

    private val IN_MIN = Regex("\\b(?:tra|fra|in)\\s+$N\\s+(?:minut[oi]|min|minutes?)\\b", I)
    private val IN_HALF = Regex("\\b(?:tra|fra|in)\\s+(?:mezz['’ ]?ora|half an hour)\\b", I)
    private val IN_HOUR = Regex("\\b(?:tra|fra|in)\\s+$N\\s*['’]?\\s*(?:ore|ora|hours?)\\b(?:\\s+e\\s+mezz[ao]|\\s+and\\s+a\\s+half)?", I)
    private val IN_DAY = Regex("\\b(?:tra|fra|in)\\s+$N\\s+(?:giorn[oi]|days?)\\b", I)
    private val IN_WEEK = Regex("\\b(?:tra|fra|in)\\s+$N\\s+(?:settiman[ae]|weeks?)\\b", I)
    private val AFTER = Regex("\\b(?:dopo\\s?domani|the day after tomorrow|day after tomorrow)\\b", I)
    private val TOMORROW = Regex("\\b(?:domani|domattina|tomorrow)\\b", I)
    private val TODAY = Regex("\\b(?:oggi|today|stasera|stamattina|stamani|stanotte|tonight|this (?:morning|afternoon|evening))\\b", I)
    private val DOW = listOf("luned[iì]|monday", "marted[iì]|tuesday", "mercoled[iì]|wednesday", "gioved[iì]|thursday", "venerd[iì]|friday", "sabato|saturday", "domenica|sunday")
        .map { Regex("\\b(?:on\\s+|next\\s+|il\\s+|di\\s+)?(?:$it)(?:\\s+prossim[oa])?\\b", I) }
    private const val MONTHS = "gennaio|febbraio|marzo|aprile|maggio|giugno|luglio|agosto|settembre|ottobre|novembre|dicembre|january|february|march|april|may|june|july|august|september|october|november|december"
    private val MONTH_LIST = MONTHS.split('|')
    private val DAY_MONTH = Regex("\\b(?:il\\s+|l['’]\\s?|on\\s+(?:the\\s+)?)?(\\d{1,2})(?:st|nd|rd|th|°|º)?\\s+(?:di\\s+|of\\s+)?($MONTHS)\\b(?:\\s+(\\d{4}))?", I)
    private val MONTH_DAY = Regex("\\b(?:on\\s+)?($MONTHS)\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b(?:,?\\s+(\\d{4}))?", I)
    private val SLASH = Regex("\\b(?:il\\s+|on\\s+)?(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?\\b", I)
    private val DAY_ONLY = Regex("\\b(?:il\\s+giorno|il|on the)\\s+(\\d{1,2})(?:st|nd|rd|th|°|º)?\\b(?!\\s*[:.,]\\d)", I)

    private const val EACH = "(?:ogni|tutti\\s+i|tutti\\s+gli|tutte\\s+le|every|each)"
    private val EACH_DOW = listOf("luned[iì]|mondays?", "marted[iì]|tuesdays?", "mercoled[iì]|wednesdays?", "gioved[iì]|thursdays?", "venerd[iì]|fridays?", "sabat[oi]|saturdays?", "domenic(?:a|he)|sundays?")
        .mapIndexed { i, d -> Regex("\\b(?:$EACH\\s+(?:$d)|(?:on\\s+)?${listOf("mondays", "tuesdays", "wednesdays", "thursdays", "fridays", "saturdays", "sundays")[i]})\\b", I) }
    private const val ANY_DOW = "luned[iì]|marted[iì]|mercoled[iì]|gioved[iì]|venerd[iì]|sabat[oi]|domenic(?:a|he)|mondays?|tuesdays?|wednesdays?|thursdays?|fridays?|saturdays?|sundays?"
    private const val PLURAL = "mondays|tuesdays|wednesdays|thursdays|fridays|saturdays|sundays"
    private const val AND = "(?:\\s*,\\s*(?:e\\s+|ed\\s+|and\\s+)?|\\s+(?:e|ed|and)\\s+|\\s*&\\s*)"
    private val EACH_LIST = Regex("\\b(?:(?:$EACH|il)\\s+(?:$ANY_DOW)(?:$AND(?:(?:il|ogni|every|i|tutti\\s+i|on)\\s+)?(?:$ANY_DOW))+|(?:on\\s+)?(?:$PLURAL)(?:$AND(?:on\\s+)?(?:$PLURAL))+)\\b", I)
    private val BARE_LIST = Regex("\\b(?:(?:on|il|di|i)\\s+)?(?:$ANY_DOW)(?:$AND(?:(?:il|on|i)\\s+)?(?:$ANY_DOW))+\\b", I)
    private val DOW_NAME = listOf("luned[iì]|monday", "marted[iì]|tuesday", "mercoled[iì]|wednesday", "gioved[iì]|thursday", "venerd[iì]|friday", "sabat[oi]|saturday", "domenic|sunday").map { Regex("\\b(?:$it)", I) }
    private val EACH_2W = Regex("\\b(?:$EACH\\s+(?:due|2|two)\\s+(?:settimane|weeks)|every\\s+(?:other|second)\\s+week|a\\s+settimane\\s+alterne|una\\s+settimana\\s+s[iì]\\s+e\\s+una\\s+no|biweekly|fortnightly|every\\s+fortnight)\\b", I)
    private val EACH_2DOW = listOf("luned[iì]|monday", "marted[iì]|tuesday", "mercoled[iì]|wednesday", "gioved[iì]|thursday", "venerd[iì]|friday", "sabat[oi]|saturday", "domenic(?:a|he)|sunday")
        .map { Regex("\\b(?:ogni\\s+(?:due|2)|every\\s+(?:other|second))\\s+(?:$it)\\b", I) }
    private val EACH_N = Regex("\\b$EACH\\s+(\\d{1,2}|due|tre|quattro|cinque|sei|sette|otto|nove|dieci|two|three|four|five|six|seven|eight|nine|ten)\\s+(giorni|days|settimane|weeks|mesi|months|anni|years)\\b", I)
    private val EACH_OTHER = Regex("\\b(?:every\\s+(?:other|second)\\s+(day|month|year)|a\\s+(giorni|mesi|anni)\\s+altern[ie])\\b", I)
    private const val ORD = "primo|prima|secondo|seconda|terzo|terza|quarto|quarta|ultimo|ultima|first|second|third|fourth|last|1°|2°|3°|4°|1st|2nd|3rd|4th"
    private val NTH = Regex("(?<![\\p{L}\\d])(?:($EACH)\\s+|il\\s+|l['’]\\s?|(?:on\\s+)?the\\s+)?($ORD)\\s+(luned[iì]|marted[iì]|mercoled[iì]|gioved[iì]|venerd[iì]|sabato|domenica|monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b(\\s+(?:del\\s+mese|di\\s+(?:ogni|ciascun)\\s+mese|of\\s+(?:the|every|each)\\s+month)\\b)?", I)
    private const val ONE = "(?:\\d{1,2}(?:st|nd|rd|th|°|º)?\\s+(?:di\\s+|of\\s+)?(?:$MONTHS)\\b(?:\\s+\\d{4})?|(?:$MONTHS)\\s+\\d{1,2}(?:st|nd|rd|th)?\\b|\\d{1,2}/\\d{1,2})"
    private val EX_DATE = Regex("(\\d{1,2})(?:st|nd|rd|th|°|º)?\\s+(?:di\\s+|of\\s+)?($MONTHS)\\b(?:\\s+(\\d{4}))?|($MONTHS)\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b|(\\d{1,2})/(\\d{1,2})", I)
    private val EXCEPT = Regex("\\b(?:tranne|eccetto|escluso|esclusi|escludendo|salvo|ma\\s+non|except(?:\\s+on)?|but\\s+not(?:\\s+on)?|not\\s+on|skipping|skip)\\s+(?:il\\s+|l['’]\\s?|the\\s+)?$ONE(?:(?:\\s*,\\s*(?:e\\s+|and\\s+)?|\\s+(?:e|and)\\s+)(?:il\\s+|l['’]\\s?|the\\s+)?$ONE)*", I)
    private const val TO = "(?:fino\\s+al?(?:l['’])?|until|till)"
    private val UNTIL_DM = Regex("\\b$TO\\s*(?:il\\s+|the\\s+)?(\\d{1,2})(?:st|nd|rd|th|°|º)?\\s+(?:di\\s+|of\\s+)?($MONTHS)\\b(?:\\s+(\\d{4}))?", I)
    private val UNTIL_MD = Regex("\\b(?:until|till)\\s+($MONTHS)\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b(?:,?\\s+(\\d{4}))?", I)
    private val UNTIL_SLASH = Regex("\\b$TO\\s*(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?\\b", I)
    private val UNTIL_M = Regex("\\b(?:fino\\s+a(?:lla\\s+fine\\s+di)?|until(?:\\s+the\\s+end\\s+of)?|till)\\s+($MONTHS)\\b(?:\\s+(\\d{4}))?", I)
    private val UNTIL_YEAR = Regex("\\b(?:fino\\s+a(?:lla)?\\s+fine\\s+(?:dell['’]\\s?)?anno|until\\s+the\\s+end\\s+of\\s+the\\s+year)\\b", I)
    private val FOR_N = Regex("\\b(?:per|for)\\s+$N\\s+(giorn[oi]|days?|settiman[ae]|weeks?|mes[ei]|months?|ann[oi]|years?)\\b", I)
    private val WORKDAYS = Regex("\\b(?:$EACH\\s+giorn[oi]\\s+ferial[ei]|nei\\s+giorni\\s+feriali|dal\\s+luned[iì]\\s+al\\s+venerd[iì]|every\\s+weekday|on\\s+weekdays|(?:from\\s+)?monday\\s+to\\s+friday)\\b", I)
    private val EACH_DAY = Regex("\\b(?:$EACH\\s+(?:giorn[oi]|day|mattin[ao]|mattine|ser[ae]|pomeriggio|pomeriggi|nott[ei]|morning|evening|afternoon|night)|daily)\\b", I)
    private val EACH_WEEK = Regex("\\b(?:$EACH\\s+(?:settiman[ae]|week)|weekly)\\b", I)
    private val EACH_DOM = Regex("\\b(?:ogni|every)\\s+(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:del\\s+mese|di\\s+ogni\\s+mese|of\\s+(?:the|every|each)\\s+month)\\b", I)
    private val EACH_MONTH = Regex("\\b(?:(?:di\\s+|of\\s+)?$EACH\\s+(?:mes[ei]|month)|monthly)\\b", I)
    private val EACH_YEAR = Regex("\\b(?:$EACH\\s+(?:ann[oi]|year)|yearly|annually)\\b", I)
    private val NOON = Regex("\\b(?:a\\s+|at\\s+)?(mezzogiorno|noon|midday|mezzanotte|midnight)\\b", I)
    private const val PART = "(?:\\s*(am|pm|a\\.m\\.|p\\.m\\.|di mattina|del mattino|della mattina|in the morning|di sera|della sera|in the evening|di pomeriggio|del pomeriggio|in the afternoon|di notte|at night))?"
    private val CLOCK = Regex("\\b(?:alle\\s+ore|alle|all['’]|verso\\s+le|per\\s+le|ore|at|around)\\s*$N(?:\\s*[:.,]\\s*(\\d{2})|\\s+(?:e|and)\\s+(\\d{1,2}|mezz[ao]|un\\s+quarto|trenta|quindici|half|a\\s+quarter)|\\s+(meno\\s+un\\s+quarto))?$PART(?![\\d/])", I)
    private val BARE = Regex("\\b(\\d{1,2})[:.](\\d{2})$PART\\b", I)
    private val HALF_PAST = Regex("\\b(?:at\\s+)?(half|quarter)\\s+(past|to)\\s+$N$PART\\b", I)
    private val EVENING = Regex("\\b(?:stasera|sera|pomeriggio|tonight|evening|afternoon|stanotte)\\b", I)
    private val MORNING = Regex("\\b(?:stamattina|stamani|domattina|mattina|mattino|morning)\\b", I)
    private val PART_ONLY = Regex("\\b(?:di\\s+|in\\s+|nel\\s+|in the\\s+|this\\s+)?(mattina|mattino|pomeriggio|sera|morning|afternoon|evening)\\b", I)
    private val EDGE = Regex("^[\\s,;.:–-]+|[\\s,;.:–-]+$"); private val TAIL = Regex("\\s+(?:di|che|a|alle|il|per|to|at|on|e|and)$", I); private val HEAD = Regex("^(?:di|che|to|that)\\s+", I); private val SP = Regex("\\s{2,}")

    /** Null when the sentence is not a request to be reminded. [nowMin] is minutes from midnight. */
    fun parse(raw: String, today: LocalDate, nowMin: Int): Said? {
        val lead = LEAD.find(raw)
        var s = if (lead != null) raw.substring(lead.range.last + 1) else { val m = NOUN.find(raw) ?: return null; if (MONEY.containsMatchIn(raw)) return null; m.groupValues[1] + " " + raw.substring(m.range.last + 1) }
        val whole = s
        var day: LocalDate? = null; var minute = -1; var plus = -1; var every = 0; var want: DayOfWeek? = null; var hint = -1; var mask = 0; var until: LocalDate? = null; var span: Pair<Int, String>? = null; var step = 1; var nth = 0; val skips = ArrayList<Long>()
        fun take(r: Regex): MatchResult? = r.find(s)?.also { s = s.substring(0, it.range.first) + " " + s.substring(it.range.last + 1) }

        take(IN_HALF)?.let { plus = 30 }
        if (plus < 0) take(IN_MIN)?.let { plus = num(it.groupValues[1]) }
        if (plus < 0) take(IN_HOUR)?.let { plus = num(it.groupValues[1]) * 60 + if (it.value.contains("mezz", true) || it.value.contains("half", true)) 30 else 0 }
        if (plus >= 0) { val t = nowMin + plus.coerceIn(1, 60 * 24 * 30); day = today.plusDays((t / 1440).toLong()); minute = t % 1440 }
        else {
            // "ogni mercoledì", "tutti i giorni", "every weekday": it comes back until it is deleted
            // "ogni 3 settimane", "ogni 2 giorni", "every 6 months": the rhythm with its own pace
            var unit = 0; take(EACH_N)?.let { step = num(it.groupValues[1]).coerceIn(1, 99); val u = it.groupValues[2].lowercase(); unit = if (u.startsWith("giorn") || u.startsWith("day")) 1 else if (u.startsWith("sett") || u.startsWith("week")) 7 else if (u.startsWith("mes") || u.startsWith("month")) 30 else 365 }
            if (unit == 0) take(EACH_OTHER)?.let { step = 2; val u = (it.groupValues[1] + it.groupValues[2]).lowercase(); unit = if (u.startsWith("giorn") || u == "day") 1 else if (u.startsWith("mes") || u == "month") 30 else 365 }
            // "il primo lunedì del mese", "l'ultimo venerdì di ogni mese"
            NTH.find(s)?.let { m -> if (m.groupValues[1].isNotEmpty() || m.groupValues[4].isNotEmpty() || EACH_MONTH.containsMatchIn(s) || unit == 30) { val o = m.groupValues[2].lowercase()
                nth = when { o.startsWith("prim") || o == "first" || o.startsWith("1") -> 1; o.startsWith("second") || o.startsWith("2") -> 2; o.startsWith("terz") || o == "third" || o.startsWith("3") -> 3; o.startsWith("quart") || o == "fourth" || o.startsWith("4") -> 4; else -> 5 }
                want = DayOfWeek.of(DOW_NAME.indexOfFirst { it.containsMatchIn(m.groupValues[3]) } + 1); every = 30; take(NTH); take(EACH_MONTH) } }
            val two = every == 0 && unit == 0 && take(EACH_2W) != null
            EACH_LIST.find(s)?.let { m -> var k = 0; DOW_NAME.forEachIndexed { i, r -> if (r.containsMatchIn(m.value)) k = k or (1 shl i) }; if (Integer.bitCount(k) >= 2) { mask = k; every = 7; take(EACH_LIST) } }
            // after "ogni 2 settimane" the days need no "ogni" of their own: "il lunedì e il venerdì"
            if (mask == 0 && every == 0 && (unit == 7 || two)) BARE_LIST.find(s)?.let { m -> var k = 0; DOW_NAME.forEachIndexed { i, r -> if (r.containsMatchIn(m.value)) k = k or (1 shl i) }; if (Integer.bitCount(k) >= 2) { mask = k; every = 7; take(BARE_LIST) } }
            if (every == 0) for ((i, r) in EACH_2DOW.withIndex()) if (take(r) != null) { every = 7; step = 2; want = DayOfWeek.of(i + 1); break }
            if (every == 0) for ((i, r) in EACH_DOW.withIndex()) if (take(r) != null) { every = 7; want = DayOfWeek.of(i + 1); break }
            if (every == 0 && take(WORKDAYS) != null) every = 5
            if (every == 0) take(EACH_DAY)?.let { every = 1; val w = it.value.lowercase(); hint = if ("matt" in w || "morning" in w) 540 else if ("ser" in w || "evening" in w || "nott" in w || "night" in w) 1200 else if ("pomerigg" in w || "afternoon" in w) 900 else -1 }
            if (every == 0 && take(EACH_WEEK) != null) every = 7
            if (every == 0) EACH_DOM.find(s)?.let { m -> val n = m.groupValues[1].toInt(); if (n in 1..31) { every = 30; var d = runCatching { today.withDayOfMonth(n) }.getOrNull(); if (d == null || d.isBefore(today)) d = runCatching { today.plusMonths(1).withDayOfMonth(n) }.getOrNull(); day = d; take(EACH_DOM) } }
            if (every == 0 && take(EACH_MONTH) != null) every = 30
            if (every == 0 && take(EACH_YEAR) != null) every = 365
            if (two) { every = 7; step = 2 }
            if (unit != 0 && (every == 0 || every == unit)) every = unit else if (unit != 0) step = 1
            if (every > 0) {      // "fino al 30 giugno", "per 3 mesi": where the series stops
                fun ymd(d: Int, m: Int, y: Int?): LocalDate? = runCatching { LocalDate.of(y?.let { if (it < 100) 2000 + it else it } ?: today.year, m, d) }.getOrNull()?.let { if (y == null && it.isBefore(today)) it.plusYears(1) else it }
                fun mon(w: String) = MONTH_LIST.indexOf(w.lowercase()) % 12 + 1
                // "tranne il 30 dicembre e il 6 gennaio": days known in advance to be left out
                take(EXCEPT)?.let { m -> EX_DATE.findAll(m.value).forEach { x -> val g = x.groupValues
                    (if (g[1].isNotEmpty()) ymd(g[1].toInt(), mon(g[2]), g[3].toIntOrNull()) else if (g[4].isNotEmpty()) ymd(g[5].toInt(), mon(g[4]), null) else ymd(g[6].toInt(), g[7].toInt(), null))?.let { skips.add(it.toEpochDay()) } } }
                UNTIL_DM.find(s)?.let { m -> ymd(m.groupValues[1].toInt(), mon(m.groupValues[2]), m.groupValues[3].toIntOrNull())?.let { until = it; take(UNTIL_DM) } }
                if (until == null) UNTIL_MD.find(s)?.let { m -> ymd(m.groupValues[2].toInt(), mon(m.groupValues[1]), m.groupValues[3].toIntOrNull())?.let { until = it; take(UNTIL_MD) } }
                if (until == null) UNTIL_SLASH.find(s)?.let { m -> ymd(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toIntOrNull())?.let { until = it; take(UNTIL_SLASH) } }
                if (until == null) take(UNTIL_M)?.let { m -> val y = m.groupValues[2].toIntOrNull(); var e = LocalDate.of(y ?: today.year, mon(m.groupValues[1]), 1).let { it.withDayOfMonth(it.lengthOfMonth()) }
                    if (y == null && e.isBefore(today)) e = e.plusYears(1).let { it.withDayOfMonth(it.lengthOfMonth()) }; until = e }
                if (until == null && take(UNTIL_YEAR) != null) until = LocalDate.of(today.year, 12, 31)
                if (until == null) take(FOR_N)?.let { span = num(it.groupValues[1]).coerceAtLeast(1) to it.groupValues[2].lowercase() }
            }
            take(IN_DAY)?.let { day = today.plusDays(num(it.groupValues[1]).toLong()) }
            if (day == null) take(IN_WEEK)?.let { day = today.plusWeeks(num(it.groupValues[1]).toLong()) }
            if (day == null) take(AFTER)?.let { day = today.plusDays(2) }
            if (day == null) take(TOMORROW)?.let { day = today.plusDays(1) }
            if (day == null) take(TODAY)?.let { day = today }
            fun date(d: Int, m: Int, y: Int?): LocalDate? = runCatching { LocalDate.of(y?.let { if (it < 100) 2000 + it else it } ?: today.year, m, d) }.getOrNull()?.let { if (y == null && it.isBefore(today)) it.plusYears(1) else it }
            if (day == null) DAY_MONTH.find(s)?.let { m -> date(m.groupValues[1].toInt(), MONTH_LIST.indexOf(m.groupValues[2].lowercase()) % 12 + 1, m.groupValues[3].toIntOrNull())?.let { day = it; take(DAY_MONTH) } }
            if (day == null) MONTH_DAY.find(s)?.let { m -> date(m.groupValues[2].toInt(), MONTH_LIST.indexOf(m.groupValues[1].lowercase()) % 12 + 1, m.groupValues[3].toIntOrNull())?.let { day = it; take(MONTH_DAY) } }
            if (day == null) SLASH.find(s)?.let { m -> date(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toIntOrNull())?.let { day = it; take(SLASH) } }
            if (day == null) for ((i, r) in DOW.withIndex()) if (take(r) != null) { val want = DayOfWeek.of(i + 1); var d = today.plusDays(1); while (d.dayOfWeek != want) d = d.plusDays(1); day = d; break }
            if (day == null) DAY_ONLY.find(s)?.let { m -> val n = m.groupValues[1].toInt(); if (n in 1..31) { var d = runCatching { today.withDayOfMonth(n) }.getOrNull(); if (d == null || !d.isAfter(today)) d = runCatching { today.plusMonths(1).withDayOfMonth(n) }.getOrNull(); if (d != null) { day = d; take(DAY_ONLY) } } }

            val pm = EVENING.containsMatchIn(whole); val am = MORNING.containsMatchIn(whole)
            fun part(q: String, h: Int, m: Int): Int? {
                if (h > 24 || m > 59) return null; var x = h % 24 * 60 + m; val p = q.lowercase().replace(".", "")
                val isPm = p == "pm" || "sera" in p || "pomeriggio" in p || "evening" in p || "afternoon" in p; val isAm = p == "am" || "mattin" in p || "morning" in p; val night = "notte" in p || "night" in p
                if (h in 1..11) { if (isPm || night && h >= 7 || p.isEmpty() && pm) x += 720 else if (p.isEmpty() && !am && !night) {
                    // a bare hour: later today if that is still to come, otherwise the usual meaning of that hour
                    if (every == 0 && (day ?: today) == today) { if (x <= nowMin && (x + 720 > nowMin || h < 7)) x += 720 } else if (h < 7) x += 720 } }
                else if (h == 12 && (isAm || night)) x = m
                return x
            }
            take(NOON)?.let { minute = if (it.groupValues[1].lowercase().let { w -> w.startsWith("mezzan") || w == "midnight" }) 0 else 720; if (minute == 0 && day == null) day = today.plusDays(1) }
            if (minute < 0) HALF_PAST.find(s)?.let { m -> val h = num(m.groupValues[3]); val q = if (m.groupValues[1].lowercase() == "half") 30 else 15
                (if (m.groupValues[2].lowercase() == "past") part(m.groupValues[4], h, q) else part(m.groupValues[4], if (h == 1) 12 else h - 1, 60 - q))?.let { minute = it; take(HALF_PAST) } }
            if (minute < 0) CLOCK.find(s)?.let { m -> val g = m.groupValues; val h = num(g[1]); val w = g[3].lowercase()
                val mm = when { g[2].isNotEmpty() -> g[2].toInt(); w.startsWith("mezz") || w == "half" || w == "trenta" -> 30; w.contains("quart") || w == "quindici" -> 15; w.isNotEmpty() -> w.toIntOrNull() ?: 0; else -> 0 }
                val x = if (g[4].isNotEmpty()) part(g[5], if (h == 1) 12 else h - 1, 45) else part(g[5], h, mm)
                if (x != null && g[1].lowercase() !in setOf("a", "an", "un", "uno")) { minute = x; take(CLOCK) } }
            if (minute < 0) BARE.find(s)?.let { m -> part(m.groupValues[3], m.groupValues[1].toInt(), m.groupValues[2].toInt())?.let { minute = it; take(BARE) } }
            if (minute < 0) PART_ONLY.find(s)?.let { m -> val w = m.groupValues[1].lowercase(); minute = if (w.startsWith("matt") || w == "morning") 540 else if (w == "sera" || w == "evening") 1200 else 900; take(PART_ONLY) }
            else take(PART_ONLY)
            if (minute < 0 && Regex("\\b(?:stasera|tonight)\\b", I).containsMatchIn(whole)) minute = 1200
            if (minute < 0 && Regex("\\b(?:stamattina|stamani|domattina)\\b", I).containsMatchIn(whole)) minute = 540
        }
        val timed = minute >= 0
        if (every > 0) { if (minute < 0) minute = if (hint >= 0) hint else 540
            if (nth != 0) want?.let { w -> var mth = today.withDayOfMonth(1); var d = Plan.nthDay(mth, w, nth); var k = 0
                while ((d.isBefore(today) || d == today && minute <= nowMin) && k++ < 24) { mth = mth.plusMonths(1); d = Plan.nthDay(mth, w, nth) }; day = d; want = null }
            val set = if (mask != 0) mask else want?.let { 1 shl (it.value - 1) } ?: 0
            if (set != 0) { var d = if (minute > nowMin) today else today.plusDays(1); while (set shr (d.dayOfWeek.value - 1) and 1 == 0) d = d.plusDays(1); day = d }
            if (every == 5 && day == null) { var d = if (minute > nowMin) today else today.plusDays(1); while (d.dayOfWeek.value > 5) d = d.plusDays(1); day = d } }
        if (day == null && minute >= 0 && minute <= nowMin) day = today.plusDays(1)       // "alle 8" said at noon is tomorrow
        if (minute < 0) minute = if (day == null || day == today) ((nowMin + 60 + 4) / 5 * 5).let { if (it >= 1440) { day = today.plusDays(1); 540 } else it } else 540
        var t = s; repeat(3) { t = TAIL.replace(EDGE.replace(SP.replace(t, " "), ""), "") }; t = HEAD.replace(t, "")
        span?.let { (n, u) -> val d0 = day ?: today; until = (if (u.startsWith("giorn") || u.startsWith("day")) d0.plusDays(n.toLong()) else if (u.startsWith("sett") || u.startsWith("week")) d0.plusWeeks(n.toLong()) else if (u.startsWith("mes") || u.startsWith("month")) d0.plusMonths(n.toLong()) else d0.plusYears(n.toLong())).minusDays(1) }
        val days = if (Integer.bitCount(mask) >= 2) mask else 0; val pace = if (every in setOf(1, 7, 30, 365)) step else 1; val which = if (every == 30) nth else 0
        if (every > 0 && skips.isNotEmpty()) { var d = day ?: today; var k = 0; while (d.toEpochDay() in skips && k++ < 60) d = Plan.after(d, every, days, pace, which); day = d }
        return Said(Txt.cap(t.trim()), day ?: today, minute, timed, every, if (Integer.bitCount(mask) >= 2) mask else 0, until?.toEpochDay() ?: 0, pace, which, skips.distinct().sorted())
    }
}
