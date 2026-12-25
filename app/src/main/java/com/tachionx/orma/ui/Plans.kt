package com.tachionx.orma.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tachionx.orma.core.*
import com.tachionx.orma.data.Store
import com.tachionx.orma.sys.Cal
import com.tachionx.orma.sys.Due
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Permissions are asked by the activity; the screens only say what they need. Each runs [go] once allowed. */
object Ask { var bell: (() -> Unit) -> Unit = { it() }; var calendar: (() -> Unit) -> Unit = { it() } }

private fun clock(m: Int) = "%d:%02d".format(m / 60, m % 60)
private fun day(d: LocalDate): String { val t = Store.today(); return when (d) { t -> tr("oggi", "today"); t.plusDays(1) -> tr("domani", "tomorrow"); t.minusDays(1) -> tr("ieri", "yesterday"); else -> d.format(DateTimeFormatter.ofPattern(if (d.year == t.year) "EEE d MMM" else "d MMM yyyy", Fmt.loc)) } }
private fun whenIs(at: Long): String { val z = Instant.ofEpochMilli(at).atZone(Store.zone); return Txt.cap(day(z.toLocalDate())) + ", " + clock(z.hour * 60 + z.minute) }

/* ---------- reminders ---------- */

/** Saves a reminder, copies it to the calendar if asked, and sets the alarm. A time already gone is not announced. */
fun saveNote(c: Context, n0: Note) {
    val n = n0.copy(told = n0.at - n0.lead * 60000L <= System.currentTimeMillis())
    Store.put(if (Store.s.cal && !n.done) n.copy(event = Cal.put(c, n)) else n); Due.plan(c)
}
fun dropNote(c: Context, n: Note) { Cal.drop(c, n.event); Store.dropNote(n.id); Due.clear(c, n.id); Due.plan(c) }
/** Ticking a reminder that repeats moves it to its next turn; the series stays until it is deleted. */
private fun tick(c: Context, n: Note) { if (n.every > 0) { val m = Store.skip(n); android.widget.Toast.makeText(c, if (m.done) tr("Fatto. La serie è finita.", "Done. The series is over.") else tr("Fatto. Prossimo: ", "Done. Next: ") + whenIs(m.at), android.widget.Toast.LENGTH_SHORT).show() } else Store.put(n.copy(done = !n.done)); Due.clear(c, n.id); Due.plan(c) }
private val RHYTHM = listOf(0, 1, 5, 7, 30, 365)
private fun dows() = (0..6).map { java.time.DayOfWeek.of(it + 1).getDisplayName(java.time.format.TextStyle.SHORT, Fmt.loc).trimEnd('.') }
private fun dowName(d: LocalDate) = d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Fmt.loc)
private fun ordinal(n: Int) = when (n) { 1 -> tr("primo", "first"); 2 -> tr("secondo", "second"); 3 -> tr("terzo", "third"); 4 -> tr("quarto", "fourth"); else -> tr("ultimo", "last") }
/** The name of a rhythm on its chip. */
private fun rhythm(e: Int) = when (e) { 1 -> tr("Ogni giorno", "Every day"); 5 -> tr("Lun-ven", "Mon-Fri"); 7, 14 -> tr("Ogni settimana", "Every week"); 30 -> tr("Ogni mese", "Every month"); 365 -> tr("Ogni anno", "Every year"); else -> tr("Una volta", "Once") }
private fun units(e: Int, n: Int) = when (e) { 1 -> if (n == 1) tr("giorno", "day") else tr("giorni", "days"); 7, 14 -> if (n == 1) tr("settimana", "week") else tr("settimane", "weeks"); 30 -> if (n == 1) tr("mese", "month") else tr("mesi", "months"); else -> if (n == 1) tr("anno", "year") else tr("anni", "years") }
/** "ogni 3 settimane: lun, gio, fino al 30 giu", "ogni mese, il primo lunedì" */
private fun rhythmOf(n: Note): String { val k = if (n.every == 14) 2 else n.step
    val base = if (n.every == 5) tr("lun-ven", "Mon-Fri") else if (k > 1) tr("ogni $k ", "every $k ") + units(n.every, k) else rhythm(n.every).lowercase()
    val d = Instant.ofEpochMilli(n.at).atZone(Store.zone).toLocalDate()
    return base + (if ((n.every == 7 || n.every == 14) && n.days != 0) ": " + dows().filterIndexed { i, _ -> n.days shr i and 1 == 1 }.joinToString(", ") else "") +
        (if (n.every == 30 && n.nth != 0) tr(", ", ", ") + ordinal(n.nth) + " " + dowName(d) else "") +
        if (n.until > 0) tr(", fino al ", ", until ") + LocalDate.ofEpochDay(n.until).format(DateTimeFormatter.ofPattern("d MMM yyyy", Fmt.loc)) else "" }

