package com.tachionx.orma.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tachionx.orma.core.*
import com.tachionx.orma.data.Store
import com.tachionx.orma.sys.Alerts
import com.tachionx.orma.sys.Steps
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.max

class Nav {
    var tab by mutableIntStateOf(0); var range by mutableStateOf(Range.WEEK); var off by mutableIntStateOf(0); var sel by mutableIntStateOf(-1); var net by mutableStateOf(false)
    fun go(t: Int) { tab = t; off = 0; sel = -1 }
    /** Changes the kind of period and stays on the same date. */
    fun show(r: Range, date: java.time.LocalDate, first: Int) { range = r; off = Periods.offset(r, date, Store.today(), first); sel = -1 }
}
internal val pad = Modifier.padding(horizontal = 20.dp)

/**
 * Upright: one list, as always. A phone held sideways: the coloured field of the section stays on the left and the rest scrolls beside it.
 */
@Composable internal fun Panes(content: LazyListScope.() -> Unit) {
    if (!wide) LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp), content = content)
    else Row(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(.46f).fillMaxHeight()) { Part(this, true).content() }
        LazyColumn(Modifier.weight(.54f).fillMaxHeight(), contentPadding = PaddingValues(bottom = 24.dp)) { Part(this, false).content() }
    }
}
/** Passes on either the first item of a list or all the others. */
private class Part(val to: LazyListScope, val head: Boolean) : LazyListScope {
    private var n = 0
    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) { if ((n++ == 0) == head) to.item(key, contentType, content) }
    override fun items(count: Int, key: ((index: Int) -> Any)?, contentType: (index: Int) -> Any?, itemContent: @Composable LazyItemScope.(index: Int) -> Unit) { n++; if (!head) to.items(count, key, contentType, itemContent) }
    @ExperimentalFoundationApi override fun stickyHeader(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) { if ((n++ == 0) == head) to.item(key, contentType, content) }
}
/** How tightly the four cards of Today are set: the size of the number and the padding above and below. */
private val BAND = listOf(38 to 10, 34 to 8, 30 to 6, 27 to 5, 24 to 4)
private val LocalBand = compositionLocalOf { 0 }
/** The loosest setting at which the four cards, the heading under them and its two lines of help fit in [room] dp without scrolling. */
private fun bandFor(room: Float, font: Float): Int { for (i in BAND.indices) { val (n, p) = BAND[i]; val line = if (i >= 2) 19f else 22f
    val card = (2 * line + n * 1.22f) * font + 12 + 2 * p + 2 * (if (i >= 2) 4 else 5); if (4 * card + (26 + 44) * font + 14 + 8 + 10 <= room) return i }
    return BAND.lastIndex }
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Band(c: Color, label: String, over: Boolean, big: String, unit: String, sub: String, part: Double, on: () -> Unit) = Column(Modifier.padding(12.dp, (if (LocalBand.current >= 2) 4 else 5).dp).fillMaxWidth().shadow(if (pal.dark) 0.dp else 10.dp, RoundedCornerShape(24.dp), clip = false, ambientColor = c, spotColor = c).clip(RoundedCornerShape(24.dp)).field(c).clickable(role = Role.Button, onClick = on).padding(18.dp, BAND[LocalBand.current].second.dp)) {
    val big0 = BAND[LocalBand.current].first; val small = if (LocalBand.current >= 2) 14 else 16
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { T(label, size = small); if (over) Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White).padding(10.dp, 2.dp)) { T(tr("Oltre il limite", "Over the limit"), size = 14, w = FontWeight.SemiBold, c = Color(0xFF141413), lines = 1) } }
        Row(verticalAlignment = Alignment.Bottom) { T(big, size = big0, w = FontWeight.Bold, lines = 1); if (unit.isNotEmpty()) T(unit, Modifier.padding(start = 8.dp, bottom = (big0 / 8).dp), big0 / 2 + 1, FontWeight.Bold) }
        T(sub, size = small)
        if (part >= 0) Box(Modifier.padding(top = (if (LocalBand.current >= 2) 5 else 7).dp).fillMaxWidth().height(5.dp).clip(CircleShape).background(Color.White.copy(.25f))) { Box(Modifier.fillMaxWidth(part.coerceIn(0.0, 1.0).toFloat()).fillMaxHeight().clip(CircleShape).background(Color.White)) }
    }
}

