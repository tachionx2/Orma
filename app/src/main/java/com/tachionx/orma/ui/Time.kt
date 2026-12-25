@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
package com.tachionx.orma.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tachionx.orma.core.*
import com.tachionx.orma.data.Store
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val Ink = Color(0xFF141413)

/** Tap an activity and its clock runs; tap again and it stops. Several can run together. */
@Composable fun TimeTab(nav: Nav, open: (List<Long>) -> Unit, start: (String) -> Unit, stop: (String) -> Unit, export: (Boolean, Boolean, LocalDate, LocalDate, String) -> Unit) {
    Store.rev; val r = nav.range; val today = Store.today(); val z = Store.zone; val (a, b) = Periods.span(r, nav.off, today); val k = Periods.buckets(r, a, b)
    val tasks = Store.tasks.filter { !it.hidden }; val run = Store.running; val now = ticking(run.isNotEmpty())
    var only by remember { mutableStateOf<String?>(null) }; var edit by remember { mutableStateOf<Task?>(null) }; var add by remember { mutableStateOf(false) }
    val from = TimeStats.at(a, z); val to = TimeStats.at(b, z)
    val here = remember(Store.rev, a, b) { Store.entries.filter { it.kind == Entry.TIME && it.t < to && (it.end == 0L || it.end > from) } }
    val all = TimeStats.spans(here, now); val sp = if (only == null) all else all.filter { it.task == only }
    val v = k.map { x -> if (r == Range.DAY) { val h = TimeStats.at(x.a, z); fun edge(n: Int) = x.a.atStartOfDay().plusHours(n.toLong()).atZone(z).toInstant().toEpochMilli()
        TimeStats.sum(sp, if (x.hour == 0) h else edge(x.hour), edge(x.hour + 3)).toDouble() } else TimeStats.sum(sp, TimeStats.at(x.a, z), TimeStats.at(x.b, z)).toDouble() }
    val sum = TimeStats.sum(sp, from, to); val real = TimeStats.union(sp, from, to); val d0 = TimeStats.at(today, z); val d1 = TimeStats.at(today.plusDays(1), z); val todaySp = remember(Store.rev, now / 1000) { TimeStats.spans(Store.entries.filter { it.kind == Entry.TIME && (it.end == 0L || it.end > d0) }, now) }
    val used = Periods.dates(a, b, today).count { TimeStats.sum(sp, TimeStats.at(it, z), TimeStats.at(it.plusDays(1), z)) > 0 }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Field0(nav, pal.time, a, b, k, Fmt.dur(if (nav.sel in v.indices) v[nav.sel].toLong() else sum), only?.let { Store.task(it)?.name } ?: tr("in tutte le attività", "in all activities"), v, 0.0, false, { Fmt.dur(it.toLong()) }, top = {
            if (tasks.isEmpty()) Empty() else FlowRow(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), maxItemsInEachRow = if (tight) 1 else 2) {
                tasks.forEach { t -> val e = run.firstOrNull { it.cat == t.id }; Tile(t, e, now, TimeStats.sum(todaySp.filter { it.task == t.id }, d0, d1), Modifier.weight(1f), { edit = t }) { if (e == null) start(t.id) else stop(t.id) } }
                if (!tight && tasks.size % 2 == 1) Spacer(Modifier.weight(1f))
            }
            if (tasks.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                T(tr("▶ avvia, ■ ferma. Tocca il nome per modificare", "▶ starts, ■ stops. Tap the name to edit"), Modifier.weight(1f), 13)
                Row(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(.15f)).clickable(role = Role.Button) { edit = Task("", "") }.padding(start = 10.dp, end = 14.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Icon(Icons.Filled.Add, null, Modifier.size(20.dp)); T(tr("Nuova", "New"), w = FontWeight.Medium) }
            }
        }) }
        item { NotesBlock() }      // right under the timers, so "Nuovo" shows without scrolling
        if (Store.tasks.isNotEmpty()) item {
            if (all.map { it.task }.distinct().size > 1 || only != null) Row(Modifier.padding(top = 14.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) {
                Chip(tr("Tutte", "All"), only == null) { only = null }; all.map { it.task }.distinct().mapNotNull { Store.task(it) }.sortedBy { it.sort }.forEach { t -> Chip(t.name, only == t.id) { only = if (only == t.id) null else t.id } } }
            Three(tr("Somma", "Sum") to Fmt.dur(sum), tr("Tempo reale", "Real time") to Fmt.dur(real), tr("Media al giorno", "Daily average") to Fmt.dur(if (used > 0) sum / used else 0))
            if (sum - real > 60000) Dim(tr("La somma supera il tempo reale perché alcune attività si sono sovrapposte.", "The sum is more than real time because some activities overlapped."), pad.padding(top = 12.dp))
            val by = all.groupBy { it.task }.map { (t, l) -> t to TimeStats.sum(l, from, to) }.filter { it.second >= 30000 }.sortedByDescending { it.second }; val tot = by.sumOf { it.second }
            if (by.isNotEmpty() && only == null) Column(pad) { Head(tr("Dove va il tempo", "Where time goes")); by.forEach { (t, x) -> Meter(Store.task(t)?.name ?: "?", "${Fmt.dur(x)}, ${Fmt.n(x * 100.0 / tot)}%", x.toDouble() / by[0].second, taskColor(t)) } }
            Row(pad.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Head(tr("Registrazioni", "Entries")); ExportMenu { all, pdf -> export(all, pdf, a, b, exportName(r, a, b)) } }
            Btn(tr("Aggiungi a mano", "Add by hand"), pad.fillMaxWidth().padding(vertical = 6.dp), soft = true) { add = true }
            if (here.isEmpty()) Dim(tr("Niente registrato in questo periodo.", "Nothing logged in this period."), pad.padding(top = 8.dp))
        }
        rows(if (only == null) here else here.filter { it.cat == only }, open)
        val old = Store.tasks.filter { it.hidden }
        if (old.isNotEmpty()) item { Column(pad) { Head(tr("Archiviate", "Archived")); old.forEach { t -> Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { edit = t }, Arrangement.SpaceBetween, Alignment.CenterVertically) { T(t.name, c = pal.dim); Icon(Icons.Filled.Edit, tr("Modifica", "Edit"), Modifier.size(20.dp), pal.dim) }; Rule() } } }
    }
    edit?.let { TaskSheet(it) { edit = null } }
    if (add) Manual(tasks.ifEmpty { Store.tasks }, when { nav.off == 0 && nav.sel !in k.indices -> today; nav.sel in k.indices && r != Range.DAY && !k[nav.sel].a.isAfter(today) -> k[nav.sel].a; else -> a }) { add = false }
}

