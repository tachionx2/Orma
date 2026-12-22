package com.tachionx.orma

import com.tachionx.orma.core.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class CoreTest {
    private val book = FoodBook(File("src/main/assets/foods.tsv").readText())
    private val parser = Parser(book)
    private val today = LocalDate.of(2026, 12, 22)
    private val zone = ZoneId.of("Europe/Rome")
    private fun at(d: LocalDate, h: Int = 12) = d.atTime(LocalTime.of(h, 0)).atZone(zone).toInstant().toEpochMilli()
    private fun d(x: Double) = if (x == Math.floor(x)) x.toLong().toString() else x.toString()
    private fun show(e: Entry) = when (e.kind) {
        Entry.MONEY -> "m|${e.amount}|${e.cat}|${e.note}"; Entry.FOOD -> "f|${e.food}|${d(e.grams)}"
        Entry.SPORT -> "s|${e.act}|${e.minutes}|${d(e.km)}|${e.kcal}"; Entry.STEPS -> "p|${e.steps}"; else -> "w|${d(e.kg)}"
    }

    @Test fun phrases() {
        val bad = ArrayList<String>(); var n = 0
        javaClass.classLoader!!.getResource("golden.tsv")!!.readText().lines().filter { it.isNotBlank() }.forEach { l ->
            val c = l.split('\t'); val r = parser.parse(c[1], c[0], today, 78.0); n++
            val got = listOf(r.dayOffset.toString(), r.items.joinToString(" ; ", transform = ::show), r.unknown.joinToString(","))
            val want = listOf(if (r.items.isEmpty()) got[0] else c[2], c[3], c[4])
            if (got != want) bad.add("${c[1]}\n  want $want\n  got  $got")
        }
        assertTrue("$n phrases", n >= 95); assertEquals(bad.joinToString("\n"), 0, bad.size)
    }

    @Test fun nutrientsMatchUsda() {   // 120 g banana + 150 g salmon + 80 g bread + 100 g carrots, summed from the raw USDA file
        val r = parser.parse("ho mangiato una banana, 150 g di salmone, 80 g di pane e 100 g di carote", "it", today, 78.0)
        val v = Ledger(r.items.map { it.copy(t = at(today)) }, emptyList(), book, emptySet(), zone).day(today).food!!
        assertEquals(674.4, v[N.i("kcal")], 1.0); assertEquals(44.0, v[N.i("prot")], .3); assertEquals(942.1, v[N.i("A")], 3.0); assertEquals(19.6, v[N.i("D")], .2); assertEquals(1419.2, v[N.i("pot")], 3.0)
    }

    @Test fun budgetKeepsFixedCostsApart() {
        fun m(a: Long, c: String, day: Int) = Entry(kind = Entry.MONEY, amount = a, cat = c, t = at(LocalDate.of(2026, 12, day)))
        val l = Ledger(listOf(m(-60000, "casa_fissa", 2), m(-30000, "bar", 10), m(-1000, "bar", 22), m(-5000, "utenze", 22), m(210000, "entrata", 1)), emptyList(), book, setOf("casa_fissa", "utenze"), zone)
        val b = l.budget(today, 1, 100000) { 150000 }
        assertEquals(10, b.daysLeft); assertEquals(5500, b.perDay); assertEquals(1000, b.today); assertEquals(4500, b.leftToday)
        assertEquals(54000, b.leftMonth); assertEquals(100000 + 210000 - 96000L, b.balance); assertEquals(5000, b.fixedToday)
        val c = l.budget(today, 15, 0) { 100000 }; assertEquals(LocalDate.of(2026, 12, 15), c.from); assertEquals(24, c.daysLeft)
    }

    @Test fun periodsCoverEveryDayOnce() {
        for (r in Range.values()) for (off in -5..0) for (first in listOf(1, 27)) {
            val (a, b) = Periods.span(r, off, today, first); val k = Periods.buckets(r, a, b)
            if (r != Range.DAY) { assertEquals(a, k.first().a); assertEquals(b, k.last().b); k.zipWithNext().forEach { (x, y) -> assertEquals(x.b, y.a) } } else assertEquals(8, k.size)
        }
    }

    @Test fun goalsStaySafe() {
        val u = Me(w = 82.0, h = 178.0, age = 44, target = 76.0); val g = Body.goal(u)
        assertEquals(1717.5, Body.bmr(u), .01); assertEquals(1717.5, g.kcal, .01); assertTrue(g.slowed); assertEquals(20, g.weeks)
        assertEquals(Body.minWeight(u), Body.goal(u.copy(target = 40.0)).target, .001); assertEquals(1200.0, Body.goal(u.copy(mode = "fixed", fixedKcal = 600)).kcal, .0)
        assertEquals(302.9, Body.stepKcal(10000, 0, u), .2); assertTrue(Body.stepKcal(1000, 1000, u) > Body.stepKcal(1000, 0, u) * 2)
    }

    @Test fun sessionStepsAreNotCountedTwice() {
        val u = Me(); val run = Entry(kind = Entry.SPORT, act = "corsa", minutes = 30, kcal = 300, steps = 4000, km = 4.0, t = at(today))
        val x = Ledger(listOf(run), listOf(HourSteps(today.toEpochDay(), 12, 6000, 4000)), book, emptySet(), zone).day(today)
        assertEquals(300 + Body.stepKcal(2000, 0, u), x.burn(u), .01)
    }

    @Test fun receipts() {
        val r = Receipt.read(listOf("CONAD CITY SRL", "Via Roma 12", "P.IVA 01234567890", "DOCUMENTO COMMERCIALE", "PANE 1,20", "LATTE 1,59", "SUBTOTALE 2,79", "TOTALE COMPLESSIVO 12,79", "di cui IVA 0,51", "Contante 20,00", "Resto 7,21", "21/12/2026 18:32"), today)
        assertEquals(1279L, r.cents); assertEquals("Conad City Srl", r.shop); assertEquals(LocalDate.of(2026, 12, 21), r.date)
        assertEquals(123450L, Receipt.read(listOf("Officina Rossi", "Totale euro", "1.234,50"), today).cents)
        assertEquals(850L, Receipt.read(listOf("Blue Cafe", "Coffee 3.50", "Cake 5.00", "Subtotal 8.50", "Total 8.50"), today).cents)
        assertNull(Receipt.read(listOf("Appunti", "3,50", "2,10"), today).cents)
    }

    @Test fun customFoodIsUnderstood() {
        val b = FoodBook(File("src/main/assets/foods.tsv").readText()); val p = Parser(b)
        assertTrue(p.parse("mangiato una zuppetta", "it", today, 70.0).items.isEmpty())
        b.setCustom(listOf(Food("c:1", listOf("zuppetta"), listOf("zuppetta"), "Zuppetta", "Zuppetta", 80.0, 80.0, 80.0, DoubleArray(N.SIZE) { 1.0 }, "c")))
        assertEquals("c:1", p.parse("mangiato una zuppetta", "it", today, 70.0).items.single().food)
    }

    @Test fun usdaListLoads() { val l = File("src/main/assets/usda.tsv").readLines(); assertTrue(l.size > 8000); l.forEach { FoodBook.usda(it) } }
}