@Composable private fun Check(on: Boolean, label: String, go: () -> Unit) = IconBtn(if (on) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, label, tint = if (on) pal.move else pal.dim, on = go)

@Composable private fun NoteRow(n: Note, edit: (Note) -> Unit) { val c = LocalContext.current; val late = !n.done && n.at < System.currentTimeMillis()
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Check(n.done, if (n.done) tr("Segna da fare", "Mark as to do") else tr("Segna fatto", "Mark as done")) { tick(c, n) }
        Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { edit(n) }.padding(vertical = 6.dp)) { T(n.text, c = if (n.done) pal.dim else pal.ink, lines = 2); T(whenIs(n.at) + if (n.every > 0) ", " + rhythmOf(n) else "", size = 14, c = if (late) pal.food else pal.dim) }
    } }

/** Today's page: what is still to do today, reminders and medicines together. Nothing to do, nothing shown. */
@Composable fun Todo() {
    val c = LocalContext.current; val today = Store.today(); val a = Store.minute(today, 0); val b = Store.minute(today.plusDays(1), 0); val x = Store.x
    val notes = x.notes.filter { it.at < b && (!it.done || it.at >= a) }; val meds = x.meds.filter { it.on }.flatMap { m -> m.times.map { m to it } }.sortedBy { it.second }
    if (notes.isEmpty() && meds.isEmpty()) return
    var edit by remember { mutableStateOf<Note?>(null) }
    Column(pad) { Head(tr("Da fare oggi", "To do today"))
        notes.forEach { NoteRow(it) { n -> edit = n } }
        meds.forEach { (m, t) -> val took = Plan.key(m.id, today.toEpochDay(), t) in x.taken
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Check(took, m.name + " " + clock(t) + if (took) tr(", presa", ", taken") else tr(", da prendere", ", to take")) { Store.took(m.id, t, !took); Due.clear(c, Plan.key(m.id, today.toEpochDay(), t)) }
                Column(Modifier.weight(1f)) { T(m.name, c = if (took) pal.dim else pal.ink, lines = 1); Dim(tr("Medicina, ", "Medicine, ") + clock(t)) } } }
    }
    edit?.let { NoteSheet(it, false) { edit = null } }
}