@Composable fun Today(nav: Nav, open: (List<Long>) -> Unit, backup: () -> Unit) {
    val d0 = Store.today(); val b = Store.budget(d0); val d = Store.ledger().day(d0); val me = Store.s.me; val steps = d.steps + Steps.live
    val burn = d.burn(me) + Body.stepKcal(Steps.live, 0, me); val g = Body.goal(me).kcal; val eaten = d.food?.get(0) ?: 0.0; val most = g + if (Store.s.addBurned) burn else 0.0; val left = most - eaten
    val list = remember(Store.rev, d0) { Store.entries.filter { Store.ledger().dateOf(it.t) == d0 || it.kind == Entry.TIME && it.end == 0L } }
    BoxWithConstraints(Modifier.fillMaxSize()) { val side = wide; val level = if (side) 2 else bandFor(maxHeight.value, LocalDensity.current.fontScale)
    CompositionLocalProvider(LocalBand provides level) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        val c1: @Composable () -> Unit = { if (b.budget > 0) Band(pal.money, tr("Puoi ancora spendere oggi", "You can still spend today"), b.leftToday < 0, Fmt.eur(b.leftToday), "", tr("${Fmt.eur0(b.leftMonth.toDouble())} di budget per ${b.daysLeft} giorni. Saldo ${Fmt.eur0(b.balance.toDouble())}", "${Fmt.eur0(b.leftMonth.toDouble())} of budget for ${b.daysLeft} days. Balance ${Fmt.eur0(b.balance.toDouble())}"), if (b.perDay > 0) b.today.toDouble() / b.perDay else 1.0) { nav.go(1) }
            else Band(pal.money, tr("Speso oggi", "Spent today"), false, Fmt.eur(d.expense), "", tr("Saldo ${Fmt.eur0(b.balance.toDouble())}. Imposta un budget per avere un limite.", "Balance ${Fmt.eur0(b.balance.toDouble())}. Set a budget to get a limit."), 0.0) { nav.go(1) } }
        val c2: @Composable () -> Unit = { Band(pal.food, tr("Puoi ancora mangiare oggi", "You can still eat today"), left < 0, (if (left <= -.5) "−" else "") + Fmt.n(kotlin.math.abs(left)), "kcal", tr("${Fmt.n(eaten)} mangiate, ${Fmt.n(burn)} bruciate muovendoti", "${Fmt.n(eaten)} eaten, ${Fmt.n(burn)} burned by moving"), eaten / max(1.0, most)) { nav.go(2) } }
        val c3: @Composable () -> Unit = { Band(pal.move, tr("Passi di oggi", "Steps today"), false, Fmt.n(steps.toDouble()), "", "${Fmt.n(Body.stepKm(steps, d.fast, me), 1)} km, " + tr("obiettivo ", "goal ") + Fmt.n(Store.s.stepGoal.toDouble()), steps.toDouble() / max(1, Store.s.stepGoal)) { nav.go(3) } }
        val c4: @Composable () -> Unit = { val run = Store.running; val now = ticking(run.isNotEmpty()); val z = Store.zone; val sp = remember(Store.rev, now / 1000) { TimeStats.spans(Store.entries, now) }; val a = TimeStats.at(d0, z)
            Band(pal.time, tr("Tempo di oggi", "Time today"), false, Fmt.dur(TimeStats.sum(sp, a, TimeStats.at(d0.plusDays(1), z))), "", if (run.isEmpty()) (if (Store.tasks.none { !it.hidden }) tr("Crea un’attività e misura quanto dura", "Create an activity and time it") else tr("Nessuna attività in corso", "Nothing running")) else tr("In corso: ", "Running: ") + run.joinToString(", ") { Store.task(it.cat)?.name ?: "" }, -1.0) { nav.go(4) } }
        // upright one under the other; sideways two by two
        if (side) item { Column { Row { Box(Modifier.weight(1f)) { c1() }; Box(Modifier.weight(1f)) { c2() } }; Row { Box(Modifier.weight(1f)) { c3() }; Box(Modifier.weight(1f)) { c4() } } } }
        else { item { c1() }; item { c2() }; item { c3() }; item { c4() } }
        item { Todo() }
        // a quiet reminder, once a month at most: the copy is the only thing that survives a lost phone
        item { val s = Store.s; val now = System.currentTimeMillis(); val since = maxOf(s.lastBackup, s.backupSnooze).let { if (it > 0) it else Store.entries.lastOrNull()?.t ?: now }
            if (Store.entries.size >= 40 && now - since > 30L * 86400000) Column(pad.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(pal.soft).padding(16.dp, 14.dp)) {
                T(if (s.lastBackup == 0L) tr("Non hai ancora salvato una copia dei tuoi dati.", "You haven’t saved a copy of your data yet.") else tr("Non salvi una copia dei tuoi dati da più di un mese.", "You haven’t saved a copy of your data for over a month."), w = FontWeight.SemiBold)
                Dim(tr("Serve se cambi o perdi il telefono.", "You’ll need it if you change or lose your phone."))
                Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) { Btn(tr("Salva ora", "Save now"), Modifier.weight(1f)) { backup() }; Btn(tr("Più tardi", "Later"), Modifier.weight(1f), bg = pal.bg, fg = pal.ink) { Store.set(Store.s.copy(backupSnooze = System.currentTimeMillis())) } } } }
        item { Head(tr("Registrato oggi", "Logged today"), pad, 14); if (list.isEmpty()) Dim(tr("Tocca il microfono e di’ cosa hai speso, mangiato o fatto.", "Tap the microphone and say what you spent, ate or did."), pad) }
        rows(list, open)
    } } }
}

internal fun LazyListScope.rows(l: List<Entry>, open: (List<Long>) -> Unit) = items(l, key = { it.id }) { e -> Row0(e) { open(listOf(e.id)) } }
@Composable private fun Row0(e: Entry, on: () -> Unit) {
    val z = java.time.Instant.ofEpochMilli(e.t).atZone(Store.zone); val day = if (z.toLocalDate() == Store.today()) z.format(DateTimeFormatter.ofPattern("HH:mm")) else z.format(DateTimeFormatter.ofPattern("d MMM", Fmt.loc))
    val f = Store.foods[e.food]
    val (n, s, q) = when (e.kind) {
        Entry.MONEY -> Triple(e.note.ifEmpty { Store.catName(e.cat) }, Store.catName(e.cat), (if (e.amount > 0) "+" else "") + Fmt.eur(e.amount))
        Entry.FOOD -> Triple(f?.name(Store.s.lang) ?: "?", Fmt.n(e.grams) + " g", Fmt.n((f?.v?.get(0) ?: 0.0) * e.grams / 100) + " kcal")
        Entry.SPORT -> Triple(Body.act(e.act)?.name(Store.s.lang) ?: e.act, "${e.minutes} min" + if (e.km > 0) ", ${Fmt.n(e.km, 1)} km" else "", Fmt.n(e.kcal.toDouble()) + " kcal")
        Entry.TIME -> Triple(Store.task(e.cat)?.name ?: "?", if (e.end == 0L) tr("in corso dalle ", "running since ") + Fmt.hour(e.t) else Fmt.hour(e.t) + "–" + Fmt.hour(e.end), if (e.end == 0L) "" else Fmt.dur(e.end - e.t))
        Entry.STEPS -> Triple(tr("Passi", "Steps"), Fmt.n(Body.stepKm(e.steps, 0, Store.s.me), 1) + " km", Fmt.n(e.steps.toDouble()))
        else -> Triple(tr("Peso", "Weight"), "", Fmt.n(e.kg, 1) + " kg")
    }
    Column(Modifier.clickable(role = Role.Button, onClick = on).then(pad)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            if (e.kind == Entry.MONEY) Icon(catIcon(e.cat), null, Modifier.size(22.dp), if (pal.dark) pal.ink else pal.money) else Box(Modifier.size(22.dp), Alignment.Center) { Box(Modifier.size(10.dp).clip(CircleShape).background(if (e.kind == Entry.FOOD || e.kind == Entry.WEIGHT) pal.food else if (e.kind == Entry.TIME) taskColor(e.cat) else pal.move)) }
            Column(Modifier.weight(1f)) { T(n, lines = 1); Dim(if (s.isEmpty()) day else if (e.kind == Entry.TIME && z.toLocalDate() == Store.today()) s else "$s, $day") }; T(q, w = FontWeight.SemiBold, lines = 1)
        }
        Rule()
    }
}

