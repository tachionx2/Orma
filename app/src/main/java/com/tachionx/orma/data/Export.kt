package com.tachionx.orma.data

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.tachionx.orma.core.*
import com.tachionx.orma.ui.nut
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** PDF and Excel of a period: one section, or all of them in a single report. Reports are for reading; the copy in Backup is for moving data. */
class Report(val title: String, val a: LocalDate, val b: LocalDate, what: String = MONEY) {
    companion object { const val MONEY = "money"; const val FOOD = "food"; const val MOVE = "move"; const val TIME = "time"; const val ALL = "all" }

    /** [f] is the Excel style: 0 text, 2 two decimals, 3 date, 4 whole number, 5 percent, 6 one decimal. */
    private class Cell(val s: String, val n: Double? = null, val f: Int = 0)
    /** [w] are the column widths as parts of the page; [brief] tables sit on the summary sheet. */
    private class Table(val name: String, val head: List<String>, val w: List<Float>, val rows: List<List<Cell>>, val brief: Boolean = false)
    private class Part(val name: String, val sums: List<Pair<String, Cell>>, val tables: List<Table>)

    private val it = Store.s.lang == "it"; private val loc: Locale = if (it) Locale.ITALY else Locale.UK
    private fun t(i: String, e: String) = if (it) i else e
    private val z = Store.zone; private val today = Store.today(); private val led = Store.ledger(); private val me = Store.s.me
    private val df = DateTimeFormatter.ofPattern("dd/MM/yyyy"); private val hm = DateTimeFormatter.ofPattern("HH:mm")
    private fun inside(e: Entry) = led.dateOf(e.t).let { it >= a && it < b }

    private fun txt(s: String) = Cell(s)
    private fun num(x: Double, d: Int = 0) = Cell(String.format(loc, "%,.${d}f", x), x, if (d == 0) 4 else if (d == 1) 6 else 2)
    private fun eur(c: Long) = Cell((if (c < 0) "−" else "") + "€ " + String.format(loc, "%,.2f", abs(c) / 100.0), c / 100.0, 2)
    private fun hrs(ms: Long) = Cell((ms / 60000).let { "${it / 60}h ${"%02d".format(it % 60)}m" }, Math.round(ms / 360.0) / 10000.0, 2)
    private fun pct(x: Double) = Cell(String.format(loc, "%.0f%%", x * 100), x, 5)
    private fun day(d: LocalDate) = Cell(d.format(df), d.toEpochDay() + 25569.0, 3)
    private fun ref(x: Double) = String.format(loc, if (x < 20 && x % 1 != 0.0) "%.1f" else "%.0f", x)

    private val parts: List<Part> = when (what) { FOOD -> listOf(food()); MOVE -> listOf(move()); TIME -> listOf(time()); ALL -> listOf(money(), food(), move(), time()); else -> listOf(money()) }

    private fun money(): Part {
        val l = Store.entries.filter { it.kind == Entry.MONEY && inside(it) }.sortedBy { it.t }
        val inc = l.sumOf { max(0L, it.amount) }; val exp = -l.sumOf { min(0L, it.amount) }
        val by = l.filter { it.amount < 0 }.groupBy { it.cat }.map { (c, x) -> Store.catName(c) to -x.sumOf { it.amount } }.sortedByDescending { it.second }
        return Part(t("Soldi", "Money"), listOf(t("Entrate", "Income") to eur(inc), t("Uscite", "Expenses") to eur(-exp), t("Risultato", "Profit or loss") to eur(inc - exp)), listOf(
            Table(t("Per categoria", "By category"), listOf(t("Categoria", "Category"), "€", "%"), listOf(.6f, .25f, .15f), by.map { (c, v) -> listOf(txt(c), eur(v), pct(v.toDouble() / max(1L, exp))) }, true),
            Table(t("Movimenti", "Transactions"), listOf(t("Data", "Date"), t("Descrizione", "Description"), t("Categoria", "Category"), "€"), listOf(.15f, .4f, .27f, .18f), l.map { e -> listOf(day(led.dateOf(e.t)), txt(e.note.ifEmpty { Store.catName(e.cat) }), txt(Store.catName(e.cat)), eur(e.amount)) })))
    }