/** The whole list of reminders, in the Time section. */
@Composable fun NotesBlock() {
    var edit by remember { mutableStateOf<Note?>(null) }; var fresh by remember { mutableStateOf(false) }; val now = System.currentTimeMillis()
    val l = Store.x.notes.filter { !it.done || it.at > now - 86400000L }
    Column(pad) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Head(tr("Promemoria", "Reminders"))
            Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { fresh = true; edit = Note(Store.id(), "", Store.minute(Store.today().plusDays(1), 540), Store.s.lead) }.padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Icon(Icons.Filled.Add, null, Modifier.size(20.dp)); T(tr("Nuovo", "New"), w = FontWeight.Medium) } }
        if (l.isEmpty()) Dim(tr("Di’ o scrivi “ricordami di chiamare il medico domani alle 10” oppure “appuntamento dal dentista venerdì alle 15”.", "Say or type “remind me to call the doctor tomorrow at 10” or “appointment with the dentist on Friday at 3 pm”."))
        l.forEach { NoteRow(it) { n -> fresh = false; edit = n } }
    }
    edit?.let { NoteSheet(it, fresh) { edit = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun PickTime(minute: Int, title: String, close: () -> Unit, on: (Int) -> Unit) { val s = rememberTimePickerState(minute / 60 % 24, minute % 60, true)
    InLang { AlertDialog(close, { TextButton({ on(s.hour * 60 + s.minute); close() }) { T("OK", w = FontWeight.SemiBold) } }, dismissButton = { TextButton(close) { T(tr("Annulla", "Cancel")) } }, title = { T(title, size = 20, w = FontWeight.Bold) }, text = { InLang { TimeInput(s) } }, containerColor = pal.bg) } }

@Composable private fun Line(l: String, v: String, go: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = go), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(l); T(v, w = FontWeight.SemiBold) }

/** [fresh] is a reminder not saved yet, or one just understood from a sentence and already saved. */
@Composable fun NoteSheet(n0: Note, fresh: Boolean, close: () -> Unit) {
    val c = LocalContext.current; var n by remember(n0.id) { mutableStateOf(if (n0.every == 14) n0.copy(every = 7, step = 2) else n0) }; var pick by remember { mutableIntStateOf(0) }; val saved = Store.x.notes.any { it.id == n0.id }; val series = saved && n0.every > 0
    val z = Instant.ofEpochMilli(n.at).atZone(Store.zone); val leads = listOf(0 to tr("All’ora", "On time"), 10 to "10 min", 30 to "30 min", 60 to "1 h", 1440 to tr("1 giorno", "1 day"))
    Sheet(close) {
        T(if (fresh && saved) tr("Promemoria salvato", "Reminder saved") else if (fresh) tr("Nuovo promemoria", "New reminder") else tr("Promemoria", "Reminder"), size = 24, w = FontWeight.Bold)
        Input(n.text, tr("Cosa devo ricordarti", "What to remind you of"), Modifier.padding(vertical = 12.dp)) { n = n.copy(text = it.take(120)) }
        Line(tr("Giorno", "Day"), Txt.cap(day(z.toLocalDate()))) { pick = 1 }; Rule(); Line(tr("Ora", "Time"), clock(z.hour * 60 + z.minute)) { pick = 2 }; Rule()
        T(tr("Ripeti", "Repeat"), Modifier.padding(top = 12.dp, bottom = 8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { RHYTHM.forEach { e -> Chip(rhythm(e), n.every == e) { n = n.copy(every = e) } } }
        if (n.every == 1 || n.every == 7 || n.every == 30 || n.every == 365) Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {   // every second, third…
            T(tr("Ogni", "Every"), Modifier.weight(1f)); IconBtn(Icons.Filled.Remove, tr("Meno", "Less"), tint = if (n.step > 1) pal.ink else pal.dim) { if (n.step > 1) n = n.copy(step = n.step - 1) }
            T("${n.step} " + units(n.every, n.step), w = FontWeight.SemiBold); IconBtn(Icons.Filled.Add, tr("Più", "More")) { if (n.step < 30) n = n.copy(step = n.step + 1) } }
        if (n.every == 30) { val d = z.toLocalDate(); val k = Plan.nthOf(d, n.nth == 5)      // the same date, or the same weekday of the month
            Seg(listOf(tr("Il giorno ${d.dayOfMonth}", "On day ${d.dayOfMonth}"), Txt.cap(ordinal(k)) + " " + dowName(d)), if (n.nth != 0) 1 else 0, Modifier.padding(top = 6.dp), field = false) { n = n.copy(nth = if (it == 1) k else 0) } }
        if (n.every == 7 || n.every == 14) { val own = 1 shl (z.dayOfWeek.value - 1); val set = if (n.days == 0) own else n.days
            // the days of the week it comes on: none chosen means the day above
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(6.dp)) { dows().forEachIndexed { i, d -> val on = set shr i and 1 == 1
                Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) pal.ink else pal.soft).clickable(role = Role.Checkbox) { val k = set xor (1 shl i); if (k != 0) n = n.copy(days = if (Integer.bitCount(k) == 1 && k == own) 0 else k) }.semantics { contentDescription = java.time.DayOfWeek.of(i + 1).getDisplayName(java.time.format.TextStyle.FULL, Fmt.loc) + if (on) tr(", scelto", ", chosen") else "" }, Alignment.Center) { T(d.take(3), size = 13, w = FontWeight.Medium, c = if (on) pal.bg else pal.ink, lines = 1) } } } }
        if (n.every > 0) { Line(tr("Fino al", "Until"), if (n.until > 0) LocalDate.ofEpochDay(n.until).format(DateTimeFormatter.ofPattern("d MMM yyyy", Fmt.loc)) else tr("Sempre", "Always")) { pick = 3 }
            if (n.until > 0) Dim(tr("Togli la data di fine", "Remove the end date"), Modifier.clickable(role = Role.Button) { n = n.copy(until = 0) }.padding(vertical = 8.dp))
            // the coming turns: tap the ones known not to happen
            val turns = remember(n.at, n.every, n.days, n.step, n.nth, n.until, n.skips) { val l = ArrayList<LocalDate>(); var d = z.toLocalDate(); var k = 0
                while (k++ < 10 && (n.until <= 0 || d.toEpochDay() <= n.until)) { l.add(d); d = Plan.after(d, n.every, if (n.every == 7) n.days else 0, n.step, n.nth) }
                (l + n.skips.map { LocalDate.ofEpochDay(it) }).distinct().sorted() }
            T(tr("Date da saltare", "Dates to skip"), Modifier.padding(top = 12.dp)); Dim(tr("Tocca quelle in cui non serve.", "Tap the ones you do not need."), Modifier.padding(bottom = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { turns.forEach { d -> val e = d.toEpochDay(); val off = e in n.skips
                Chip(d.format(DateTimeFormatter.ofPattern(if (d.year == Store.today().year) "EEE d MMM" else "d MMM yy", Fmt.loc)), off) { n = n.copy(skips = if (off) n.skips - e else (n.skips + e).sorted()) } } } }
        T(tr("Avvisami", "Tell me"), Modifier.padding(top = 12.dp, bottom = 8.dp)); Seg(leads.map { it.second }, leads.indexOfFirst { it.first == n.lead }.coerceAtLeast(0), field = false) { n = n.copy(lead = leads[it].first) }
        if (n.lead > 0) Dim(tr("Prima dell’ora indicata.", "Before the time set."), Modifier.padding(top = 4.dp))
        Toggle(tr("Anche nel calendario del telefono", "Also in the phone’s calendar"), Store.s.cal && Cal.allowed(c), tr("Per esempio Google Calendar", "Google Calendar, for example")) { on -> if (on) Ask.calendar { Store.set(Store.s.copy(cal = true)) } else Store.set(Store.s.copy(cal = false)) }
        if (series) Btn(tr("Salta solo questa volta", "Skip this time only"), Modifier.fillMaxWidth().padding(top = 14.dp), soft = true) { Store.x.notes.firstOrNull { it.id == n0.id }?.let { old -> val m = Store.skip(old); saveNote(c, m); Due.clear(c, m.id) }; close() }
        Row(Modifier.padding(top = if (series) 8.dp else 14.dp), Arrangement.spacedBy(10.dp)) {
            if (saved) Btn(if (series) tr("Elimina serie", "Delete series") else tr("Elimina", "Delete"), Modifier.weight(1f), soft = true) { dropNote(c, Store.x.notes.firstOrNull { it.id == n.id } ?: n); close() } else Btn(tr("Annulla", "Cancel"), Modifier.weight(1f), soft = true) { close() }
            Btn(tr("Salva", "Save"), Modifier.weight(1f), bg = if (n.text.isBlank()) pal.dim else null) { if (n.text.isNotBlank()) { val keep = Store.x.notes.firstOrNull { it.id == n.id }?.event ?: n.event
                Store.set(Store.s.copy(lead = n.lead)); Ask.bell { }
                // tidy what no longer applies, and start on a day the series really has
                var m = n.copy(text = n.text.trim(), event = keep, days = if (n.every == 7 || n.every == 14) n.days else 0, until = if (n.every > 0) n.until else 0, step = if (n.every == 1 || n.every == 7 || n.every == 30 || n.every == 365) n.step else 1,
                    nth = if (n.every == 30 && n.nth != 0) Plan.nthOf(z.toLocalDate(), n.nth == 5) else 0)
                if (m.days != 0) { var d = z.toLocalDate(); while (m.days shr (d.dayOfWeek.value - 1) and 1 == 0) d = d.plusDays(1); m = m.copy(at = Store.minute(d, z.hour * 60 + z.minute)) }
                m = m.copy(skips = if (m.every > 0) m.skips.filter { it >= Store.today().toEpochDay() } else emptyList())
                if (m.every > 0 && Instant.ofEpochMilli(m.at).atZone(Store.zone).toLocalDate().toEpochDay() in m.skips) m = m.copy(at = Store.later(m))
                saveNote(c, m.copy(done = m.done && !(m.every > 0 && !Store.over(m, m.at)))); close() } }
        }
    }
    if (pick == 1) PickDate(z.toLocalDate(), { pick = 0 }, true) { d -> n = n.copy(at = z.with(d).toInstant().toEpochMilli()) }
    if (pick == 3) PickDate(if (n.until > 0) LocalDate.ofEpochDay(n.until) else z.toLocalDate().plusMonths(3), { pick = 0 }, true) { d -> n = n.copy(until = d.toEpochDay()) }
    if (pick == 2) PickTime(z.hour * 60 + z.minute, tr("Ora", "Time"), { pick = 0 }) { m -> n = n.copy(at = Store.minute(z.toLocalDate(), m)) }
}

/* ---------- medicines ---------- */

/** In Movement: the medicines, their times, and how many of today's are taken. */
@Composable fun MedsBlock() {
    var edit by remember { mutableStateOf<Med?>(null) }; val x = Store.x; val today = Store.today().toEpochDay()
    Column(pad) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Head(tr("Medicine", "Medicines"))
            Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { edit = Med(Store.id(), "", listOf(480)) }.padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Icon(Icons.Filled.Add, null, Modifier.size(20.dp)); T(tr("Nuova", "New"), w = FontWeight.Medium) } }
        if (x.meds.isEmpty()) Dim(tr("Aggiungi una medicina e i suoi orari: te la ricordo e la spunti in Oggi.", "Add a medicine and its times: I remind you and you tick it in Today."))
        x.meds.forEach { m -> val n = m.times.count { Plan.key(m.id, today, it) in x.taken }
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button) { edit = m }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { T(m.name, c = if (m.on) pal.ink else pal.dim, lines = 1); Dim(if (m.times.isEmpty()) tr("Nessun orario", "No times") else m.times.joinToString(", ") { clock(it) }) }
                if (!m.on) Dim(tr("In pausa", "Paused")) else if (m.times.isNotEmpty()) T(tr("$n di ${m.times.size} oggi", "$n of ${m.times.size} today"), size = 14, w = FontWeight.SemiBold, c = if (n == m.times.size) pal.move else pal.ink) }; Rule() }
    }
    edit?.let { MedSheet(it) { edit = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun MedSheet(m0: Med, close: () -> Unit) {
    val c = LocalContext.current; var m by remember(m0.id) { mutableStateOf(m0) }; var pick by remember { mutableStateOf(false) }; val saved = Store.x.meds.any { it.id == m0.id }
    Sheet(close) {
        T(if (saved) tr("Medicina", "Medicine") else tr("Nuova medicina", "New medicine"), size = 24, w = FontWeight.Bold)
        Input(m.name, tr("Nome, per esempio Vitamina D", "Name, for example Vitamin D"), Modifier.padding(vertical = 12.dp)) { m = m.copy(name = it.take(40)) }
        T(tr("Orari, ogni giorno", "Times, every day"), Modifier.padding(bottom = 8.dp)); Dim(tr("Tocca un orario per toglierlo.", "Tap a time to remove it."), Modifier.padding(bottom = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { m.times.sorted().forEach { t -> Chip(clock(t)) { m = m.copy(times = m.times - t) } }; if (m.times.size < 8) Chip(tr("Aggiungi", "Add"), icon = Icons.Filled.Add) { pick = true } }
        if (saved) Toggle(tr("Attiva", "Active"), m.on, tr("Spenta resta in elenco ma non avvisa", "When off it stays listed but gives no alert")) { m = m.copy(on = it) }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
            if (saved) Btn(tr("Elimina", "Delete"), Modifier.weight(1f), soft = true) { Store.dropMed(m.id); Due.plan(c); close() } else Btn(tr("Annulla", "Cancel"), Modifier.weight(1f), soft = true) { close() }
            Btn(tr("Salva", "Save"), Modifier.weight(1f), bg = if (m.name.isBlank()) pal.dim else null) { if (m.name.isNotBlank()) { Store.put(m.copy(name = m.name.trim())); Ask.bell { }; Due.plan(c); close() } }
        }
    }
    if (pick) PickTime(if (m.times.isEmpty()) 480 else (m.times.max() + 240).coerceAtMost(1380), tr("Orario", "Time"), { pick = false }) { t -> m = m.copy(times = (m.times + t).distinct().sorted()) }
}

/* ---------- water ---------- */

/** In Food: one tap for each glass. A glass is a normal entry of water, so the voice counts too. */
@Composable fun Water() {
    val ml = remember(Store.rev) { Store.waterMl() }; val n = ml / Store.GLASS; val aim = Store.s.glasses
    Column(pad.padding(top = 16.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(tr("Acqua oggi", "Water today"), w = FontWeight.SemiBold); Dim(tr("${Fmt.n(n, if (n % 1 == 0.0) 0 else 1)} bicchieri su $aim, ${Fmt.n(ml / 1000, 1)} l", "${Fmt.n(n, if (n % 1 == 0.0) 0 else 1)} of $aim glasses, ${Fmt.n(ml / 1000, 1)} l")) }
            if (ml > 0) IconBtn(Icons.Filled.Remove, tr("Togli un bicchiere", "Remove a glass")) { Store.glass(false) }
            Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(pal.soft).clickable(role = Role.Button) { Store.glass(true) }.semantics { contentDescription = tr("Aggiungi un bicchiere", "Add a glass") }.padding(start = 12.dp, end = 16.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Icon(Icons.Filled.Add, null, Modifier.size(20.dp)); T(tr("Bicchiere", "Glass"), w = FontWeight.Medium) }
        }
        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(pal.soft)) { Box(Modifier.fillMaxWidth((n / aim).coerceIn(0.0, 1.0).toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(streak(pal.money))) }
    }
}

/* ---------- saving goals ---------- */

private fun month(d: Long) = Txt.cap(LocalDate.ofEpochDay(d).format(DateTimeFormatter.ofPattern("MMM yyyy", Fmt.loc)))

/** In Money, only when turned on: each goal, how far it is, and what to put aside a month to get there in time. */
@Composable fun GoalsBlock() {
    var edit by remember { mutableStateOf<Goal?>(null) }; val today = Store.today()
    Column(pad) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Head(tr("Obiettivi di risparmio", "Saving goals"))
            Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { edit = Goal(Store.id(), "", 0) }.padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Icon(Icons.Filled.Add, null, Modifier.size(20.dp)); T(tr("Nuovo", "New"), w = FontWeight.Medium) } }
        if (Store.x.goals.isEmpty()) Dim(tr("Per esempio “Vacanza, 1.500 € entro giugno”: ti dico quanto mettere da parte al mese.", "For example “Holiday, €1,500 by June”: I tell you what to put aside each month."))
        Store.x.goals.forEach { g -> val per = Plan.monthly(g, today); val done = g.saved >= g.target && g.target > 0
            Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { edit = g }) {
                Meter(g.name, "${Fmt.eur0(g.saved.toDouble())} / ${Fmt.eur0(g.target.toDouble())}", if (g.target > 0) g.saved.toDouble() / g.target else 0.0, pal.move)
                Dim(if (done) tr("Raggiunto.", "Reached.") else if (per > 0) tr("${Fmt.eur0(per.toDouble())} al mese fino a ${month(g.due)}", "${Fmt.eur0(per.toDouble())} a month until ${month(g.due)}") else tr("Mancano ${Fmt.eur0((g.target - g.saved).toDouble())}", "${Fmt.eur0((g.target - g.saved).toDouble())} to go")) } }
    }
    edit?.let { GoalSheet(it) { edit = null } }
}