/** The colour field every statistic starts with: period, number, chart. */
@Composable internal fun Field0(nav: Nav, c: Color, a: LocalDate, b: LocalDate, k: List<Bucket>, big: String, sub: String, v: List<Double>, goal: Double, more: Boolean, fmt: (Double) -> String, first: Int = 1, top: @Composable () -> Unit = {}, extra: @Composable () -> Unit = {}) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)).field(c).padding(20.dp, 10.dp, 20.dp, 14.dp)) {
    val today = Store.today(); var cal by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        top()
        Seg(if (tight) listOf(tr("Gio", "Day"), tr("Set", "Wk"), tr("Mese", "Mo"), tr("Trim", "Qtr"), tr("Anno", "Yr")) else listOf(tr("Giorno", "Day"), tr("Settim.", "Week"), tr("Mese", "Month"), tr("Trim.", "Quarter"), tr("Anno", "Year")), nav.range.ordinal) { nav.show(Range.values()[it], if (nav.sel in k.indices) k[nav.sel].a else if (nav.off == 0) today else a, first) }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconBtn(Icons.AutoMirrored.Filled.KeyboardArrowLeft, tr("Periodo precedente", "Previous period"), Modifier.offset(x = (-12).dp)) { nav.off--; nav.sel = -1 }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = tr("Scegli la data", "Pick a date"), role = Role.Button) { cal = true }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.CalendarMonth, null, Modifier.size(17.dp)); T(title(nav.range, nav.off, a, b), Modifier.weight(1f, false), w = FontWeight.SemiBold, lines = 1) }
                T(subtitle(nav.range, a, b), size = 13, lines = 1)
            }
            if (nav.off < 0) IconBtn(Icons.AutoMirrored.Filled.KeyboardArrowRight, tr("Periodo successivo", "Next period"), Modifier.offset(x = 12.dp)) { nav.off++; nav.sel = -1 } else Spacer(Modifier.size(48.dp))
        }
        val on = nav.sel in k.indices
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(big, size = 46, w = FontWeight.Bold, lines = 1); T(if (on) full(nav.range, k[nav.sel]) else sub, lines = 1) }
            if (on && nav.range != Range.DAY && !k[nav.sel].a.isAfter(today)) Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(13.dp)).background(Color.White).clickable(role = Role.Button) { val d = k[nav.sel].a; nav.show(when (nav.range) { Range.QUARTER -> Range.WEEK; Range.YEAR -> Range.MONTH; else -> Range.DAY }, if (nav.range == Range.YEAR) minOf(d.plusDays((first - 1).toLong()), today) else d, first) }.padding(horizontal = 16.dp), Alignment.Center) { T(tr("Apri", "Open"), size = 14, w = FontWeight.SemiBold, c = Color(0xFF141413)) }
        }
        Bars(nav.range, k, v, goal, nav.sel, more, fmt) { nav.sel = it }; extra()
    }
    if (cal) PickDate(if (nav.off == 0) today else a, { cal = false }) { nav.show(nav.range, it, first) }
}
fun title(r: Range, off: Int, a: LocalDate, b: LocalDate): String { fun f(d: LocalDate, p: String) = d.format(DateTimeFormatter.ofPattern(p, Fmt.loc))
            return when {
    r == Range.DAY -> if (off == 0) tr("Oggi", "Today") else if (off == -1) tr("Ieri", "Yesterday") else Txt.cap(f(a, "EEEE")); r == Range.MONTH && a.dayOfMonth == 1 -> Txt.cap(f(a, "LLLL yyyy")); r == Range.YEAR -> a.year.toString()
    r == Range.QUARTER -> tr("${(a.monthValue + 2) / 3}° trimestre ${a.year}", "Q${(a.monthValue + 2) / 3} ${a.year}")
    else -> { val z = b.minusDays(1); (if (a.month == z.month) f(a, "d") + "–" else f(a, if (a.year == z.year) "d MMM" else "d MMM yyyy") + " – ") + f(z, "d MMM yyyy") } } }
/** The exact place on the calendar, under the title. */
fun subtitle(r: Range, a: LocalDate, b: LocalDate): String { fun f(d: LocalDate, p: String) = d.format(DateTimeFormatter.ofPattern(p, Fmt.loc))
            return when (r) {
    Range.DAY -> f(a, if (a == Store.today() || a == Store.today().minusDays(1)) "EEEE d MMMM yyyy" else "d MMMM yyyy"); Range.WEEK -> tr("Settimana ", "Week ") + a.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)
    Range.YEAR -> tr("gennaio – dicembre", "January – December"); else -> f(a, "d MMM") + " – " + f(b.minusDays(1), "d MMM") } }

