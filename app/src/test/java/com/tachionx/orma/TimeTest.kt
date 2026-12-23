package com.tachionx.orma

import com.tachionx.orma.core.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

class TimeTest {
    private val parser = Parser(FoodBook(File("src/main/assets/foods.tsv").readText()))
    private val names = TaskNames(listOf(Task("w", "Lavoro"), Task("s", "Studio"), Task("l", "Lettura"), Task("m", "Musica"), Task("p", "Progetto Orma"), Task("g", "Palestra"), Task("c", "Caffè"), Task("x", "Archiviata", hidden = true)))
    private val namesEn = TaskNames(listOf(Task("w", "Work"), Task("r", "Reading"), Task("t", "Team meeting")))
    private val today = LocalDate.of(2026, 12, 23)          // a Wednesday
    private fun hm(m: Int) = "%d:%02d".format(m / 60, m % 60)
    private fun say(s: String, l: String = "it", now: Int = 18 * 60, n: TaskNames = if (l == "it") names else namesEn): String {
        val r = parser.parse(s, l, today, 78.0, emptyMap(), n, now); val o = ArrayList<String>()
        r.items.forEach { e -> o.add(when (e.kind) { Entry.TIME -> "${e.cat} " + (if (e.t > 0) hm((e.t - 1).toInt()) + "+" else "") + "${e.minutes}"; Entry.MONEY -> "€${e.amount}"; Entry.FOOD -> e.food + if (e.t > 0) "@" + hm((e.t - 1).toInt()) else ""; Entry.SPORT -> "${e.act} ${e.minutes}" + if (e.t > 0) "@" + hm((e.t - 1).toInt()) else ""; else -> e.kind }) }
        if (r.start.isNotEmpty()) o.add("start " + r.start.joinToString("+")); r.stop?.let { o.add("stop " + it.joinToString("+").ifEmpty { "all" }) }; if (r.at >= 0) o.add("at ${hm(r.at)}"); r.startSport?.let { o.add("sport $it") }; if (r.stopSport) o.add("stopsport")
        r.newTask?.let { o.add("new ${it.name} ${if (it.start >= 0) hm(it.start) else "-"} ${it.minutes} ${it.run}") }; if (r.dayOffset != 0) o.add("day ${r.dayOffset}"); if (r.unknown.isNotEmpty()) o.add("?" + r.unknown.joinToString(","))
        return o.joinToString("; ")
    }
    private fun check(l: String, vararg p: Pair<String, String>, n: TaskNames = if (l == "it") names else namesEn) { val bad = p.mapNotNull { (s, w) -> val g = say(s, l, n = n); if (g == w) null else "$s\n   want $w\n   got  $g" }; assertTrue("\n" + bad.joinToString("\n"), bad.isEmpty()) }

