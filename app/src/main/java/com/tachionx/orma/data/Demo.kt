package com.tachionx.orma.data

import com.tachionx.orma.core.*
import java.time.LocalDateTime
import kotlin.random.Random

/** Sample data for test builds, so screens can be checked full. Never reached from the app itself. */
object Demo {
    fun fill(lang: String) {
        Store.db.wipe(); Store.reload(); val r = Random(7); val today = Store.today(); val l = ArrayList<Entry>(); val st = ArrayList<HourSteps>(); val now = System.currentTimeMillis()
        Store.set(Settings(setUp = true, lang = lang, start = 320000, me = Me(age = 40, w = 80.0, target = 75.0)))
        fun add(e: Entry, d: LocalDateTime) { val t = d.atZone(Store.zone).toInstant().toEpochMilli(); if (t <= now) l.add(e.copy(t = t)) }
        fun eat(s: String, d: LocalDateTime) = Store.parser.parse(s, "it", today, 80.0).items.forEach { add(it, d) }
        val sp = listOf(Triple("alimentari", "Supermercato", 48), Triple("bar", "Pranzo", 13), Triple("bar", "Caffè", 2), Triple("carburante", "Benzina", 45), Triple("personale", "Cinema", 11), Triple("salute", "Farmacia", 14), Triple("vestiti", "Maglia", 32))
        for (i in 200 downTo 0) { val d = today.minusDays(i.toLong()); fun at(h: Int, m: Int = 0) = d.atTime(h, m)
            fun pay(c: String, n: String, a: Double, h: Int) = add(Entry(kind = Entry.MONEY, amount = -Math.round(a * 100), cat = c, note = n), at(h))
            when (d.dayOfMonth) { 27 -> add(Entry(kind = Entry.MONEY, amount = 215000, cat = Cats.INCOME, note = "Stipendio"), at(9)); 2 -> pay("casa_fissa", "Affitto", 620.0, 9); 5 -> pay("abbonamenti", "Netflix", 14.0, 9); 12 -> pay("utenze", "Bolletta luce", 90.0, 10) }
            repeat(r.nextInt(3)) { val s = sp[(r.nextDouble() * r.nextDouble() * sp.size).toInt()]; pay(s.first, s.second, s.third * (.7 + r.nextDouble() * .6), 7 + r.nextInt(13)) }
            eat(listOf("cappuccino e cornetto", "yogurt e muesli", "latte e cereali")[r.nextInt(3)], at(7, 30)); eat(listOf("pasta al pomodoro e insalata mista", "panino con prosciutto crudo e mozzarella", "150 g di pollo e riso", "pizza")[r.nextInt(4)], at(13)); eat(listOf("salmone e patate", "2 uova e spinaci, pane", "lenticchie e carote, pane", "risotto")[r.nextInt(4)], at(20)); if (r.nextInt(3) > 0) eat(listOf("mela", "banana", "30 g di mandorle", "gelato")[r.nextInt(4)], at(17))
            for (h in listOf(8, 13, 18)) if (at(h) <= LocalDateTime.now()) st.add(HourSteps(d.toEpochDay(), h, 1300 + r.nextInt(2400), 0))
            if (r.nextInt(5) == 0) { val a = listOf("bici", "nuoto", "corsa")[r.nextInt(3)]; add(Entry(kind = Entry.SPORT, act = a, minutes = 40, kcal = Math.round(Body.sport(a, 40.0, 0.0, 80.0)).toInt()), at(18, 45)) }
            if (i % 7 == 0) add(Entry(kind = Entry.WEIGHT, kg = Math.round((80 + i * .012 + r.nextDouble() * .6) * 10) / 10.0), at(7)) }
        Store.db.putBudget(today.minusDays(400).toEpochDay(), 165000); Store.db.tx { l.forEach { Store.db.put(it) }; st.forEach { Store.db.addSteps(it) } }; Store.reload()
    }
}