fun exportName(r: Range, a: LocalDate, b: LocalDate) = if (r == Range.DAY) a.toString() else title(r, -9, a, b)

/** One menu for every section: this section or the whole report, as PDF or Excel. */
@Composable internal fun ExportMenu(on: (all: Boolean, pdf: Boolean) -> Unit) { var open by remember { mutableStateOf(false) }
    Box { Row(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { open = true }, verticalAlignment = Alignment.CenterVertically) { T(tr("Esporta", "Export"), w = FontWeight.Medium); Icon(Icons.Filled.ArrowDropDown, null) }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ T(tr("Questa sezione, PDF", "This section, PDF")) }, { open = false; on(false, true) }); DropdownMenuItem({ T(tr("Questa sezione, Excel", "This section, Excel")) }, { open = false; on(false, false) })
            DropdownMenuItem({ T(tr("Tutte le sezioni, PDF", "All sections, PDF")) }, { open = false; on(true, true) }); DropdownMenuItem({ T(tr("Tutte le sezioni, Excel", "All sections, Excel")) }, { open = false; on(true, false) }) } }
}

/** How long the clock has to tick on screen: only while something runs. */
@Composable fun ticking(on: Boolean): Long { var t by remember { mutableLongStateOf(System.currentTimeMillis()) }; LaunchedEffect(on) { t = System.currentTimeMillis(); while (on) { delay(1000 - System.currentTimeMillis() % 1000); t = System.currentTimeMillis() } }; return if (on) t else System.currentTimeMillis() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun PickDate(d: LocalDate, close: () -> Unit, future: Boolean = false, on: (LocalDate) -> Unit) {
    val max = Store.today().toEpochDay() * 86400000L
    InLang {
        val s = rememberDatePickerState(d.toEpochDay() * 86400000L, yearRange = if (future) Store.today().year..Store.today().year + 30 else 2000..Store.today().year, selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = if (future) utcTimeMillis >= max else utcTimeMillis <= max; override fun isSelectableYear(year: Int) = if (future) year >= Store.today().year else year <= Store.today().year })
    DatePickerDialog(close, { TextButton({ s.selectedDateMillis?.let { on(LocalDate.ofEpochDay(it / 86400000L)) }; close() }) { T("OK", w = FontWeight.SemiBold) } }, dismissButton = { TextButton(close) { T(tr("Annulla", "Cancel")) } }) { InLang { DatePicker(s) } } }
}

/** Value of each bar: sums, or the mean of the days that have data. */
private fun series(r: Range, k: List<Bucket>, mean: Boolean, e: (Entry) -> Double, h: (HourSteps) -> Double, d: (Day) -> Double): List<Double> { val l = Store.ledger(); val today = Store.today(); return k.map { b ->
    if (r == Range.DAY) Store.entries.filter { x -> val z = java.time.Instant.ofEpochMilli(x.t).atZone(Store.zone); z.toLocalDate() == b.a && z.hour in b.hour until b.hour + 3 }.sumOf(e) + Store.steps.filter { it.day == b.a.toEpochDay() && it.hour in b.hour until b.hour + 3 }.sumOf(h)
    else { val v = Periods.dates(b.a, b.b, today).map { d(l.day(it)) }.filter { !mean || it > 0 }; if (v.isEmpty()) 0.0 else if (mean) v.average() else v.sum() } } }
internal fun within(a: LocalDate, b: LocalDate) = { e: Entry -> Store.ledger().dateOf(e.t).let { it >= a && it < b } }
@Composable internal fun Three(vararg p: Pair<String, String>) { Row(pad.fillMaxWidth().padding(vertical = 18.dp), Arrangement.spacedBy(12.dp)) { p.forEach { (l, v) -> Column(Modifier.weight(1f)) { Dim(l); T(v, size = 19, w = FontWeight.Bold, lines = 1) } } }; Box(pad) { Rule() } }

