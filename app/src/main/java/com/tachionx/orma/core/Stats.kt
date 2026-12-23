package com.tachionx.orma.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.max

/** Everything that happened in one day, already summed. */
class Day {
    var income = 0L; var expense = 0L; var fixed = 0L
    var steps = 0; var fast = 0; var sessionSteps = 0; var sportMin = 0; var sportKcal = 0; var km = 0.0
    var food: DoubleArray? = null
    /** Steps walked inside a session are already in the session's calories, so they are not counted twice. */
    fun burn(u: Me): Double {
        val free = max(0, steps - sessionSteps)
        val quick = max(0, fast - sessionSteps).coerceAtMost(free)
        return sportKcal + Body.stepKcal(free, quick, u)
    }
    companion object { val EMPTY = Day() }
}

data class HourSteps(val day: Long, val hour: Int, val n: Int, val fast: Int)

class Budget(val balance: Long, val budget: Long, val perDay: Long, val today: Long, val leftToday: Long, val leftMonth: Long, val spent: Long, val fixed: Long, val fixedToday: Long, val daysLeft: Int, val from: LocalDate, val to: LocalDate)

class Ledger(entries: List<Entry>, steps: List<HourSteps>, private val foods: FoodBook, private val fixedCats: Set<String>, private val zone: ZoneId) {
    val days = HashMap<Long, Day>()
    init {
        for (e in entries) {
            val d = days.getOrPut(dateOf(e.t).toEpochDay()) { Day() }
            when (e.kind) {
                Entry.MONEY -> if (e.amount > 0) d.income += e.amount else { d.expense -= e.amount; if (e.cat in fixedCats) d.fixed -= e.amount }
                Entry.STEPS -> d.steps += e.steps
                Entry.SPORT -> { d.sportMin += e.minutes; d.sportKcal += e.kcal; d.sessionSteps += e.steps; if (e.steps == 0) d.km += e.km }
                Entry.FOOD -> foods[e.food]?.let { f -> val v = d.food ?: DoubleArray(N.SIZE).also { d.food = it }; for (i in 0 until N.SIZE) v[i] += f.v[i] * e.grams / 100 }
            }
        }
        for (s in steps) { val d = days.getOrPut(s.day) { Day() }; d.steps += s.n; d.fast += s.fast }
    }
    fun dateOf(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
    fun day(d: LocalDate): Day = days[d.toEpochDay()] ?: Day.EMPTY

    /** What can still be spent today: what the month has left, split over the days that remain. */
    fun budget(date: LocalDate, first: Int, start: Long, amountFor: (LocalDate) -> Long): Budget {
        val (a, b) = monthOf(date, first); val amount = amountFor(a)
        var fixed = 0L; var before = 0L
        var d = a; while (!d.isAfter(date)) { val x = day(d); fixed += x.fixed; if (d < date) before += x.expense - x.fixed; d = d.plusDays(1) }
        val now = day(date); val today = now.expense - now.fixed
        val k = date.toEpochDay(); var bal = start; for ((q, x) in days) if (q <= k) bal += x.income - x.expense
        val left = ChronoUnit.DAYS.between(date, b).toInt(); val per = max(0L, amount - fixed - before) / max(1, left)
        return Budget(bal, amount, per, today, per - today, amount - fixed - before - today, fixed + before + today, fixed, now.fixed, left, a, b)
    }

    companion object {
        fun monthOf(d: LocalDate, first: Int): Pair<LocalDate, LocalDate> {
            val m = if (d.dayOfMonth < first) d.minusMonths(1) else d; val a = m.withDayOfMonth(first.coerceIn(1, 28)); return a to a.plusMonths(1)
        }
    }
}

enum class Range { DAY, WEEK, MONTH, QUARTER, YEAR }
class Bucket(val a: LocalDate, val b: LocalDate, val hour: Int = -1)

object Periods {
    fun span(r: Range, off: Int, today: LocalDate, first: Int = 1): Pair<LocalDate, LocalDate> = when (r) {
        Range.DAY -> today.plusDays(off.toLong()).let { it to it.plusDays(1) }
        Range.WEEK -> today.with(DayOfWeek.MONDAY).plusWeeks(off.toLong()).let { it to it.plusWeeks(1) }
        Range.MONTH -> Ledger.monthOf(today, first).first.plusMonths(off.toLong()).let { it to it.plusMonths(1) }
        Range.QUARTER -> LocalDate.of(today.year, (today.monthValue - 1) / 3 * 3 + 1, 1).plusMonths(off * 3L).let { it to it.plusMonths(3) }
        Range.YEAR -> LocalDate.of(today.year + off, 1, 1).let { it to it.plusYears(1) }
    }
    /** How many periods back the one holding [d] is. */
    fun offset(r: Range, d: LocalDate, today: LocalDate, first: Int = 1): Int {
        val a = span(r, 0, today, first).first; val b = span(r, 0, d, first).first
        return when (r) { Range.DAY -> ChronoUnit.DAYS.between(a, b); Range.WEEK -> ChronoUnit.WEEKS.between(a, b); Range.MONTH -> ChronoUnit.MONTHS.between(a, b); Range.QUARTER -> ChronoUnit.MONTHS.between(a, b) / 3; Range.YEAR -> ChronoUnit.YEARS.between(a, b) }.toInt().coerceAtMost(0)
    }
    fun buckets(r: Range, a: LocalDate, b: LocalDate): List<Bucket> = when (r) {
        Range.DAY -> (0 until 24 step 3).map { Bucket(a, b, it) }
        Range.WEEK, Range.MONTH -> generateSequence(a) { it.plusDays(1) }.takeWhile { it < b }.map { Bucket(it, it.plusDays(1)) }.toList()
        Range.QUARTER -> generateSequence(a) { it.with(DayOfWeek.MONDAY).plusWeeks(1) }.takeWhile { it < b }.map { Bucket(it, minOf(it.with(DayOfWeek.MONDAY).plusWeeks(1), b)) }.toList()
        Range.YEAR -> (0L until 12L).map { Bucket(a.plusMonths(it), a.plusMonths(it + 1)) }
    }
    fun dates(a: LocalDate, b: LocalDate, today: LocalDate): List<LocalDate> = generateSequence(a) { it.plusDays(1) }.takeWhile { it < b && !it.isAfter(today) }.toList()
}

/** Reads the total from the text rows of a receipt. Pure text logic: the camera part only supplies rows. */
object Receipt {
    class Found(val cents: Long?, val shop: String, val date: LocalDate?)
    private val PRICE = Regex("(?<![\\d.,])(\\d{1,3}(?:[.\\s]\\d{3})*|\\d+)\\s?[.,]\\s?(\\d{2})(?![\\d%]|[.,]\\d)")
    private val BEST = Regex("totale complessivo|importo pagato|totale euro|tot\\.? complessivo|grand total|amount due|total due|te betalen|totaal|gesamt")
    private val TOTAL = Regex("\\btotale?\\b|\\btot\\b|\\bpagato\\b|\\bpagamento\\b|\\bimporto\\b|bancomat|\\bcarta\\b|amount")
    private val NOT = Regex("sub\\s?-?tot|subtotale|iva|vat|btw|sconto|discount|resto|change|punti|risparmi|contante consegnato|totale pezzi|articoli")
    private val DATE = Regex("(?<!\\d)(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{2}|\\d{4})(?!\\d)")
    private val JUNK = Regex("documento|commerciale|scontrino|p\\.?\\s?iva|partita|via |tel|receipt|www|\\d{4,}")
    fun read(rows: List<String>, today: LocalDate): Found {
        fun price(s: String): Long? = PRICE.findAll(s).lastOrNull()?.let { m -> (m.groupValues[1].filter { it.isDigit() } + m.groupValues[2]).toLongOrNull()?.takeIf { it in 1..99_999_999 } }
        val low = rows.map { Txt.norm(it) }
        fun near(i: Int) = price(rows[i]) ?: rows.getOrNull(i + 1)?.takeIf { r -> r.count { it.isLetter() } < 4 }?.let { price(it) }
        fun hit(r: Regex) = low.indices.filter { r.containsMatchIn(low[it]) && !NOT.containsMatchIn(low[it]) }.mapNotNull { near(it) }.maxOrNull()
        // Without a total line nothing is guessed: the user types the amount.
        val cents = hit(BEST) ?: hit(TOTAL)
        val shop = rows.take(5).firstOrNull { r -> r.count { it.isLetter() } >= 4 && !JUNK.containsMatchIn(Txt.norm(r)) }?.trim()?.take(40) ?: ""
        val date = rows.firstNotNullOfOrNull { r -> DATE.find(r)?.let { m -> runCatching { val y = m.groupValues[3].toInt(); LocalDate.of(if (y < 100) 2000 + y else y, m.groupValues[2].toInt(), m.groupValues[1].toInt()) }.getOrNull() } }
            ?.takeIf { !it.isAfter(today) && it.isAfter(today.minusYears(2)) }
        return Found(cents, shop.lowercase().split(' ').joinToString(" ") { Txt.cap(it) }, date)
    }
}