@Composable private fun GoalSheet(g0: Goal, close: () -> Unit) {
    var g by remember(g0.id) { mutableStateOf(g0) }; var pick by remember { mutableStateOf(false) }; var more by remember { mutableStateOf(0.0) }; var bump by remember { mutableIntStateOf(0) }; val saved = Store.x.goals.any { it.id == g0.id }
    Sheet(close) {
        T(if (saved) tr("Obiettivo", "Goal") else tr("Nuovo obiettivo", "New goal"), size = 24, w = FontWeight.Bold)
        Input(g.name, tr("Nome, per esempio Vacanza", "Name, for example Holiday"), Modifier.padding(vertical = 12.dp)) { g = g.copy(name = it.take(40)) }
        Field(tr("Quanto ti serve", "How much you need")) { Num("gt", g.target / 100.0, "€", tr("Quanto ti serve", "How much you need"), blankZero = true, money = true) { if (it >= 0 && it < 1e8) g = g.copy(target = Math.round(it * 100)) } }
        Field(tr("Già messi da parte", "Already put aside")) { Num("gs$bump", g.saved / 100.0, "€", tr("Già messi da parte", "Already put aside"), blankZero = true, money = true) { if (it >= 0 && it < 1e8) g = g.copy(saved = Math.round(it * 100)) } }
        if (saved) Field(tr("Aggiungi", "Add"), tr("Quello che metti da parte adesso", "What you put aside now")) { Num("ga$bump", 0.0, "€", tr("Aggiungi", "Add"), 72.dp, blankZero = true, money = true) { more = it }; Btn("+", soft = true) { if (more > 0 && more < 1e8) { g = g.copy(saved = g.saved + Math.round(more * 100)); more = 0.0; bump++ } } }
        Line(tr("Entro", "By"), if (g.due > 0) Txt.cap(LocalDate.ofEpochDay(g.due).format(DateTimeFormatter.ofPattern("d MMM yyyy", Fmt.loc))) else tr("Nessuna data", "No date")) { pick = true }
        if (g.due > 0) Dim(tr("Togli la data", "Remove the date"), Modifier.clickable(role = Role.Button) { g = g.copy(due = 0) }.padding(vertical = 8.dp))
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
            if (saved) Btn(tr("Elimina", "Delete"), Modifier.weight(1f), soft = true) { Store.dropGoal(g.id); close() } else Btn(tr("Annulla", "Cancel"), Modifier.weight(1f), soft = true) { close() }
            Btn(tr("Salva", "Save"), Modifier.weight(1f), bg = if (g.name.isBlank() || g.target <= 0) pal.dim else null) { if (g.name.isNotBlank() && g.target > 0) { Store.put(g.copy(name = g.name.trim())); close() } }
        }
    }
    if (pick) PickDate(if (g.due > 0) LocalDate.ofEpochDay(g.due) else Store.today().plusMonths(6), { pick = false }, true) { g = g.copy(due = it.toEpochDay()) }
}