@Composable private fun Empty() = Column(Modifier.padding(bottom = 18.dp)) {
    T(tr("Cosa vuoi misurare?", "What do you want to time?"), size = 26, w = FontWeight.Bold); T(tr("Tocca un’attività per crearla. Poi ▶ la avvia e ■ la ferma, anche più d’una insieme.", "Tap an activity to create it. Then ▶ starts it and ■ stops it, several at once if you like."), Modifier.padding(top = 4.dp, bottom = 12.dp))
    var own by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(tr("Lavoro", "Work"), tr("Studio", "Study"), tr("Riunioni", "Meetings"), tr("Lettura", "Reading"), tr("Musica", "Music"), tr("Casa", "Home")).forEach { n -> Box(Modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(.15f)).clickable(role = Role.Button) { Store.addTask(n) }.padding(horizontal = 16.dp), Alignment.Center) { T(n, w = FontWeight.Medium) } }
        Box(Modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(Color.White).clickable(role = Role.Button) { own = true }.padding(horizontal = 16.dp), Alignment.Center) { T(tr("Un’altra", "Another"), w = FontWeight.SemiBold, c = Ink) }
    }
    if (own) TaskSheet(Task("", "")) { own = false }
}

/** Only the round button starts and stops, so a brush of the hand on the name does nothing to the clock; the name opens the activity. */
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun Tile(t: Task, e: Entry?, now: Long, day: Long, m: Modifier, edit: () -> Unit, tap: () -> Unit) {
    val on = e != null; val fg = if (on) Ink else Color.White; val hap = LocalHapticFeedback.current
    Row(m.height(68.dp).clip(RoundedCornerShape(16.dp)).background(if (on) Color.White else Color.White.copy(.15f)), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).fillMaxHeight().combinedClickable(onClickLabel = tr("Modifica", "Edit"), role = Role.Button, onLongClick = edit, onClick = edit).padding(start = 12.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Box(Modifier.size(9.dp).clip(CircleShape).background(taskColors[t.color.mod(8)])); T(t.name, w = FontWeight.SemiBold, c = fg, lines = 1) }
            if (e != null) T(Fmt.watch(now - e.t), size = 19, w = FontWeight.Bold, c = fg, lines = 1) else T(tr("oggi ", "today ") + Fmt.dur(day), size = 13, c = fg.copy(.9f), lines = 1)
        }
        Box(Modifier.fillMaxHeight().width(60.dp).clickable(role = Role.Button) { hap.performHapticFeedback(HapticFeedbackType.LongPress); tap() }.semantics { contentDescription = (if (on) tr("Ferma ", "Stop ") else tr("Avvia ", "Start ")) + t.name }, Alignment.Center) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(if (on) pal.time else Color.White.copy(.2f)), Alignment.Center) { Icon(if (on) Icons.Filled.Stop else Icons.Filled.PlayArrow, null, Modifier.size(24.dp), Color.White) } }
    }
}