    private fun time(): Part {
        val from = TimeStats.at(a, z); val to = TimeStats.at(b, z); val now = System.currentTimeMillis()
        val l = Store.entries.filter { e -> e.kind == Entry.TIME && e.t < to && (if (e.end == 0L) now else e.end) > from }.sortedBy { it.t }
        class Line(val d: LocalDate, val span: String, val task: String, val ms: Long)
        fun h(q: Long) = Instant.ofEpochMilli(q).atZone(z).format(hm)
        val rows = l.map { e -> val x = max(e.t, from); val y = min(if (e.end == 0L) now else e.end, to); Line(led.dateOf(x), h(x) + "–" + h(y), Store.task(e.cat)?.name ?: "?", y - x) }
        val sum = rows.sumOf { it.ms }; val by = rows.groupBy { it.task }.map { (k, x) -> k to x.sumOf { it.ms } }.sortedByDescending { it.second }
        return Part(t("Tempo", "Time"), listOf(t("Somma delle attività", "Sum of activities") to hrs(sum), t("Tempo reale", "Real time") to hrs(TimeStats.union(TimeStats.spans(l, now), from, to))), listOf(
            Table(t("Per attività", "By activity"), listOf(t("Attività", "Activity"), t("Ore", "Hours"), "%"), listOf(.6f, .25f, .15f), by.map { (k, v) -> listOf(txt(k), hrs(v), pct(v.toDouble() / max(1L, sum))) }, true),
            Table(t("Registrazioni", "Entries"), listOf(t("Data", "Date"), t("Orario", "Time"), t("Attività", "Activity"), t("Ore", "Hours")), listOf(.15f, .2f, .47f, .18f), rows.map { listOf(day(it.d), txt(it.span), txt(it.task), hrs(it.ms)) })))
    }

    private fun food(): Part {
        // as on screen: the mean of the days with something logged, leaving out today while it is still open
        val days = Periods.dates(a, b, today).filter { led.day(it).food != null }; val used = if (days.size > 1) days.filter { it != today } else days
        val m = DoubleArray(N.SIZE); used.forEach { d -> val x = led.day(d).food!!; for (i in m.indices) m[i] += x[i] / used.size }
        fun g(k: String) = m[N.i(k)] + if (k == "B3") m[N.i("prot")] * .17 else 0.0
        val goal = Body.goal(me); val need = Body.need(me, goal.kcal); val kc = max(1.0, m[0]); val micro = setOf("A", "D", "K", "fol", "B12")
        val nutr = ArrayList<List<Cell>>(); fun row(name: String, v: Double, r: String, p: Double) { nutr.add(listOf(txt(name), num(v, 1), txt(r), pct(p))) }
        if (used.isNotEmpty()) {
            row(nut("prot") + ", g", g("prot"), ref(need.prot), g("prot") / need.prot)
            row(nut("carb") + ", g", g("carb"), t("45–60% delle kcal", "45–60% of kcal"), g("carb") * 4 / kc); row(nut("fat") + ", g", g("fat"), t("20–35% delle kcal", "20–35% of kcal"), g("fat") * 9 / kc)
            row(nut("fib") + ", g", g("fib"), "25", g("fib") / 25)
            for ((k, x) in need.max) row(nut(k) + if (k == "na") ", mg" else ", g", g(k), "max " + ref(x), g(k) / x)
            for ((k, x) in need.min) row(nut(k) + if (k in micro) ", µg" else ", mg", g(k), ref(x), g(k) / x)
        }
        val eaten = Store.entries.filter { it.kind == Entry.FOOD && inside(it) }.sortedBy { it.t }; val weight = Store.entries.filter { it.kind == Entry.WEIGHT && inside(it) }.sortedBy { it.t }
        fun v(d: LocalDate, k: String) = led.day(d).food!![N.i(k)]
        return Part(t("Cibo", "Food"), listOf(t("Giorni registrati", "Days logged") to num(days.size.toDouble()), t("Calorie medie al giorno", "Average calories a day") to num(m[0]), t("Obiettivo, kcal al giorno", "Goal, kcal a day") to num(goal.kcal)), listOf(
            Table(t("Nutrienti, media al giorno", "Nutrients, daily average"), listOf(t("Nutriente", "Nutrient"), t("Media", "Average"), t("Riferimento", "Reference"), "%"), listOf(.42f, .18f, .25f, .15f), nutr, true),
            Table(t("Cibo per giorno", "Food by day"), listOf(t("Data", "Date"), "kcal", t("Proteine g", "Protein g"), t("Carboidrati g", "Carbs g"), t("Grassi g", "Fat g"), t("Fibre g", "Fibre g")), listOf(.2f, .16f, .16f, .16f, .16f, .16f), days.map { d -> listOf(day(d), num(v(d, "kcal")), num(v(d, "prot"), 1), num(v(d, "carb"), 1), num(v(d, "fat"), 1), num(v(d, "fib"), 1)) }),
            Table(t("Mangiato", "Eaten"), listOf(t("Data", "Date"), t("Alimento", "Food"), "g", "kcal"), listOf(.15f, .53f, .14f, .18f), eaten.map { e -> val f = Store.foods[e.food]; listOf(day(led.dateOf(e.t)), txt(f?.name(Store.s.lang) ?: "?"), num(e.grams), num((f?.v?.get(0) ?: 0.0) * e.grams / 100)) }),
            Table(t("Peso", "Weight"), listOf(t("Data", "Date"), "kg"), listOf(.2f, .16f), weight.map { listOf(day(led.dateOf(it.t)), num(it.kg, 1)) })))
    }