/* ---------- costs that come back ---------- */

@Composable fun RepeatsPage(close: () -> Unit) {
    var edit by remember { mutableStateOf<Repeat?>(null) }; val l = Store.x.repeats.sortedBy { it.day }
    Page(tr("Spese ricorrenti", "Repeated costs"), close) {
        Dim(tr("Abbonamenti, affitto, rate, stipendio: li scrivi una volta e Orma li registra da solo nel giorno giusto.", "Subscriptions, rent, instalments, salary: write them once and Orma logs them by itself on the right day."))
        if (l.any { it.on && it.amount < 0 }) { val m = Plan.perMonth(l); Three(tr("Al mese", "A month") to Fmt.eur0(m.toDouble()), tr("All’anno", "A year") to Fmt.eur0(m * 12.0)) }
        l.forEach { r -> Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button) { edit = r }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(r.note, c = if (r.on) pal.ink else pal.dim, lines = 1); Dim(if (!r.on) tr("In pausa", "Paused") else every(r.months) + tr(", prossima ", ", next ") + day(LocalDate.ofEpochDay(r.next))) }
            T((if (r.amount > 0) "+" else "") + Fmt.eur(r.amount), w = FontWeight.SemiBold, lines = 1) }; Rule() }
        Btn(tr("Nuova spesa ricorrente", "New repeated cost"), Modifier.fillMaxWidth().padding(top = 18.dp)) { edit = Repeat(Store.id(), "", 0, "abbonamenti", Store.today().dayOfMonth.coerceAtMost(28)) }
    }
    edit?.let { RepeatSheet(it) { edit = null } }
}
private fun every(m: Int) = when (m) { 1 -> tr("Ogni mese", "Every month"); 12 -> tr("Ogni anno", "Every year"); else -> tr("Ogni $m mesi", "Every $m months") }