@Composable fun Money(nav: Nav, open: (List<Long>) -> Unit, export: (Boolean, Boolean, LocalDate, LocalDate, String) -> Unit) {
    val r = nav.range; val today = Store.today(); val (a, b) = Periods.span(r, nav.off, today, Store.s.first); val k = Periods.buckets(r, a, b); val fixed = Store.cats.filter { it.fixed }.map { it.id }.toSet()
    val list = remember(Store.rev, a, b) { Store.entries.filter { it.kind == Entry.MONEY }.filter(within(a, b)) }
    val inc = list.sumOf { max(0L, it.amount) }; val exp = -list.sumOf { minOf(0L, it.amount) }; val fix = -list.filter { it.amount < 0 && it.cat in fixed }.sumOf { it.amount }; val net = inc - exp
    val v = remember(Store.rev, r, a, nav.net) { series(r, k, false, { e -> if (e.kind != Entry.MONEY) 0.0 else if (nav.net) e.amount.toDouble() else if (e.amount < 0 && e.cat !in fixed) -e.amount.toDouble() else 0.0 }, { 0.0 }) { d -> (if (nav.net) d.income - d.expense else d.expense - d.fixed).toDouble() } }
    val now = Store.budget(); val prev = Store.budget(now.from.minusDays(1)); val free = max(0L, Store.amountFor(Ledger.monthOf(minOf(today, b.minusDays(1)), Store.s.first).first) - max(now.fixed, prev.fixed)).toDouble()
    val goal = if (nav.net) 0.0 else when (r) { Range.DAY -> 0.0; Range.WEEK, Range.MONTH -> free / 30.4; Range.QUARTER -> free * 12 / 52; Range.YEAR -> free }
    val deep = Store.s.byCat; var cat by remember { mutableStateOf<String?>(null) }
    val budgets = remember(Store.rev, today) { (0L..11L).map { now.from.minusMonths(it) }.filter { Store.amountFor(it) > 0 }.map { it to Store.budget(it.plusMonths(1).minusDays(1)) }.filter { it.second.spent > 0 } }
    Panes {
        item { Field0(nav, pal.money, a, b, k, if (nav.sel in v.indices) Fmt.eur(v[nav.sel].toLong()) else if (nav.net) (if (net > 0) "+" else "") + Fmt.eur0(net.toDouble()) else Fmt.eur0(exp.toDouble()), if (nav.net) tr("Risultato", "Profit or loss") else tr("Spesi", "Spent"), v, goal, true, { Fmt.eur0(it) }, Store.s.first) { Seg(listOf(tr("Spese", "Spending"), tr("Risultato", "Profit/loss")), if (nav.net) 1 else 0, Modifier.padding(top = 14.dp)) { nav.net = it == 1; nav.sel = -1 } } }
        item {
            if (!nav.net && fix > 0) Dim(tr("Nelle barre ci sono solo le spese variabili. Le fisse sono ${Fmt.eur0(fix.toDouble())}.", "Bars show variable spending only. Fixed costs are ${Fmt.eur0(fix.toDouble())}."), pad.padding(top = 14.dp))
            Three(tr("Entrate", "Income") to Fmt.eur0(inc.toDouble()), tr("Uscite", "Expenses") to Fmt.eur0(exp.toDouble()), tr("Risultato", "Profit or loss") to (if (net > 0) "+" else "") + Fmt.eur0(net.toDouble()))
            Row(pad.fillMaxWidth().padding(vertical = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(tr("Risorse attuali", "Current resources")); T(Fmt.eur(now.balance), size = 20, w = FontWeight.Bold) }; Box(pad) { Rule() }
        }
        val spent = list.filter { it.amount < 0 }.groupBy { it.cat }.map { (c, l) -> c to -l.sumOf { it.amount } }.sortedByDescending { it.second }
        // Caps are monthly: they show on a month, a quarter and a year, and a capped category is listed even before anything is spent.
        val caps = if (deep) Store.s.caps else emptyMap(); val months = when (r) { Range.MONTH -> 1; Range.QUARTER -> 3; Range.YEAR -> 12; else -> 0 }
        val by = if (months == 0) spent else spent + caps.keys.filter { c -> spent.none { it.first == c } && Store.cats.any { it.id == c } }.map { it to 0L }
        if (by.isNotEmpty()) item { Column(pad) { Head(tr("Dove vanno", "Where it goes")); val top = max(1L, by[0].second)
            by.forEach { (c, x) -> val cap = (caps[c] ?: 0L) * months
                Box(if (deep) Modifier.clickable(onClickLabel = tr("Tetto e storico", "Cap and history"), role = Role.Button) { cat = c } else Modifier) {
                    if (cap > 0) Meter(Store.catName(c), "${Fmt.eur0(x.toDouble())} / ${Fmt.eur0(cap.toDouble())}", x.toDouble() / cap, if (x > cap) pal.food else pal.money)
                    else Meter(Store.catName(c), "${Fmt.eur0(x.toDouble())}, ${Fmt.n(x * 100.0 / max(1L, exp))}%", x.toDouble() / top, pal.money) } }
            if (deep) Dim(tr("Tocca una categoria per il tetto al mese e lo storico.", "Tap a category for its monthly cap and history."), Modifier.padding(top = 6.dp)) } }
        if (Store.s.goals) item { GoalsBlock() }
        if (r == Range.MONTH || r == Range.QUARTER || r == Range.YEAR) {
            val ms = budgets
            if (ms.isNotEmpty()) item { Column(pad) { Head(tr("Budget mese per mese", "Budget month by month")); ms.forEach { (m, x) -> Meter(title(Range.MONTH, 0, m, m.plusMonths(1)), "${Fmt.eur0(x.spent.toDouble())} / ${Fmt.eur0(x.budget.toDouble())}", x.spent.toDouble() / x.budget, if (x.spent > x.budget) pal.food else pal.money) } } }
        }
        item { Row(pad.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Head(tr("Movimenti", "Transactions")); ExportMenu { all, pdf -> export(all, pdf, a, b, exportName(r, a, b)) } }
            if (list.isEmpty()) Dim(tr("Nessun movimento in questo periodo.", "No transactions in this period."), pad) }
        rows(list, open)
    }
    cat?.let { c -> CatSheet(c, list.filter { it.cat == c && it.amount < 0 }, title(r, nav.off, a, b), open) { cat = null } }
}

/** One category alone, only with the option on: its monthly cap, the last twelve months and what it took in the period shown. */
@Composable private fun CatSheet(id: String, here: List<Entry>, period: String, open: (List<Long>) -> Unit, close: () -> Unit) {
    val first = Store.s.first; val cap = Store.s.caps[id] ?: 0L; val from = Ledger.monthOf(Store.today(), first).first
    val months = remember(Store.rev, id, from) { val l = Store.ledger(); val by = Store.entries.filter { it.kind == Entry.MONEY && it.cat == id && it.amount < 0 }.groupBy { Ledger.monthOf(l.dateOf(it.t), first).first }
        (0L..11L).map { from.minusMonths(it) }.map { m -> m to -(by[m]?.sumOf { it.amount } ?: 0L) }.dropLastWhile { it.second == 0L } }
    Sheet(close) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Icon(catIcon(id), null, Modifier.size(26.dp)); T(Store.catName(id), size = 24, w = FontWeight.Bold) }
        Field(tr("Tetto al mese", "Monthly cap"), tr("Vuoto: nessun tetto", "Empty: no cap")) { Num("cap$id", cap / 100.0, "€", tr("Tetto al mese", "Monthly cap"), blankZero = true, money = true) { if (it >= 0 && it < 1e7) Store.cap(id, Math.round(it * 100)) } }
        Rule(); Head(tr("Mese per mese", "Month by month"))
        if (months.isEmpty()) Dim(tr("Nessuna spesa negli ultimi 12 mesi.", "Nothing spent in the last 12 months.")) else {
            val top = max(1L, max(cap, months.maxOf { it.second }))
            months.forEach { (m, x) -> Meter(title(Range.MONTH, 0, m, m.plusMonths(1)), if (cap > 0) "${Fmt.eur0(x.toDouble())} / ${Fmt.eur0(cap.toDouble())}" else Fmt.eur0(x.toDouble()), x.toDouble() / top, if (cap in 1 until x) pal.food else pal.money) }
            val over = months.count { cap in 1 until it.second }
            Dim(tr("Media: ${Fmt.eur0(months.sumOf { it.second }.toDouble() / months.size)} al mese", "Average: ${Fmt.eur0(months.sumOf { it.second }.toDouble() / months.size)} a month") + if (cap > 0) tr(". Sopra il tetto in $over mesi su ${months.size}.", ". Over the cap in $over of ${months.size} months.") else ".", Modifier.padding(top = 8.dp))
        }
        Head(period); if (here.isEmpty()) Dim(tr("Nessuna spesa in questo periodo.", "Nothing spent in this period."))
        Column(Modifier.layout { m, c -> val e = 20.dp.roundToPx(); val p = m.measure(c.copy(maxWidth = c.maxWidth + 2 * e, minWidth = c.minWidth + 2 * e)); layout(p.width - 2 * e, p.height) { p.place(-e, 0) } }) { here.take(40).forEach { e -> Row0(e) { close(); open(listOf(e.id)) } } }
        if (here.size > 40) Dim(tr("E altri ${here.size - 40}: li trovi in Movimenti.", "And ${here.size - 40} more: see Transactions."), Modifier.padding(top = 6.dp))
    }
}