    private fun move(): Part {
        val ds = Periods.dates(a, b, today).map { it to led.day(it) }; val steps = ds.sumOf { it.second.steps }; val walked = ds.count { it.second.steps > 0 }
        val l = Store.entries.filter { it.kind == Entry.SPORT && inside(it) }.sortedBy { it.t }; val mins = l.sumOf { it.minutes }
        fun name(id: String) = Body.act(id)?.name(Store.s.lang) ?: id
        fun km(d: Day) = Body.stepKm(d.steps, d.fast, me) + d.km
        val by = l.groupBy { it.act }.map { (k, x) -> Triple(name(k), x.sumOf { it.minutes }, x.sumOf { it.kcal }) }.sortedByDescending { it.second }
        return Part(t("Movimento", "Movement"), listOf(t("Passi", "Steps") to num(steps.toDouble()), t("Media nei giorni con passi", "Average on days with steps") to num(if (walked > 0) steps.toDouble() / walked else 0.0), t("Chilometri", "Kilometres") to num(ds.sumOf { km(it.second) }, 1),
            t("kcal attive", "Active kcal") to num(ds.sumOf { it.second.burn(me) }), t("Minuti di sport", "Minutes of sport") to num(mins.toDouble())), listOf(
            Table(t("Sport", "Sport"), listOf(t("Attività", "Activity"), t("Minuti", "Minutes"), "%", "kcal"), listOf(.45f, .2f, .15f, .2f), by.map { (n, mn, kc) -> listOf(txt(n), num(mn.toDouble()), pct(mn.toDouble() / max(1, mins)), num(kc.toDouble())) }, true),
            Table(t("Movimento per giorno", "Movement by day"), listOf(t("Data", "Date"), t("Passi", "Steps"), "km", t("kcal attive", "Active kcal"), t("Minuti sport", "Sport min")), listOf(.2f, .2f, .2f, .2f, .2f), ds.filter { it.second.steps > 0 || it.second.sportMin > 0 }.map { (d, x) -> listOf(day(d), num(x.steps.toDouble()), num(km(x), 1), num(x.burn(me)), num(x.sportMin.toDouble())) }),
            Table(t("Sessioni", "Sessions"), listOf(t("Data", "Date"), t("Attività", "Activity"), "min", "km", "kcal"), listOf(.15f, .4f, .15f, .15f, .15f), l.map { e -> listOf(day(led.dateOf(e.t)), txt(name(e.act)), num(e.minutes.toDouble()), num(e.km, 1), num(e.kcal.toDouble())) })))
    }

    private val period = "${a.format(df)} – ${b.minusDays(1).format(df)}"

