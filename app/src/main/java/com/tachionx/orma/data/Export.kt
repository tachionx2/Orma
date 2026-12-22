package com.tachionx.orma.data

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.tachionx.orma.core.Entry
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** PDF and Excel of the transactions in a period. */
class Report(val title: String, val a: LocalDate, val b: LocalDate) {
    private val it = Store.s.lang == "it"
    private fun t(i: String, e: String) = if (it) i else e
    private val rows = Store.entries.filter { e -> e.kind == Entry.MONEY && Store.ledger().dateOf(e.t).let { it >= a && it < b } }.sortedBy { it.t }
    private val inc = rows.filter { it.amount > 0 }.sumOf { it.amount }; private val exp = -rows.filter { it.amount < 0 }.sumOf { it.amount }
    private val byCat = rows.filter { it.amount < 0 }.groupBy { it.cat }.map { (c, l) -> Store.catName(c) to -l.sumOf { it.amount } }.sortedByDescending { it.second }
    private val df = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private fun eur(c: Long) = (if (c < 0) "−" else "") + "€ " + String.format(if (it) java.util.Locale.ITALY else java.util.Locale.UK, "%,.2f", kotlin.math.abs(c) / 100.0)
    private fun day(e: Entry) = Store.ledger().dateOf(e.t).format(df)

    fun pdf(out: OutputStream) {
        val doc = PdfDocument(); val w = 595; val h = 842; val m = 44f; var n = 0; var y = 0f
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
        open(); txt("Orma", m, 22f, true); y += 22; txt("$title, ${a.format(df)} – ${b.minusDays(1).format(df)}", m, 11f, c = Color.DKGRAY); y += 30
        for ((k, v) in listOf(t("Entrate", "Income") to inc, t("Uscite", "Expenses") to -exp, t("Risultato", "Profit or loss") to inc - exp)) { txt(k, m, 12f); txt(eur(v), w - m, 12f, true, true); line(); y += 20 }
        y += 18; txt(t("Per categoria", "By category"), m, 14f, true); y += 20
        byCat.forEach { (c, v) -> need(18f); txt(c, m, 11f); txt(eur(v), w - m, 11f, right = true); line(); y += 18 }
        y += 18; need(40f); txt(t("Movimenti", "Transactions"), m, 14f, true); y += 20
        rows.forEach { e -> need(17f); txt(day(e), m, 10f, c = Color.DKGRAY); txt(e.note.ifEmpty { Store.catName(e.cat) }, m + 70, 10f, max = 200f); txt(Store.catName(e.cat), m + 280, 10f, c = Color.DKGRAY, max = 130f); txt(eur(e.amount), w - m, 10f, right = true); y += 17 }
        close(); doc.writeTo(out); doc.close()
    }

    fun xlsx(out: OutputStream) = ZipOutputStream(out).use { z ->
        fun f(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
        fun x(s: String) = s.filter { it >= ' ' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        val hd = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"; val ns = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"; val rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        fun s(v: String, b: Boolean = false) = "<c t=\"inlineStr\"${if (b) " s=\"1\"" else ""}><is><t>${x(v)}</t></is></c>"
        fun num(c: Long) = "<c s=\"2\"><v>${java.math.BigDecimal(c).movePointLeft(2).toPlainString()}</v></c>"
        fun date(e: Entry) = "<c s=\"3\"><v>${Store.ledger().dateOf(e.t).toEpochDay() + 25569}</v></c>"
        fun sheet(cols: String, r: List<String>) = "$hd<worksheet xmlns=\"$ns\"><cols>$cols</cols><sheetData>${r.joinToString("") { "<row>$it</row>" }}</sheetData></worksheet>"
        f("[Content_Types].xml", "$hd<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/><Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>")
        f("_rels/.rels", "$hd<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"$rel/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
        f("xl/workbook.xml", "$hd<workbook xmlns=\"$ns\" xmlns:r=\"$rel\"><sheets><sheet name=\"${t("Riepilogo", "Summary")}\" sheetId=\"1\" r:id=\"rId1\"/><sheet name=\"${t("Movimenti", "Transactions")}\" sheetId=\"2\" r:id=\"rId2\"/></sheets></workbook>")
        f("xl/_rels/workbook.xml.rels", "$hd<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"$rel/worksheet\" Target=\"worksheets/sheet1.xml\"/><Relationship Id=\"rId2\" Type=\"$rel/worksheet\" Target=\"worksheets/sheet2.xml\"/><Relationship Id=\"rId3\" Type=\"$rel/styles\" Target=\"styles.xml\"/></Relationships>")
        f("xl/styles.xml", "$hd<styleSheet xmlns=\"$ns\"><numFmts count=\"2\"><numFmt numFmtId=\"164\" formatCode=\"#,##0.00\"/><numFmt numFmtId=\"165\" formatCode=\"dd/mm/yyyy\"/></numFmts><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"4\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/><xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/><xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/><xf numFmtId=\"165\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/></cellXfs><cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>")
        f("xl/worksheets/sheet1.xml", sheet("<col min=\"1\" max=\"1\" width=\"34\" customWidth=\"1\"/><col min=\"2\" max=\"2\" width=\"16\" customWidth=\"1\"/>", listOf(s("Orma, $title", true), s("${a.format(df)} – ${b.minusDays(1).format(df)}"), "", s(t("Entrate", "Income")) + num(inc), s(t("Uscite", "Expenses")) + num(-exp), s(t("Risultato", "Profit or loss"), true) + num(inc - exp), "", s(t("Per categoria", "By category"), true)) + byCat.map { s(it.first) + num(it.second) }))
        f("xl/worksheets/sheet2.xml", sheet("<col min=\"1\" max=\"1\" width=\"13\" customWidth=\"1\"/><col min=\"2\" max=\"3\" width=\"32\" customWidth=\"1\"/><col min=\"4\" max=\"4\" width=\"14\" customWidth=\"1\"/>", listOf(s(t("Data", "Date"), true) + s(t("Descrizione", "Description"), true) + s(t("Categoria", "Category"), true) + s("€", true)) + rows.map { date(it) + s(it.note) + s(Store.catName(it.cat)) + num(it.amount) }))
    }
}