/** Create, rename, recolour, archive or delete an activity. */
@Composable private fun TaskSheet(t: Task, close: () -> Unit) {
    val isNew = t.id.isEmpty(); var n by remember { mutableStateOf(t.name) }; var c by remember { mutableIntStateOf(if (isNew) -1 else t.color) }; var sure by remember { mutableStateOf(false) }
    val used = remember(Store.rev) { Store.entries.count { it.kind == Entry.TIME && it.cat == t.id } }
    Sheet(close) {
        T(if (isNew) tr("Nuova attività", "New activity") else tr("Modifica attività", "Edit activity"), size = 24, w = FontWeight.Bold); Input(n, tr("Nome, per esempio Lavoro", "Name, for example Work"), Modifier.padding(vertical = 14.dp)) { n = it.take(40) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { taskColors.forEachIndexed { i, x -> Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(if (i == c) pal.soft else Color.Transparent).clickable(role = Role.RadioButton) { c = i }.semantics { contentDescription = tr("Colore ", "Colour ") + (i + 1) }, Alignment.Center) { Box(Modifier.size(if (i == c) 30.dp else 24.dp).clip(CircleShape).background(x)) } } }
        Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(10.dp)) { Btn(tr("Annulla", "Cancel"), Modifier.weight(1f), soft = true) { close() }; Btn(tr("Salva", "Save"), Modifier.weight(1f), bg = if (n.isBlank()) pal.dim else null) { if (n.isNotBlank()) { if (isNew) Store.addTask(n).let { x -> if (c >= 0) Store.putTask(x.copy(color = c)) } else Store.putTask(t.copy(name = n.trim(), color = c)); close() } } }
        if (!isNew) {
            Spacer(Modifier.height(18.dp)); Rule()
            if (used > 0) Field(if (t.hidden) tr("Riporta tra le attive", "Bring back") else tr("Archivia", "Archive"), tr("Sparisce dai pulsanti, le statistiche restano", "Leaves the buttons, keeps the statistics")) { Btn(if (t.hidden) tr("Riporta", "Restore") else tr("Archivia", "Archive"), soft = true) { Store.stopTask(t.id); Store.putTask(t.copy(hidden = !t.hidden)); close() } }
            Field(tr("Elimina", "Delete"), if (used == 0) tr("Non ha registrazioni", "It has no entries") else tr("Cancella anche $used registrazioni. Non si può annullare", "Also deletes $used entries. This can’t be undone")) { Btn(if (sure || used == 0) tr("Elimina", "Delete") else tr("Elimina…", "Delete…"), bg = if (sure) pal.food else null, fg = if (sure) Color.White else null, soft = !sure) { if (sure || used == 0) { Store.deleteTask(t.id); close() } else sure = true } }
            if (sure) Dim(tr("Tocca di nuovo per confermare.", "Tap again to confirm."), Modifier.padding(top = 6.dp))
        }
    }
}

