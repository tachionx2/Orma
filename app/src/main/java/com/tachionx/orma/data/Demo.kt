package com.tachionx.orma.data

import com.tachionx.orma.core.*
import java.time.LocalDateTime
import kotlin.random.Random

/** Sample data for test builds, so screens can be checked full. Never reached from the app itself. */
object Demo {
    /** Runs the parts a finger cannot reach from a script and writes what happened to files/probe. */
    suspend fun probe(c: android.content.Context) {
        val d = java.io.File(c.filesDir, "probe").apply { mkdirs() }; val log = StringBuilder()
        fun step(n: String, f: () -> String) { log.append(n).append(": ").append(runCatching(f).getOrElse { "ERROR $it" }).append("\n") }
        val a = Store.today().withDayOfMonth(1); val r = Report("Test", a, a.plusMonths(1))
        step("pdf") { java.io.File(d, "t.pdf").outputStream().use { r.pdf(it) }; "ok" }; step("xlsx") { java.io.File(d, "t.xlsx").outputStream().use { r.xlsx(it) }; "ok" }
        val h = Report("Test", a, a.plusMonths(1), true); step("time pdf and xlsx") { java.io.File(d, "h.pdf").outputStream().use { h.pdf(it) }; java.io.File(d, "h.xlsx").outputStream().use { h.xlsx(it) }; "ok" }
        step("old database") { val n = "old.db"; c.deleteDatabase(n); c.openOrCreateDatabase(n, 0, null).use { q ->
            q.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, t INTEGER NOT NULL, amount INTEGER NOT NULL DEFAULT 0, cat TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '', food TEXT NOT NULL DEFAULT '', grams REAL NOT NULL DEFAULT 0, act TEXT NOT NULL DEFAULT '', minutes INTEGER NOT NULL DEFAULT 0, km REAL NOT NULL DEFAULT 0, kcal INTEGER NOT NULL DEFAULT 0, steps INTEGER NOT NULL DEFAULT 0, kg REAL NOT NULL DEFAULT 0, photo TEXT NOT NULL DEFAULT '')")
            q.execSQL("INSERT INTO entries(kind,t,amount,note) VALUES('money',1000,-1250,'Benzina')"); q.version = 1 }
            Db(c, n).use { o -> o.put(Task("a", "Lavoro")); o.put(Entry(kind = Entry.TIME, cat = "a", t = 5, end = 9)); o.entries().joinToString { "${it.kind} ${it.amount} ${it.note} ${it.end}" } + " " + o.tasks().map { it.name } } }
        fun state() = "${Store.tasks.size} tasks, ${Store.entries.filter { it.kind == Entry.TIME }.sumOf { it.end - it.t } / 60000} min, ${Store.entries.size} entries, ${Store.steps.size} hours, ${Store.budget().balance} balance, ${Store.budget().leftToday} left, ${Store.cats.size} cats"
        step("before") { state() }; step("restore") { Store.restore(Store.backup()); state() }; step("broken file") { runCatching { Store.restore("{\"app\":\"orma\",\"entries\":[]}") }.isFailure.toString() + ", " + state() }
        Store.set(Store.s.copy(trackSteps = true)); com.tachionx.orma.sys.Steps.subscribe(c); val n = runCatching { com.tachionx.orma.sys.Steps.sync(c) }
        step("steps") { "recorder answered $n, sensor ${com.tachionx.orma.sys.Steps.hasSensor(c)}" }
        val w = androidx.work.OneTimeWorkRequestBuilder<com.tachionx.orma.sys.Tick>().build(); val m = androidx.work.WorkManager.getInstance(c); m.enqueue(w); kotlinx.coroutines.delay(5000)
        val st = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { m.getWorkInfoById(w.id).get()?.state.toString() } }; step("background job") { st.toString() }
        java.io.File(d, "log.txt").writeText(log.toString())
    }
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
        val names = if (lang == "it") listOf("Lavoro", "Studio", "Musica", "Progetto Orma") else listOf("Work", "Study", "Music", "Orma project"); val ts = names.mapIndexed { i, n -> Task("t$i", n, i, i) }
        fun span(k: Int, d: java.time.LocalDate, h: Int, m: Int, min: Int) { val t = d.atTime(h, m).atZone(Store.zone).toInstant().toEpochMilli(); if (t + min * 60000L <= now) l.add(Entry(kind = Entry.TIME, cat = "t$k", t = t, end = t + min * 60000L)) }
        for (i in 200 downTo 0) { val d = today.minusDays(i.toLong()); if (d.dayOfWeek.value < 6) { span(0, d, 9, 0, 170 + r.nextInt(30)); span(0, d, 14, 0, 150 + r.nextInt(60)) }; if (r.nextInt(3) == 0) span(1, d, 18, 0, 40 + r.nextInt(50)); if (r.nextInt(3) == 0) span(2, d, 10, 30, 60); if (r.nextInt(5) == 0) span(3, d, 22, 30, 150) }
        ts.forEach { Store.db.put(it) }
        Store.db.putBudget(today.minusDays(400).toEpochDay(), 165000); Store.db.tx { l.forEach { Store.db.put(it) }; st.forEach { Store.db.addSteps(it) } }; Store.reload()
    }
}