@Composable private fun RepeatSheet(r0: Repeat, close: () -> Unit) {
    var r by remember(r0.id) { mutableStateOf(r0) }; var income by remember { mutableStateOf(r0.amount > 0) }; var amount by remember { mutableStateOf(kotlin.math.abs(r0.amount)) }
    val saved = Store.x.repeats.any { it.id == r0.id }; val months = listOf(1, 3, 12); val ok = r.note.isNotBlank() && amount > 0
    Sheet(close) {
        T(if (saved) tr("Spesa ricorrente", "Repeated cost") else tr("Nuova spesa ricorrente", "New repeated cost"), size = 24, w = FontWeight.Bold)
        Seg(listOf(tr("Spesa", "Cost"), tr("Entrata", "Income")), if (income) 1 else 0, Modifier.padding(top = 12.dp), field = false) { income = it == 1 }
        Input(r.note, tr("Nome, per esempio Netflix", "Name, for example Netflix"), Modifier.padding(vertical = 12.dp)) { r = r.copy(note = it.take(40)) }
        Field(tr("Importo", "Amount")) { Num("ra", amount / 100.0, "€", tr("Importo", "Amount"), blankZero = true, money = true) { if (it >= 0 && it < 1e8) amount = Math.round(it * 100) } }
        if (!income) Row(Modifier.padding(vertical = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Store.cats.sortedBy { it.id != r.cat }.forEach { k -> Chip(Store.catName(k.id), k.id == r.cat) { r = r.copy(cat = k.id) } } }
        Field(tr("Giorno del mese", "Day of the month"), tr("Da 1 a 28", "From 1 to 28")) { Num("rd", r.day.toDouble(), "", tr("Giorno del mese", "Day of the month"), 60.dp) { if (it in 1.0..28.0) r = r.copy(day = it.toInt()) } }
        Seg(months.map { every(it) }, months.indexOf(r.months).coerceAtLeast(0), Modifier.padding(top = 8.dp), field = false) { r = r.copy(months = months[it]) }
        if (saved) Toggle(tr("Attiva", "Active"), r.on, tr("Spenta non registra nulla", "When off nothing is logged")) { r = r.copy(on = it) }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
            if (saved) Btn(tr("Elimina", "Delete"), Modifier.weight(1f), soft = true) { Store.dropRepeat(r.id); close() } else Btn(tr("Annulla", "Cancel"), Modifier.weight(1f), soft = true) { close() }
            Btn(tr("Salva", "Save"), Modifier.weight(1f), bg = if (ok) null else pal.dim) { if (ok) {
                // a new one, or one moved to another day or rhythm, or switched back on, starts from its next day: nothing is written for the past
                val restart = !saved || r.day != r0.day || r.months != r0.months || r.on && !r0.on
                Store.put(r.copy(note = r.note.trim(), amount = if (income) amount else -amount, next = if (restart) Plan.first(r.day, Store.today()).toEpochDay() else r.next)); close() } }
        }
        Dim(tr("Le registrazioni già fatte restano tra i movimenti: le modifichi o le elimini lì.", "Entries already logged stay among your transactions: change or delete them there."), Modifier.padding(top = 10.dp))
    }
}