    @Test fun italian() = check("it",
        "lavoro dalle 9 alle 12" to "w 9:00+180", "ho lavorato dalle nove e mezza alle tredici" to "w 9:30+210", "lavoro dalle 9 e 15 alle 11 e 45" to "w 9:15+150",
        "ieri ho lavorato al progetto Orma dalle 14 alle 16:30" to "p 14:00+150; day -1", "lavoro dalle 9 alle 1" to "w 9:00+240", "studio dalle 22 alle 2" to "s 22:00+240",
        "ieri lavoro dalle 2 alle 4" to "w 14:00+120; day -1", "stasera lettura dalle 9 alle 11" to "l 21:00+120", "lavoro dalle 2 alle 4 di pomeriggio" to "w 14:00+120",
        "2 ore di lavoro" to "w 120", "studio un'ora e mezza" to "s 90", "lettura mezz'ora" to "l 30", "lettura tre quarti d'ora" to "l 45", "ho fatto 3 ore di studio" to "s 180", "lavoro 7,5 ore" to "w 450",
        "lavoro alle 9 per 2 ore" to "w 9:00+120", "lavoro dalle 9 e 15 per 2 ore" to "w 9:15+120", "studio 2 ore fino alle 12" to "s 10:00+120", "lavoro iniziato alle 9 e finito alle 12" to "w 9:00+180", "lavoro tra le 10 e le 12" to "w 10:00+120",
        "lunedì lavoro 8 ore" to "w 480; day -2", "il 15 dicembre lavoro dalle 9 alle 17" to "w 9:00+480; day -8", "15/12/2026 studio 2 ore" to "s 120; day -8", "il 20 ho studiato 2 ore" to "s 120; day -3", "primo dicembre lavoro 4 ore" to "w 240; day -22", "28 dicembre lavoro 1 ora" to "w 60; day -360",
        "lavoro e musica dalle 9 alle 12" to "w 9:00+180; m 9:00+180", "dalle 9 alle 12 lavoro e musica" to "w 9:00+180; m 9:00+180", "2 ore di lavoro e 1 ora di studio" to "w 120; s 60", "lavoro dalle 9 alle 12 e studio 45 minuti" to "w 9:00+180; s 45",
        "speso 12 euro di benzina e lavoro dalle 9 alle 12" to "€-1200; w 9:00+180", "lavoro 2 ore, mangiato una mela e corso 30 minuti" to "w 120; mela; corsa 30",
        "palestra 1 ora" to "g 60; pesi 60", "corso dalle 7 alle 7 e 45" to "corsa 45@7:00", "ho mangiato una pizza alle 13" to "pizza@13:00", "lavoro da mezzogiorno alle 3" to "w 12:00+180")
    @Test fun commands() = check("it",
        "inizia lavoro" to "start w", "avvia il timer lettura e musica" to "start l+m", "lavoro" to "start w", "ferma lavoro" to "stop w", "ferma tutto" to "stop all", "stop" to "stop all", "ho iniziato a lavorare alle 9" to "start w; at 9:00", "ho finito di lavorare alle 17" to "stop w; at 17:00",
        "inizia corsa" to "sport corsa", "inizia giardinaggio" to "new Giardinaggio - 0 true", "giardinaggio 2 ore" to "new Giardinaggio - 120 false", "riunione con Anna dalle 10 alle 11" to "new Riunione con Anna 10:00 60 false", "ieri ho dormito 7 ore" to "new Sonno - 420 false; day -1",
        "un caffè" to "caffe", "archiviata 2 ore" to "new Archiviata - 120 false")
    /** Long names, short forms, and the many ways to say start and stop. */
    @Test fun longNamesAndCommands() = check("it",
        "inizio training in clean room" to "start tc", "inizio lavoro in clean room" to "start lc", "inizio lavoro" to "start w", "inizio training" to "start tc", "inizio training cleanroom" to "start tc", "avvio training clean room" to "start tc",
        "fine training" to "stop tc", "finisco studio" to "stop s", "fine studio" to "stop s", "ho finito di studiare" to "stop s", "smetto di lavorare" to "stop w", "finisco lavoro in clean room alle 17" to "stop lc; at 17:00", "fermo tutto" to "stop all",
        "inizio studio" to "start s", "comincio a studiare" to "start s", "inizio lavoro adesso" to "start w", "inizio lavoro e studio" to "start w+s",
        "training clean room 2 ore" to "tc 120", "training 2 ore" to "tc 120", "ieri lavoro in clean room dalle 9 alle 11" to "lc 9:00+120; day -1", "lavoro 2 ore" to "w 120", "2 ore di training in clean room e 1 ora di lavoro" to "tc 120; w 60",
        "inizio palestra" to "sport pesi", "finisco palestra" to "stopsport", "fine corsa" to "stopsport", "inizio corso di inglese" to "new Corso di inglese - 0 true", "inizio lavoro in laboratorio" to "new Lavoro in laboratorio - 0 true",
        "inizio training in clean room fatti da me" to "new Training in clean room fatti da me - 0 true", "riunione in laboratorio 1 ora" to "new Riunione in laboratorio - 60 false",
        n = TaskNames(listOf(Task("w", "Lavoro"), Task("s", "Studio"), Task("tc", "Training in clean room"), Task("lc", "Lavoro in clean room"))))
    @Test fun newNamesKeepTheirLittleWords() = check("it", "inizio training in clean room" to "new Training in clean room - 0 true", "inizia giardinaggio" to "new Giardinaggio - 0 true", "inizio palestra" to "start g", "fine palestra" to "stop g")

    @Test fun english() = check("en",
        "work from 9 to 12:30" to "w 9:00+210", "I worked from 9am to 5pm" to "w 9:00+480", "yesterday team meeting from 2 to 3" to "t 14:00+60; day -1", "reading for an hour and a half" to "r 90", "work at half past nine for 2 hours" to "w 9:30+120",
        "start work" to "start w", "stop everything" to "stop all", "finished work" to "stop w", "start team meeting" to "start t", "stop meeting" to "stop t", "start gym" to "sport pesi", "on December 15 I worked 6 hours" to "w 360; day -8", "work from quarter past 9 to noon" to "w 9:15+165")

    @Test fun totalsAcrossMidnightAndInParallel() {
        val z = ZoneId.of("Europe/Rome"); fun t(d: Int, h: Int, m: Int = 0) = LocalDate.of(2026, 12, d).atTime(h, m).atZone(z).toInstant().toEpochMilli()
        val h = 3600000L
        val l = listOf(Entry(kind = Entry.TIME, cat = "w", t = t(22, 22), end = t(23, 2)), Entry(kind = Entry.TIME, cat = "m", t = t(23, 1), end = t(23, 3)), Entry(kind = Entry.TIME, cat = "w", t = t(23, 10)))
        val s = TimeStats.spans(l, t(23, 11, 30)); val a = TimeStats.at(LocalDate.of(2026, 12, 22), z); val b = TimeStats.at(LocalDate.of(2026, 12, 23), z); val c = TimeStats.at(LocalDate.of(2026, 12, 24), z)
        assertEquals(2 * h, TimeStats.sum(s, a, b)); assertEquals(5 * h + h / 2, TimeStats.sum(s, b, c)); assertEquals(4 * h + h / 2, TimeStats.union(s, b, c)); assertEquals(6 * h + h / 2, TimeStats.union(s, a, c))
        val m1 = TimeStats.at(LocalDate.of(2026, 3, 29), z); assertEquals(23 * h, TimeStats.at(LocalDate.of(2026, 3, 30), z) - m1)      // the day clocks go forward
    }
    @Test fun periodsFollowTheCalendar() {
        for (r in Range.values()) for (first in listOf(1, 27)) for (n in listOf(0L, 1, 6, 23, 60, 200, 357, 358, 800)) { val d = today.minusDays(n); val (a, b) = Periods.span(r, Periods.offset(r, d, today, first), today, first); assertTrue("$r $d $a $b", d >= a && d < b) }
        assertEquals(0, Periods.offset(Range.WEEK, today.plusDays(1), today))
    }
}