/** One entry by hand: activity, day, start and end, or how long. */
@Composable private fun Manual(tasks: List<Task>, day: LocalDate, close: () -> Unit) {
    val now = remember { System.currentTimeMillis() }; var pick by remember { mutableStateOf(false) }
    var e by remember { mutableStateOf(Store.span(tasks.firstOrNull()?.id ?: "", day, if (day == Store.today()) -1 else 540, 60, now).let { x -> x.copy(t = x.t - x.t % 60000, end = x.end - x.end % 60000) }) }
    val d = Instant.ofEpochMilli(e.t).atZone(Store.zone).toLocalDate()
    Sheet(close) {
        T(tr("Aggiungi tempo", "Add time"), size = 24, w = FontWeight.Bold)
        Timed(e, { e = it }, null)
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { pick = true }, Arrangement.SpaceBetween, Alignment.CenterVertically) { T(tr("Giorno", "Day")); T(Txt.cap(d.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Fmt.loc))), w = FontWeight.SemiBold) }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) { Btn(tr("Annulla", "Cancel"), Modifier.weight(1f), soft = true) { close() }; Btn(tr("Salva", "Save"), Modifier.weight(1f)) { if (e.cat.isNotEmpty() && e.end > e.t) { Store.add(listOf(e)); close() } } }
    }
    if (pick) PickDate(d, { pick = false }) { n -> val t = Instant.ofEpochMilli(e.t).atZone(Store.zone).with(n).toInstant().toEpochMilli(); e = e.copy(t = t, end = e.end + t - e.t) }
}

/** The fields of a time entry. Changing the length moves the end; an end before the start is the next day. */
@Composable fun Timed(e: Entry, on: (Entry) -> Unit, remove: (() -> Unit)?) {
    var pick by remember { mutableIntStateOf(0) }; var bump by remember { mutableIntStateOf(0) }; val z = Store.zone; val running = e.end == 0L
    val l = remember(e.id) { Store.tasks.filter { !it.hidden || it.id == e.cat }.sortedBy { it.id != e.cat } }
    Column(Modifier.padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { l.forEach { t -> Chip(t.name, t.id == e.cat) { if (!(running && Store.running.any { it.cat == t.id })) on(e.copy(cat = t.id)) } } }; if (remove != null) IconBtn(Icons.Filled.Close, tr("Togli", "Remove"), tint = pal.dim) { remove() } }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
            @Composable fun box(label: String, v: String, i: Int) = Column(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(pal.soft).clickable(role = Role.Button) { pick = i }.padding(14.dp, 9.dp)) { T(label, size = 13, c = pal.dim); T(v, size = 20, w = FontWeight.Bold) }
            box(tr("Inizio", "Start"), Fmt.hour(e.t), 1); box(tr("Fine", "End"), if (running) tr("in corso", "running") else Fmt.hour(e.end), 2)
        }
        if (!running) Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(tr("Durata", "Length")); val m = (e.end - e.t) / 60000
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Num(e.id to "h$bump", (m / 60).toDouble(), "h", tr("Ore", "Hours"), 56.dp) { h -> if (h in 0.0..24.0) { val x = Math.round(h * 60) + if (h % 1.0 == 0.0) m % 60 else 0; if (x in 1..1440) on(e.copy(end = e.t + x * 60000)) } }; Num(e.id to "m$bump", (m % 60).toDouble(), "min", tr("Minuti", "Minutes"), 56.dp) { q -> if (q in 0.0..59.0) { val x = m / 60 * 60 + q.toLong(); if (x in 1..1440) on(e.copy(end = e.t + x * 60000)) } } } }
    }
    if (pick > 0) { val c = Instant.ofEpochMilli(if (pick == 1) e.t else if (running) System.currentTimeMillis() else e.end).atZone(z); val s = rememberTimePickerState(c.hour, c.minute, true); val i = pick
        InLang { AlertDialog({ pick = 0 }, { TextButton({ val t = LocalTime.of(s.hour, s.minute); val now = System.currentTimeMillis(); val a = Instant.ofEpochMilli(e.t).atZone(z)
            if (i == 1) { val n = a.with(t).toInstant().toEpochMilli(); if (running) on(e.copy(t = if (n <= now) n else a.minusDays(1).with(t).toInstant().toEpochMilli())) else on(e.copy(t = n, end = (0L..1L).map { k -> Instant.ofEpochMilli(e.end).atZone(z).toLocalTime().let { x -> a.toLocalDate().plusDays(k).atTime(x).atZone(z).toInstant().toEpochMilli() } }.first { it > n })) }
            else on(e.copy(end = (0L..1L).map { k -> a.toLocalDate().plusDays(k).atTime(t).atZone(z).toInstant().toEpochMilli() }.first { it > e.t }))
            bump++; pick = 0 }) { T("OK", w = FontWeight.SemiBold) } }, dismissButton = { TextButton({ pick = 0 }) { T(tr("Annulla", "Cancel")) } }, title = { T(if (i == 1) tr("Inizio", "Start") else tr("Fine", "End"), size = 20, w = FontWeight.Bold) }, text = { InLang { TimeInput(s) } }, containerColor = pal.bg) } }
}