    fun pdf(out: OutputStream) {
        val doc = PdfDocument(); val w = 595; val h = 842; val m = 44f; val cw = w - 2 * m; var n = 0; var y = 0f
        val p = Paint(Paint.ANTI_ALIAS_FLAG); lateinit var page: PdfDocument.Page
        val bold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        fun open() { n++; page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, n).create()); y = m + 14 }
        fun close() { p.typeface = Typeface.SANS_SERIF; p.textSize = 9f; p.color = Color.GRAY; p.textAlign = Paint.Align.RIGHT; page.canvas.drawText("Orma, ${t("pagina", "page")} $n", w - m, h - 24f, p); doc.finishPage(page) }
        fun need(k: Float) { if (y + k > h - 50) { close(); open() } }
        fun txt(s: String, x: Float, size: Float, b: Boolean = false, right: Boolean = false, c: Int = Color.BLACK, max: Float = 0f) {
            p.typeface = if (b) bold else Typeface.SANS_SERIF; p.textSize = size; p.color = c; p.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
            var q = s; if (max > 0) while (q.length > 1 && p.measureText(q) > max) q = q.dropLast(2) + "…"
            page.canvas.drawText(q, x, y, p)
        }
        fun line() { p.color = Color.LTGRAY; page.canvas.drawLine(m, y + 5, w - m, y + 5, p) }
        open(); txt("Orma", m, 22f, true); y += 22; txt("$title, $period", m, 11f, c = Color.DKGRAY); y += 10
        for (part in parts) {
            y += 26; need(90f); txt(part.name, m, 17f, true); y += 24
            for ((k, v) in part.sums) { txt(k, m, 12f); txt(v.s, w - m, 12f, true, true); line(); y += 20 }
            for (tb in part.tables) {
                if (tb.rows.isEmpty()) continue
                val right = tb.rows[0].map { it.n != null && it.f != 3 }       // numbers line up on the right
                fun row(cells: List<String>, size: Float, b: Boolean, c: Int) { var x = m; cells.forEachIndexed { i, s -> val cwi = tb.w[i] * cw; val gap = if (i > 0 && right[i - 1]) 12f else 0f; if (right[i]) txt(s, x + cwi, size, b, true, c) else txt(s, x + gap, size, b, false, c, cwi - 6 - gap); x += cwi } }
                y += 18; need(64f); txt(tb.name, m, 13f, true); y += 18; row(tb.head, 9f, true, Color.DKGRAY); line(); y += 16
                tb.rows.forEach { r -> need(16f); row(r.map { it.s }, 10f, false, Color.BLACK); y += 15 }
            }
        }
        close(); doc.writeTo(out); doc.close()
    }

    fun xlsx(out: OutputStream) = ZipOutputStream(out).use { zp ->
        fun f(n: String, s: String) { zp.putNextEntry(ZipEntry(n)); zp.write(s.toByteArray()); zp.closeEntry() }
        fun x(s: String) = s.filter { it >= ' ' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        val hd = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"; val ns = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"; val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        fun s(v: String, b: Boolean = false) = "<c t=\"inlineStr\"${if (b) " s=\"1\"" else ""}><is><t>${x(v)}</t></is></c>"
        fun c(v: Cell): String { val q = v.n; return if (q == null || q.isNaN() || q.isInfinite()) s(v.s) else "<c s=\"${v.f}\"><v>${java.math.BigDecimal(q).setScale(6, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()}</v></c>" }
        fun cols(l: List<Int>) = l.mapIndexed { i, q -> "<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$q\" customWidth=\"1\"/>" }.joinToString("")
        fun sheet(cols: String, r: List<String>) = "$hd<worksheet xmlns=\"$ns\"><cols>$cols</cols><sheetData>${r.joinToString("") { "<row>$it</row>" }}</sheetData></worksheet>"
        val big = parts.flatMap { it.tables }.filter { !it.brief && it.rows.isNotEmpty() }; val names = listOf(t("Riepilogo", "Summary")) + big.map { it.name.take(31) }
        f("[Content_Types].xml", "$hd<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" + names.indices.joinToString("") { "<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" } + "</Types>")
        f("_rels/.rels", "$hd<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"$rel/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
        f("xl/workbook.xml", "$hd<workbook xmlns=\"$ns\" xmlns:r=\"$rel\"><sheets>" + names.mapIndexed { i, n -> "<sheet name=\"${x(n)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>" }.joinToString("") + "</sheets></workbook>")
        f("xl/_rels/workbook.xml.rels", "$hd<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" + names.indices.joinToString("") { "<Relationship Id=\"rId${it + 1}\" Type=\"$rel/worksheet\" Target=\"worksheets/sheet${it + 1}.xml\"/>" } + "<Relationship Id=\"rId${names.size + 1}\" Type=\"$rel/styles\" Target=\"styles.xml\"/></Relationships>")
        fun xf(fmt: Int, font: Int = 0) = "<xf numFmtId=\"$fmt\" fontId=\"$font\" fillId=\"0\" borderId=\"0\" xfId=\"0\"${if (fmt > 0) " applyNumberFormat=\"1\"" else ""}${if (font > 0) " applyFont=\"1\"" else ""}/>"
        f("xl/styles.xml", "$hd<styleSheet xmlns=\"$ns\"><numFmts count=\"3\"><numFmt numFmtId=\"164\" formatCode=\"#,##0.00\"/><numFmt numFmtId=\"165\" formatCode=\"dd/mm/yyyy\"/><numFmt numFmtId=\"166\" formatCode=\"#,##0.0\"/></numFmts><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"7\">${xf(0)}${xf(0, 1)}${xf(164)}${xf(165)}${xf(3)}${xf(9)}${xf(166)}</cellXfs><cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>")
        val first = arrayListOf(s("Orma, $title", true), s(period))
        for (part in parts) {
            first += ""; first += s(part.name, true); part.sums.forEach { (k, v) -> first += s(k) + c(v) }
            part.tables.filter { it.brief && it.rows.isNotEmpty() }.forEach { tb -> first += ""; first += tb.head.joinToString("") { s(it, true) }; tb.rows.forEach { r -> first += r.joinToString("") { c(it) } } }
        }
        f("xl/worksheets/sheet1.xml", sheet(cols(listOf(38, 16, 20, 12)), first))
        big.forEachIndexed { i, tb -> f("xl/worksheets/sheet${i + 2}.xml", sheet(cols(tb.w.map { max(11, (it * 95).toInt()) }), listOf(tb.head.joinToString("") { s(it, true) }) + tb.rows.map { r -> r.joinToString("") { c(it) } })) }
    }
}