private val names = mapOf("prot" to ("Proteine" to "Protein"), "carb" to ("Carboidrati" to "Carbohydrates"), "fat" to ("Grassi" to "Fat"), "fib" to ("Fibre" to "Fibre"), "free" to ("Zuccheri aggiunti e liberi" to "Added and free sugars"), "sat" to ("Grassi saturi" to "Saturated fat"), "na" to ("Sodio" to "Sodium"), "fol" to ("Folati (B9)" to "Folate (B9)"), "ca" to ("Calcio" to "Calcium"), "fe" to ("Ferro" to "Iron"), "pot" to ("Potassio" to "Potassium"), "mg" to ("Magnesio" to "Magnesium"), "zn" to ("Zinco" to "Zinc"))
fun nut(k: String) = names[k]?.let { tr(it.first, it.second) } ?: (tr("Vitamina ", "Vitamin ") + k)
private val fortified = Regex("mandorla$|bastoncini|merluzzo secco|cereali|proteine|red bull|soia|nuggets|patatine|burro|maionese|zucchero|merend|pancarr|cracker|barretta|cacao|seitan|semi|sesamo|lardo|olio|aglio|marg|senape|aceto|decaff|fegato")
private fun rich(k: String): String { val i = N.i(k); return Store.foods.base.filter { it.src != "*" && !fortified.containsMatchIn(it.key) && it.v[0] * it.portion / 100 < 450 }.sortedByDescending { it.v[i] * it.portion }.take(4).joinToString(", ") { it.name(Store.s.lang).lowercase() } + "." }

@Composable fun Eat(nav: Nav, open: (List<Long>) -> Unit, export: (Boolean, Boolean, LocalDate, LocalDate, String) -> Unit) {
    val r = nav.range; val today = Store.today(); val (a, b) = Periods.span(r, nav.off, today); val k = Periods.buckets(r, a, b); val me = Store.s.me; val goal = Body.goal(me)
    val v = remember(Store.rev, r, a) { series(r, k, true, { e -> if (e.kind == Entry.FOOD) (Store.foods[e.food]?.v?.get(0) ?: 0.0) * e.grams / 100 else 0.0 }, { 0.0 }) { it.food?.get(0) ?: 0.0 } }
    var q = Periods.dates(a, b, today).filter { Store.ledger().day(it).food != null }; if (q.size > 1) q = q.filter { it != today }
    val m = DoubleArray(N.SIZE); q.forEach { d -> val x = Store.ledger().day(d).food!!; for (i in m.indices) m[i] += x[i] / q.size }
    fun g(s: String) = m[N.i(s)] + if (s == "B3") m[N.i("prot")] * .17 else 0.0          // tryptophan counts as niacin
    val list = remember(Store.rev, a, b) { Store.entries.filter { it.kind == Entry.FOOD }.filter(within(a, b)) }
    Panes {
        item { Field0(nav, pal.food, a, b, k, Fmt.n(if (nav.sel in v.indices) v[nav.sel] else m[0]), if (r == Range.DAY) "kcal" else tr("kcal al giorno", "kcal a day"), v, if (r == Range.DAY) 0.0 else goal.kcal, true, { Fmt.n(it) }) }
        item { Water() }
        if (q.isEmpty()) item { Dim(tr("Niente registrato in questo periodo.", "Nothing logged in this period."), pad.padding(top = 20.dp)) } else item { Column(pad) {
            val need = Body.need(me, goal.kcal); val kc = max(1.0, m[0]); val cp = g("carb") * 4 / kc * 100; val fp = g("fat") * 9 / kc * 100
            Head(tr("Equilibrio", "Balance"))
            Meter(nut("prot"), "${Fmt.n(g("prot"))} g / ${Fmt.n(need.prot)} g", g("prot") / need.prot / 2, pal.food, .5f..1f)
            Meter(nut("carb"), "${Fmt.n(cp)}% (45–60%)", cp / 100, pal.food, .45f..(.6f)); Meter(nut("fat"), "${Fmt.n(fp)}% (20–35%)", fp / 100, pal.food, .2f..(.35f))
            Meter(nut("fib"), "${Fmt.n(g("fib"))} g / 25 g", g("fib") / 25, pal.food)
            Meter(nut("free"), "${Fmt.n(g("free"))} g / max ${Fmt.n(need.max["free"]!!)} g", g("free") / need.max["free"]!!, pal.food)
            Meter(tr("Zuccheri naturali di frutta, verdura e latte", "Natural sugars in fruit, vegetables and milk"), "${Fmt.n(max(0.0, g("sug") - g("free")))} g", (g("sug") - g("free")) / 100, pal.move)
            Meter(nut("sat"), "${Fmt.n(g("sat"))} g / max ${Fmt.n(need.max["sat"]!!)} g", g("sat") / need.max["sat"]!!, pal.food); Meter(nut("na"), "${Fmt.n(g("na") / 1000, 1)} g / max 2 g", g("na") / 2000, pal.food)
            val tips = ArrayList<Triple<Double, String, String>>(); val low = tr("Ne hanno molto: ", "Rich in it: ")
            fun lack(n: String, p: Double) = "${nut(n)}: " + tr("arrivi al ${Fmt.n(p * 100)}%", "you reach ${Fmt.n(p * 100)}%")
            for ((n, x) in need.min) { val p = g(n) / x; if (p < .7) tips.add(Triple(1 - p, lack(n, p), low + rich(n))) }
            if (g("fib") < 18) tips.add(Triple(1.2 - g("fib") / 25, lack("fib", g("fib") / 25), low + rich("fib"))); if (g("prot") < need.prot * .9) tips.add(Triple(1.5, lack("prot", g("prot") / need.prot), low + rich("prot")))
            val hi = mapOf("free" to tr("Vengono soprattutto da bibite, succhi e dolci.", "Mostly from soft drinks, juice and sweets."), "sat" to tr("Vengono soprattutto da formaggi, burro, salumi e dolci.", "Mostly from cheese, butter, cured meat and sweets."), "na" to tr("Viene soprattutto da salumi, formaggi, pane e snack.", "Mostly from cured meat, cheese, bread and snacks."))
            for ((n, x) in need.max) { val p = g(n) / x; if (p > 1.1) tips.add(Triple(p - .6, "${nut(n)}: " + tr("${Fmt.n(p * 100)}% del limite", "${Fmt.n(p * 100)}% of the limit"), hi[n]!!)) }
            val shift = tr("Prova a spostarne una parte su legumi, pesce, uova o carne magra.", "Try moving some of it to pulses, fish, eggs or lean meat.")
            if (cp > 62) tips.add(Triple(1.0, tr("Più carboidrati del consigliato", "More carbohydrates than advised"), shift)); if (cp < 42) tips.add(Triple(.5, tr("Pochi carboidrati rispetto al consigliato", "Few carbohydrates compared with advice"), tr("Pane e pasta integrali, riso e legumi sono le fonti migliori.", "Wholemeal bread and pasta, rice and pulses are the best sources.")))
            if (fp > 37) tips.add(Triple(1.0, tr("Più grassi del consigliato", "More fat than advised"), shift))
            Head(tr("Cosa correggere", "What to fix")); if (tips.isEmpty()) T(tr("Nessuna carenza evidente in questo periodo.", "No clear shortfall in this period."))
            tips.sortedByDescending { it.first }.take(4).forEach { Column(Modifier.padding(vertical = 10.dp)) { T(it.second, w = FontWeight.SemiBold); Dim(it.third) }; Rule() }
            Dim(tr("Stime su valori medi (USDA, EFSA, OMS), utili per orientarsi: non sono una diagnosi.", "Estimates from average values (USDA, EFSA, WHO), good for direction: not a diagnosis.") + if (q.size < 3) tr(" Con pochi giorni registrati dicono poco.", " With few days logged they say little.") else "", Modifier.padding(top = 10.dp))
            Head(tr("Vitamine e minerali", "Vitamins and minerals")); val mu = setOf("A", "D", "K", "fol", "B12")
            for ((n, x) in need.min) Meter(nut(n), "${Fmt.n(g(n), if (x < 20) 1 else 0)} / ${Fmt.n(x, if (x < 20 && x % 1 != 0.0) 1 else 0)} ${if (n in mu) "µg" else "mg"}", g(n) / x, if (g(n) / x < .7) pal.food else pal.move)
        } }
        item { Weight(goal, a, b)
            Row(pad.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Head(tr("Mangiato", "Eaten")); ExportMenu { all, pdf -> export(all, pdf, a, b, exportName(r, a, b)) } } }
        rows(list, open)
    }
}

/** Weight inside the chosen period; without a weigh-in there, the last one before its end. */
@Composable private fun Weight(g: Body.Goal, a: LocalDate, b: LocalDate) {
    val all = remember(Store.rev) { Store.entries.filter { it.kind == Entry.WEIGHT }.reversed() }
    val w = remember(all, a, b) { all.filter(within(a, b)) }; val last = w.lastOrNull() ?: all.lastOrNull { Store.ledger().dateOf(it.t) < b } ?: return
    val t = if (Store.s.me.mode == "lose") g.target else null; val c = pal.food; val dim = pal.dim
    Column(pad) {
        Head(tr("Peso: ", "Weight: ") + Fmt.n(last.kg, 1) + " kg")
        if (w.size >= 2) (w.last().kg - w.first().kg).let { d -> Dim((if (d > 0.04) "+" else if (d < -0.04) "−" else "") + Fmt.n(kotlin.math.abs(d), 1) + tr(" kg in questo periodo, ${w.size} pesate", " kg in this period, ${w.size} weigh-ins")) }
        else Dim(tr("Pesata del ", "Weighed on ") + Store.ledger().dateOf(last.t).format(DateTimeFormatter.ofPattern("d MMM yyyy", Fmt.loc)))
        if (t != null) Dim(tr("Obiettivo ", "Goal ") + Fmt.n(t, 1) + " kg" + if (g.weeks > 0) tr(", circa ${g.weeks} settimane", ", about ${g.weeks} weeks") else "")
        if (w.size >= 2) Canvas(Modifier.fillMaxWidth().height(110.dp).padding(vertical = 10.dp)) {
            val mx = max(w.maxOf { it.kg }, t ?: 0.0) + .3; val mn = minOf(w.minOf { it.kg }, t ?: 999.0) - .3; val t0 = w.first().t; val span = max(1L, w.last().t - t0)
            fun x(e: Entry) = if (w.size == 1) size.width / 2 else 6.dp.toPx() + (e.t - t0).toFloat() / span * (size.width - 12.dp.toPx())
            fun y(k: Double) = ((mx - k) / (mx - mn)).toFloat() * size.height
            if (t != null) drawLine(dim, Offset(0f, y(t)), Offset(size.width, y(t)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f)))
            val p = Path(); w.forEachIndexed { i, e -> if (i == 0) p.moveTo(x(e), y(e.kg)) else p.lineTo(x(e), y(e.kg)) }
            drawPath(p, c, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)); drawCircle(c, 5.dp.toPx(), Offset(x(w.last()), y(w.last().kg)))
        }
    }
}

@Composable fun Move(nav: Nav, open: (List<Long>) -> Unit, start: (String) -> Unit, stop: () -> Unit, enable: () -> Unit, export: (Boolean, Boolean, LocalDate, LocalDate, String) -> Unit) {
    val r = nav.range; val today = Store.today(); val (a, b) = Periods.span(r, nav.off, today); val k = Periods.buckets(r, a, b); val me = Store.s.me; val s = Store.s; val c = androidx.compose.ui.platform.LocalContext.current
    val v0 = remember(Store.rev, r, a) { series(r, k, true, { if (it.kind == Entry.STEPS) it.steps.toDouble() else 0.0 }, { it.n.toDouble() }) { it.steps.toDouble() } }
    val days = Periods.dates(a, b, today).map { Store.ledger().day(it) }; val here = !today.isBefore(a) && today.isBefore(b); val live = if (here) Steps.live else 0
    val tot = days.sumOf { it.steps } + live; val n = max(1, days.count { it.steps > 0 }); val list = remember(Store.rev, a, b) { Store.entries.filter { it.kind == Entry.SPORT }.filter(within(a, b)) }
    var act by remember { mutableStateOf("corsa") }; var menu by remember { mutableStateOf(false) }
    Panes {
        item { Field0(nav, pal.move, a, b, k, Fmt.n(if (nav.sel in v0.indices) v0[nav.sel] else if (r == Range.DAY) tot.toDouble() else tot.toDouble() / n), if (r == Range.DAY) tr("passi", "steps") else tr("passi al giorno", "steps a day"), v0, if (r == Range.DAY) 0.0 else s.stepGoal.toDouble(), false, { Fmt.n(it) }) {
            Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                if (s.runStart > 0) { var t by remember { mutableLongStateOf(System.currentTimeMillis()) }; LaunchedEffect(s.runStart) { while (true) { t = System.currentTimeMillis(); delay(500) } }
                    val q = max(0L, (t - s.runStart) / 1000); Column(Modifier.weight(1f)) { T((if (q >= 3600) "${q / 3600}:" else "") + (if (q >= 3600) "%02d" else "%d").format(q / 60 % 60) + ":%02d".format(q % 60), size = 34, w = FontWeight.Bold); T(Body.act(s.runAct)?.name(s.lang) ?: "") }
                    Btn(tr("Ferma e salva", "Stop and save"), bg = Color.White, fg = Color(0xFF141413)) { stop() } }
                else { Box(Modifier.weight(1f)) { Row(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(15.dp)).background(Color.White.copy(.15f)).clickable(role = Role.DropdownList) { menu = true }.padding(horizontal = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(Body.act(act)!!.name(s.lang)); Icon(Icons.Filled.ArrowDropDown, null) }
                    DropdownMenu(menu, { menu = false }) { Body.acts.forEach { x -> DropdownMenuItem({ T(x.name(s.lang)) }, { act = x.id; menu = false }) } } }
                    Btn(tr("Inizia", "Start"), bg = Color.White, fg = Color(0xFF141413)) { start(act) } }
            } } }
        item {
            if (!Steps.on(c)) Row(pad.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(if (Steps.hasSensor(c)) tr("Il contapassi è spento.", "Step counting is off.") else tr("Questo telefono non ha un contapassi: puoi dire “fatto 8000 passi”.", "This phone has no step sensor: you can say “did 8000 steps”."), Modifier.weight(1f)); if (Steps.hasSensor(c)) Btn(tr("Attiva", "Turn on"), soft = true) { enable() } }
            Three(tr("Chilometri", "Kilometres") to Fmt.n(days.sumOf { Body.stepKm(it.steps, it.fast, me) + it.km } + Body.stepKm(live, 0, me), 1), tr("kcal attive", "Active kcal") to Fmt.n(days.sumOf { it.burn(me) } + Body.stepKcal(live, 0, me)), tr("Minuti sport", "Sport min") to Fmt.n(days.sumOf { it.sportMin }.toDouble()))
            MedsBlock()
            Row(pad.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Head(tr("Sessioni", "Sessions")); ExportMenu { all, pdf -> export(all, pdf, a, b, exportName(r, a, b)) } }; if (list.isEmpty()) Dim(tr("Nessuna sessione in questo periodo.", "No sessions in this period."), pad)
        }
        rows(list, open)
    }
}
