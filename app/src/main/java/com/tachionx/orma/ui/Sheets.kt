@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
package com.tachionx.orma.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tachionx.orma.Mark
import com.tachionx.orma.core.*
import com.tachionx.orma.data.Category
import com.tachionx.orma.data.Store
import com.tachionx.orma.sys.Alerts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable fun Sheet(close: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true), containerColor = pal.bg, contentColor = pal.ink) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).imePadding(), content = content)
}

/** What was understood. It is already saved: here it can be corrected, undone or completed. */
@Composable fun Card(ids: List<Long>, unknown: List<String>, fresh: Boolean, note: String, ask: (Entry) -> Unit, pick: (String) -> Unit, create: NewTask?, make: (NewTask) -> Unit, close: () -> Unit) {
    Store.rev; val l = ids.mapNotNull { i -> Store.entries.firstOrNull { it.id == i } }
    LaunchedEffect(l.isEmpty(), ids) { if (ids.isNotEmpty() && l.isEmpty()) close() }
    Sheet(close) {
        T(if (l.isEmpty() && create != null) tr("Nuova attività?", "New activity?") else if (l.isEmpty()) tr("Non ho capito", "I didn’t get that") else if (fresh) tr("Capito", "Got it") else tr("Modifica", "Edit"), size = 24, w = FontWeight.Bold)
        if (note.isNotEmpty()) Dim(note, Modifier.padding(top = 4.dp))
        l.forEach { key(it.id) { Editor(it) } }
        if (l.isNotEmpty()) When(l)
        if (create != null) { var n by remember { mutableStateOf(create.name) }
            T(tr("Non è ancora tra le tue attività. La creo?", "It isn’t among your activities yet. Create it?"), Modifier.padding(top = 10.dp)); if (create.minutes > 0) Dim(Fmt.dur(create.minutes * 60000L) + if (create.start >= 0) tr(", dalle ", ", from ") + "%d:%02d".format(create.start / 60, create.start % 60) else "")
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Input(n, tr("Nome dell’attività", "Activity name"), Modifier.weight(1f)) { n = it.take(40) }; Btn(if (create.run) tr("Crea e avvia", "Create and start") else tr("Crea", "Create"), bg = pal.time, fg = androidx.compose.ui.graphics.Color.White) { if (n.isNotBlank()) make(NewTask(n, create.start, create.minutes, create.run)) } } }
        if (unknown.isNotEmpty()) {
            val u = unknown.joinToString(", "); T(if (l.isEmpty()) "“$u”" else tr("Non riconosciuto: ", "Not recognised: ") + u, Modifier.padding(top = 16.dp))
            FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                Chip(tr("È un cibo", "It’s food"), icon = Icons.Filled.Add) { pick(unknown.joinToString(" ")) }
                if (l.isEmpty()) Chip(tr("È una spesa", "It’s an expense"), icon = Icons.Filled.Add) { ask(Entry(kind = Entry.MONEY, t = System.currentTimeMillis(), cat = "altro", note = Txt.cap(unknown.joinToString(" ")))) }
            }
            if (l.isEmpty()) Dim(tr("Funziona bene così: “12 euro di benzina”, “una mela”, “corso 30 minuti”.", "This works well: “12 euros on petrol”, “an apple”, “ran 30 minutes”."), Modifier.padding(top = 12.dp))
        }
        if (l.isNotEmpty()) effect(l).let { if (it.isNotEmpty()) T(it, Modifier.padding(top = 16.dp), w = FontWeight.SemiBold) }
        Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(10.dp)) {
            if (l.isNotEmpty()) Btn(if (fresh) tr("Annulla", "Undo") else tr("Elimina", "Delete"), Modifier.weight(1f), soft = true) { Store.remove(ids); close() }
            Btn(if (l.isEmpty()) tr("Annulla", "Cancel") else tr("Fatto", "Done"), Modifier.weight(1f), soft = l.isEmpty()) { close() }
        }
    }
}
/** An expense whose amount is still missing: nothing is saved until it is typed. */
@Composable fun Ask(e: Entry, note: String, save: (Entry) -> Unit, close: () -> Unit) = Sheet(close) {
    var n by remember { mutableStateOf(e.note) }; var x by remember { mutableDoubleStateOf(0.0) }
    T(tr("Quanto hai speso?", "How much did you spend?"), size = 24, w = FontWeight.Bold); if (note.isNotEmpty()) Dim(note, Modifier.padding(top = 4.dp))
    Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Input(n, tr("Descrizione", "Description"), Modifier.weight(1f)) { n = it.take(80) }; Num("ask", 0.0, "€", tr("Importo", "Amount"), 100.dp, blankZero = true) { x = it } }
    Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(10.dp)) { Btn(tr("Annulla", "Cancel"), Modifier.weight(1f), soft = true) { close() }; Btn(tr("Salva", "Save"), Modifier.weight(1f), bg = if (x > 0) null else pal.dim) { if (x > 0 && x < 1e8) save(e.copy(note = n, amount = -Math.round(x * 100))) } }
}
private fun effect(l: List<Entry>): String { val k = l.map { it.kind }.toSet(); val o = ArrayList<String>(); val b = Store.budget()
    if (Entry.MONEY in k && b.budget > 0) o.add(if (b.leftToday >= 0) tr("Oggi ti restano ${Fmt.eur(b.leftToday)}.", "You have ${Fmt.eur(b.leftToday)} left today.") else tr("Oggi sei oltre di ${Fmt.eur(-b.leftToday)}.", "You are ${Fmt.eur(-b.leftToday)} over today."))
    if (Entry.FOOD in k || Entry.SPORT in k) { val q = Alerts.kcalLeft(); o.add(if (q >= 0) tr("Oggi ti restano ${Fmt.n(q)} kcal.", "You have ${Fmt.n(q)} kcal left today.") else tr("Oggi sei oltre di ${Fmt.n(-q)} kcal.", "You are ${Fmt.n(-q)} kcal over today.")) }
    return o.joinToString(" ") }

@Composable private fun When(l: List<Entry>) {
    var open by remember { mutableStateOf(false) }; val d = Store.ledger().dateOf(l[0].t)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { open = true }, Arrangement.SpaceBetween, Alignment.CenterVertically) { T(tr("Quando", "When")); T(if (d == Store.today()) tr("Oggi", "Today") else d.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Fmt.loc)), w = FontWeight.SemiBold) }
    if (open) PickDate(d, { open = false }) { nd -> l.forEach { e -> val t = Instant.ofEpochMilli(e.t).atZone(Store.zone).with(nd).toInstant().toEpochMilli(); Store.update(e.copy(t = t, end = if (e.end == 0L) 0L else e.end + t - e.t)) } }
}

@Composable private fun Editor(e: Entry) {
    val bin: @Composable () -> Unit = { IconBtn(Icons.Filled.Close, tr("Togli", "Remove"), tint = pal.dim) { Store.remove(listOf(e.id)) } }
    @Composable fun line(name: String, sub: String, c: @Composable () -> Unit) { if (tight) Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(name); if (sub.isNotEmpty()) Dim(sub) }; bin() }; Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { c() } }
        else Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(name); if (sub.isNotEmpty()) Dim(sub) }; c(); bin() } }
    when (e.kind) {
        Entry.MONEY -> Column(Modifier.padding(vertical = 8.dp)) {
            var n by remember { mutableStateOf(e.note) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Input(n, tr("Descrizione", "Description"), Modifier.weight(1f)) { n = it.take(80); Store.update(cur(e).copy(note = n)) }; Num(e.id, kotlin.math.abs(e.amount) / 100.0, "€", tr("Importo", "Amount"), 100.dp, money = true) { x -> if (x > 0 && x < 1e8) Store.update(cur(e).let { it.copy(amount = Math.round(x * 100) * (if (it.amount < 0) -1 else 1)) }) }; bin() }
            if (e.amount < 0) Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { Store.cats.sortedBy { it.id != e.cat }.let { remember(e.id) { it } }.forEach { c -> Chip(Store.catName(c.id), e.cat == c.id, catIcons[c.icon]) { Store.update(cur(e).copy(cat = c.id)); Store.learn(e.note, c.id) } } }
            Row(Modifier.padding(top = 8.dp)) { Seg(listOf(tr("Uscita", "Expense"), tr("Entrata", "Income")), if (e.amount < 0) 0 else 1, field = false) { i -> val x = kotlin.math.abs(e.amount); Store.update(cur(e).copy(amount = if (i == 0) -x else x, cat = if (i == 1) Cats.INCOME else if (e.cat == Cats.INCOME) Cats.of(e.note, Store.learned, Store.foods).let { c -> if (Store.cats.any { it.id == c }) c else "altro" } else e.cat)) } }
            if (e.photo.isNotEmpty()) { val b by produceState<android.graphics.Bitmap?>(null, e.photo) { value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(e.photo, BitmapFactory.Options().apply { inSampleSize = 2 }) } }; b?.let { Image(it.asImageBitmap(), tr("Scontrino", "Receipt"), Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Fit) } }
        }
        Entry.FOOD -> { val f = Store.foods[e.food]; var bump by remember { mutableIntStateOf(0) }; val step = if (e.grams >= 100) 25.0 else if (e.grams >= 20) 10.0 else 5.0
            fun to(g: Double) { Store.update(cur(e).copy(grams = g.coerceIn(1.0, 20000.0))); bump++ }
            line(f?.name(Store.s.lang) ?: "?", Fmt.n((f?.v?.get(0) ?: 0.0) * e.grams / 100) + " kcal") { IconBtn(Icons.Filled.Remove, tr("Meno", "Less")) { to(e.grams - step) }; Num(e.id to bump, e.grams, "g", tr("Grammi", "Grams"), 64.dp) { g -> if (g > 0) Store.update(cur(e).copy(grams = g.coerceAtMost(20000.0))) }; IconBtn(Icons.Filled.Add, tr("Di più", "More")) { to(e.grams + step) } } }
        Entry.SPORT -> { fun re(m: Int, k: Double) = cur(e).copy(minutes = m, km = k, kcal = Math.round(Body.sport(e.act, m.toDouble(), k, Store.s.me.w)).toInt())
            line(Body.act(e.act)?.name(Store.s.lang) ?: e.act, Fmt.n(e.kcal.toDouble()) + " kcal") { Num(e.id, e.minutes.toDouble(), "min", tr("Minuti", "Minutes"), 58.dp) { m -> if (m in 1.0..1440.0) Store.update(re(m.toInt(), cur(e).km)) }; Num(e.id, e.km, "km", "Km", 62.dp, true) { k -> if (k in 0.0..500.0) Store.update(re(cur(e).minutes, k)) } } }
        Entry.TIME -> Timed(cur(e), { Store.update(it) }) { Store.remove(listOf(e.id)) }
        Entry.STEPS -> line(tr("Passi", "Steps"), "") { Num(e.id, e.steps.toDouble(), "", tr("Passi", "Steps")) { x -> if (x in 1.0..200000.0) Store.update(cur(e).copy(steps = x.toInt())) } }
        else -> line(tr("Peso", "Weight"), "") { Num(e.id, e.kg, "kg", tr("Peso", "Weight")) { x -> if (x in 30.0..300.0) Store.update(cur(e).copy(kg = x)) } }
    }
    Rule()
}
private fun cur(e: Entry) = Store.entries.firstOrNull { it.id == e.id } ?: e

/** Search in Orma's list and in the whole USDA table, or create a food. */
@Composable fun Picker(start: String, guesses: List<String>, note: String, done: (Food) -> Unit, close: () -> Unit) {
    var q by remember { mutableStateOf(start) }; var make by remember { mutableStateOf(false) }
    val usda by produceState(emptyList<Food>()) { value = withContext(Dispatchers.IO) { Store.usda().toList() } }
    val res by produceState(emptyList<Food>(), q, usda) { delay(120); value = withContext(Dispatchers.Default) { val w = Txt.norm(q).split(' ').filter { it.length > 1 }
        if (w.isEmpty()) guesses.mapNotNull { Store.foods[it] } else { fun hit(s: String) = Txt.norm(s).let { n -> w.all { it in n } }
            (Store.foods.custom + Store.foods.base).filter { f -> (f.it + f.en).any { hit(it) } }.take(30) + usda.filter { hit(it.nameEn) }.sortedBy { it.nameEn.length }.take(60) } } }
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true), containerColor = pal.bg, contentColor = pal.ink) {
        if (make) Maker(q) { done(it) } else Column(Modifier.fillMaxHeight(.88f).padding(horizontal = 20.dp).imePadding()) {
            T(tr("Che cibo è?", "Which food is it?"), size = 24, w = FontWeight.Bold); if (note.isNotEmpty()) Dim(note, Modifier.padding(top = 4.dp))
            Input(q, tr("Cerca un alimento", "Search a food"), Modifier.padding(vertical = 12.dp)) { q = it }
            LazyColumn(Modifier.weight(1f)) {
                items(res, key = { it.key }) { f -> Row(Modifier.fillMaxWidth().clickable { if (f.key.startsWith("u:")) Store.foods.remember(f); done(f) }.heightIn(min = 56.dp).padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T(f.name(Store.s.lang), Modifier.weight(1f)); Dim(Fmt.n(f.v[0]) + " kcal/100 g") }; Rule() }
                item { Dim(if (Store.s.lang == "it") "Sono compresi 8.000 alimenti USDA, con nomi in inglese." else "Includes 8,000 USDA foods.", Modifier.padding(vertical = 14.dp)) }
            }
            Btn(tr("Crea un alimento nuovo", "Create a new food"), Modifier.fillMaxWidth().padding(vertical = 12.dp), soft = true) { make = true }
        }
    }
}
@Composable private fun Maker(name: String, done: (Food) -> Unit) {
    var n by remember { mutableStateOf(Txt.cap(name)) }; var p by remember { mutableDoubleStateOf(100.0) }; val v = remember { DoubleArray(N.SIZE) }; var ok by remember { mutableStateOf(false) }
    val f = listOf("kcal" to ("Calorie, kcal" to "Calories, kcal"), "prot" to ("Proteine, g" to "Protein, g"), "carb" to ("Carboidrati, g" to "Carbohydrates, g"), "sug" to ("di cui zuccheri, g" to "of which sugars, g"), "free" to ("di cui zuccheri aggiunti, g" to "of which added sugars, g"), "fat" to ("Grassi, g" to "Fat, g"), "sat" to ("di cui saturi, g" to "of which saturated, g"), "fib" to ("Fibre, g" to "Fibre, g"), "salt" to ("Sale, g" to "Salt, g"))
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).imePadding()) {
        T(tr("Nuovo alimento", "New food"), size = 24, w = FontWeight.Bold); Dim(tr("Copia i valori per 100 g dall’etichetta. Poi basterà dirne il nome.", "Copy the values per 100 g from the label. After that, just say its name."), Modifier.padding(vertical = 6.dp))
        Input(n, tr("Nome", "Name")) { n = it.take(60) }; Field(tr("Porzione tipica", "Usual portion")) { Num("p", p, "g", tr("Porzione", "Portion")) { p = it } }
        f.forEach { (k, l) -> Field(tr(l.first, l.second)) { Num(k, 0.0, "", tr(l.first, l.second), blankZero = true) { x -> if (k == "salt") v[N.i("na")] = x * 400 else v[N.i(k)] = x; ok = v[0] > 0 } } }
        Dim(tr("Le vitamine di questo alimento non verranno contate.", "This food’s vitamins will not be counted."), Modifier.padding(top = 10.dp))
        Btn(tr("Salva", "Save"), Modifier.fillMaxWidth().padding(vertical = 16.dp), bg = if (ok && n.isNotBlank() && p > 0) null else pal.dim) { if (ok && n.isNotBlank() && p > 0) done(Store.addFood(n.replace(';', ' ').replace('\t', ' '), p, v)) }
    }
}

/* ---- settings ---- */
@Composable internal fun Page(title: String, close: () -> Unit, c: @Composable ColumnScope.() -> Unit) {
    androidx.activity.compose.BackHandler(onBack = close)
    Column(Modifier.fillMaxSize().background(pal.bg).safeDrawingPadding()) { Row(verticalAlignment = Alignment.CenterVertically) { IconBtn(Icons.AutoMirrored.Filled.ArrowBack, tr("Indietro", "Back"), Modifier.padding(4.dp)) { close() }; T(title, size = 20, w = FontWeight.Bold) }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), content = c) }
}
@Composable private fun Choice(l: String, o: List<Pair<String, String>>, v: String, on: (String) -> Unit) { Column(Modifier.padding(vertical = 10.dp)) { T(l, Modifier.padding(bottom = 8.dp)); Seg(o.map { it.second }, o.indexOfFirst { it.first == v }, field = false) { on(o[it].first) } }; Rule() }

@Composable private fun MoneyFields() { val s = Store.s
    Field(tr("Saldo attuale", "Current balance"), tr("Quanto hai adesso, in tutto", "What you have now, in total")) { Num("bal", Store.budget().balance / 100.0, "€", tr("Saldo", "Balance"), 134.dp, !s.setUp, true) { x -> val c = Math.round(x * 100); Store.set(Store.s.copy(start = Store.s.start + c - Store.budget().balance)) } }
    Field(tr("Budget al mese", "Monthly budget"), tr("Comprese le spese fisse", "Fixed costs included")) { Num("bud", Store.amountFor(Store.today()) / 100.0, "€", "Budget", 134.dp, true, true) { if (it >= 0) Store.setBudget(Math.round(it * 100)) } } }
@Composable private fun MeFields() { val s = Store.s; val m = s.me; fun me(f: (Me) -> Me) = Store.set(Store.s.copy(me = f(Store.s.me)))
    Choice(tr("Sesso", "Sex"), listOf("m" to tr("Uomo", "Male"), "f" to tr("Donna", "Female")), m.sex) { x -> me { it.copy(sex = x) } }
    Field(tr("Età", "Age")) { Num("age", m.age.toDouble(), "", tr("Età", "Age")) { x -> if (x in 18.0..110.0) me { it.copy(age = x.toInt()) } } }
    Field(tr("Altezza", "Height")) { Num("h", m.h, "cm", tr("Altezza", "Height")) { x -> if (x in 120.0..230.0) me { it.copy(h = x) } } }
    Field(tr("Peso", "Weight")) { Num("w", m.w, "kg", tr("Peso", "Weight")) { x -> if (x in 35.0..300.0) me { it.copy(w = x) } } }
    Choice(tr("Obiettivo", "Goal"), listOf("lose" to tr("Arrivare a un peso", "Reach a weight"), "fixed" to tr("Calorie fisse", "Fixed calories")), m.mode) { x -> me { it.copy(mode = x) } }
    if (m.mode == "lose") { Field(tr("Peso da raggiungere", "Target weight")) { Num("tw", m.target, "kg", tr("Peso da raggiungere", "Target weight")) { x -> if (x in 35.0..300.0) me { it.copy(target = x) } } }
        Choice(tr("Ritmo, kg a settimana", "Pace, kg a week"), listOf(.25, .5, .75).map { it.toString() to Fmt.n(it, 2) }, m.rate.toString()) { x -> me { it.copy(rate = x.toDouble()) } } }
    else Field(tr("Calorie al giorno", "Calories a day")) { Num("kc", m.fixedKcal.toDouble(), "kcal", tr("Calorie", "Calories")) { x -> if (x in 0.0..8000.0) me { it.copy(fixedKcal = x.toInt()) } } }
    val g = Body.goal(m); T("${Fmt.n(g.kcal)} " + tr("kcal al giorno", "kcal a day") + if (g.weeks > 0) tr(", circa ${g.weeks} settimane", ", about ${g.weeks} weeks") else "", Modifier.padding(top = 14.dp), w = FontWeight.SemiBold)
    if (m.mode == "lose" && m.target < Body.minWeight(m)) Dim(tr("Sotto ${Fmt.n(Body.minWeight(m), 1)} kg saresti sottopeso: uso questo come limite.", "Below ${Fmt.n(Body.minWeight(m), 1)} kg you would be underweight: I use that as the limit."))
    if (g.slowed) Dim(if (m.mode == "lose") tr("Ritmo rallentato: non scendo sotto il tuo consumo a riposo.", "Pace slowed: I never go below what you burn at rest.") else tr("Non scendo sotto 1200 kcal.", "I never go below 1200 kcal."))
    Dim(tr("Calcoli per adulti. In gravidanza, allattamento o con una malattia chiedi al medico.", "Calculated for adults. If pregnant, breastfeeding or ill, ask your doctor."), Modifier.padding(top = 4.dp)) }

class Actions(val steps: (Boolean) -> Unit, val notify: (() -> Unit) -> Unit, val backup: () -> Unit, val restore: () -> Unit, val donate: () -> Unit, val report: (Boolean) -> Unit)

@Composable fun SettingsPage(a: Actions, close: () -> Unit) {
    var cats by remember { mutableStateOf(false) }; if (cats) { CatsPage { cats = false }; return }
    var reps by remember { mutableStateOf(false) }; if (reps) { RepeatsPage { reps = false }; return }
    val s = Store.s; val ctx = androidx.compose.ui.platform.LocalContext.current
    Page(tr("Impostazioni", "Settings"), close) {
        Head(tr("Soldi", "Money")); MoneyFields()
        Field(tr("Il mese inizia il giorno", "Month starts on day"), tr("Per esempio il giorno dello stipendio", "Payday, for example")) { Num("first", s.first.toDouble(), "", tr("Giorno", "Day"), 60.dp) { if (it in 1.0..28.0) Store.set(Store.s.copy(first = it.toInt())) } }
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable { cats = true }, Arrangement.SpaceBetween, Alignment.CenterVertically) { Column { T(tr("Categorie e spese fisse", "Categories and fixed costs")); Dim(tr("Nome, icona, fissa o variabile", "Name, icon, fixed or variable")) }; Icon(Icons.Filled.Edit, null, tint = pal.dim) }; Rule()
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable { reps = true }, Arrangement.SpaceBetween, Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(tr("Spese ricorrenti", "Repeated costs")); Dim(if (Store.x.repeats.isEmpty()) tr("Abbonamenti, affitto, stipendio: registrati da soli", "Subscriptions, rent, salary: logged by themselves") else tr("${Store.x.repeats.count { it.on }} attive, ${Fmt.eur0(com.tachionx.orma.core.Plan.perMonth(Store.x.repeats).toDouble())} al mese", "${Store.x.repeats.count { it.on }} active, ${Fmt.eur0(com.tachionx.orma.core.Plan.perMonth(Store.x.repeats).toDouble())} a month")) }; Icon(Icons.Filled.Edit, null, tint = pal.dim) }; Rule()
        Toggle(tr("Obiettivi di risparmio", "Saving goals"), s.goals, tr("In Soldi: quanto ti serve, entro quando, quanto mettere da parte al mese", "In Money: how much you need, by when, what to put aside a month")) { Store.set(Store.s.copy(goals = it)) }
        Toggle(tr("Tetti e storico per categoria", "Caps and history by category"), s.byCat, tr("In Soldi tocchi una categoria per darle un tetto al mese e vedere il suo storico", "In Money, tap a category to give it a monthly cap and see its history")) { Store.set(Store.s.copy(byCat = it)) }
        Head(tr("Tu e l’alimentazione", "You and food")); MeFields(); Spacer(Modifier.height(8.dp)); Rule()
        Toggle(tr("Aggiungi le calorie bruciate", "Add the calories you burn"), s.addBurned, tr("Se ti muovi di più, puoi mangiare di più", "Move more and you can eat more")) { Store.set(Store.s.copy(addBurned = it)) }
        Field(tr("Bicchieri d’acqua al giorno", "Glasses of water a day"), tr("Un bicchiere sono 200 ml", "A glass is 200 ml")) { Num("gl", s.glasses.toDouble(), "", tr("Bicchieri", "Glasses"), 60.dp) { if (it in 1.0..30.0) Store.set(Store.s.copy(glasses = it.toInt())) } }
        Head(tr("Movimento", "Movement")); Toggle(tr("Conta i passi", "Count steps"), com.tachionx.orma.sys.Steps.on(ctx), tr("Anche con l’app chiusa, senza notifica fissa", "Also with the app closed, no permanent notification")) { a.steps(it) }
        Field(tr("Passi al giorno", "Steps a day")) { Num("sg", s.stepGoal.toDouble(), "", tr("Passi", "Steps")) { if (it in 500.0..100000.0) Store.set(Store.s.copy(stepGoal = it.toInt())) } }
        Head(tr("Avvisi", "Alerts")); Dim(tr("Tutti spenti finché non li accendi. Al massimo uno al giorno per tipo.", "All off until you turn them on. At most one a day of each kind."))
        fun flip(v: Boolean, f: (Boolean) -> Unit) { if (v) a.notify { f(true); Alerts.schedule(ctx) } else { f(false); Alerts.schedule(ctx) } }
        Toggle(tr("Limite di spesa superato", "Spending limit passed"), s.nMoney) { flip(it) { v -> Store.set(Store.s.copy(nMoney = v)) } }; Toggle(tr("Calorie superate", "Calories passed"), s.nFood) { flip(it) { v -> Store.set(Store.s.copy(nFood = v)) } }
        Toggle(tr("Troppo tempo seduto", "Sitting too long"), s.nSit, tr("Dalle 9 alle 21, serve il contapassi", "From 9 to 21, needs step counting")) { flip(it) { v -> Store.set(Store.s.copy(nSit = v)) } }
        if (s.nSit) Choice(tr("Avvisa dopo", "Alert after"), listOf(45, 60, 90, 120).map { it.toString() to "$it min" }, s.sitMin.toString()) { Store.set(Store.s.copy(sitMin = it.toInt())) }
        Toggle(tr("Riepilogo della sera", "Evening summary"), s.nEvening, tr("Dopo le 21", "After 21:00")) { flip(it) { v -> Store.set(Store.s.copy(nEvening = v)) } }
        Head(tr("Aspetto", "Appearance")); Choice(tr("Lingua", "Language"), listOf("it" to "Italiano", "en" to "English"), s.lang) { Store.set(Store.s.copy(lang = it)) }
        Choice(tr("Tema", "Theme"), listOf("auto" to tr("Automatico", "Automatic"), "light" to tr("Chiaro", "Light"), "dark" to tr("Scuro", "Dark")), s.theme) { Store.set(Store.s.copy(theme = it)) }
        Head(tr("Promemoria", "Reminders")); Dim(tr("Di’ “ricordami di…” con giorno e ora. Li trovi in Oggi e in Tempo.", "Say “remind me to…” with day and time. You find them in Today and in Time."))
        Toggle(tr("Anche nel calendario del telefono", "Also in the phone’s calendar"), s.cal && com.tachionx.orma.sys.Cal.allowed(ctx), tr("Per esempio Google Calendar", "Google Calendar, for example")) { on -> if (on) Ask.calendar { Store.set(Store.s.copy(cal = true)) } else Store.set(Store.s.copy(cal = false)) }
        Head(tr("Tempo", "Time")); Toggle(tr("Blocco in tasca", "Pocket lock"), s.pocket, tr("Ignora i tocchi su avvia e ferma quando lo schermo è coperto", "Ignores taps on start and stop while the screen is covered")) { Store.set(Store.s.copy(pocket = it)) }
        Head(tr("I tuoi dati", "Your data")); Dim(tr("Restano su questo telefono. Orma non ha account né server.", "They stay on this phone. Orma has no account and no server."))
        T(tr("Copia di sicurezza", "Safety copy"), Modifier.padding(top = 14.dp), w = FontWeight.SemiBold)
        Dim(tr("Un solo file con tutto lo storico, le impostazioni e le foto degli scontrini. Tienilo fuori dal telefono, per esempio su Drive o via email: serve per cambiare dispositivo. Al ripristino scegli se unire o sostituire.", "One file with all your history, settings and receipt photos. Keep it off the phone, on Drive or by email for example: it is what you need to change device. When restoring you choose to merge or replace."))
        Dim(if (s.lastBackup == 0L) tr("Non hai ancora salvato una copia.", "No copy saved yet.") else tr("Ultima copia: ", "Last copy: ") + java.time.Instant.ofEpochMilli(s.lastBackup).atZone(Store.zone).format(DateTimeFormatter.ofPattern("d MMM yyyy", Fmt.loc)), Modifier.padding(top = 4.dp))
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) { Btn(tr("Salva una copia", "Save a copy"), Modifier.weight(1f), soft = true) { a.backup() }; Btn(tr("Ripristina", "Restore"), Modifier.weight(1f), soft = true) { a.restore() } }
        T(tr("Report da leggere", "Reports to read"), Modifier.padding(top = 18.dp), w = FontWeight.SemiBold)
        Dim(tr("Tutte le sezioni, dall’inizio a oggi. Per un periodo preciso usa “Esporta” dentro ogni sezione.", "All sections, from the start to today. For a precise period use “Export” inside each section."))
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) { Btn("PDF", Modifier.weight(1f), soft = true) { a.report(true) }; Btn("Excel", Modifier.weight(1f), soft = true) { a.report(false) } }
        Head("Orma"); Dim(tr("Gratuita, senza pubblicità né abbonamenti. Alimenti: USDA SR28. Valori di riferimento: EFSA e OMS.", "Free, no ads, no subscriptions. Foods: USDA SR28. Reference values: EFSA and WHO.")); Btn(tr("Offrimi un caffè con PayPal", "Buy me a coffee with PayPal"), Modifier.padding(top = 12.dp).fillMaxWidth(), soft = true) { a.donate() }
    }
}

@Composable private fun CatsPage(close: () -> Unit) {
    var ed by remember { mutableStateOf<Category?>(null) }
    Page(tr("Categorie", "Categories"), close) {
        Dim(tr("Le spese fisse riducono il budget del mese, ma non fanno scattare il limite di oggi.", "Fixed costs reduce the month’s budget but never trip today’s limit."))
        Store.cats.forEach { c -> Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable { ed = c }, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Icon(catIcon(c.id), null, Modifier.size(24.dp)); T(Store.catName(c.id), Modifier.weight(1f)); if (c.fixed) Dim(tr("Fissa", "Fixed")) }; Rule() }
        Btn(tr("Nuova categoria", "New category"), Modifier.fillMaxWidth().padding(top = 18.dp)) { ed = Category("u" + System.currentTimeMillis(), "", "more", false, (Store.cats.maxOfOrNull { it.sort } ?: 0) + 1) }
    }
    ed?.let { c -> val isNew = Store.cats.none { it.id == c.id }; var n by remember(c.id) { mutableStateOf(if (isNew) "" else Store.catName(c.id)) }; var i by remember(c.id) { mutableStateOf(c.icon) }; var f by remember(c.id) { mutableStateOf(c.fixed) }
        Sheet({ ed = null }) { T(if (isNew) tr("Nuova categoria", "New category") else tr("Modifica categoria", "Edit category"), size = 24, w = FontWeight.Bold); Input(n, tr("Nome", "Name"), Modifier.padding(vertical = 12.dp)) { n = it.take(40) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { catIcons.forEach { (k, v) -> Box(Modifier.size(48.dp).clip(RoundedCornerShape(13.dp)).background(if (k == i) pal.ink else pal.soft).clickable(role = Role.Button) { i = k }, Alignment.Center) { Icon(v, k, Modifier.size(22.dp), if (k == i) pal.bg else pal.ink) } } }
            Toggle(tr("Spesa fissa", "Fixed cost"), f) { f = it }
            Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { if (!isNew && Store.canDelete(c.id)) Btn(tr("Elimina", "Delete"), Modifier.weight(1f), soft = true) { Store.deleteCat(c.id); ed = null }
                Btn(tr("Salva", "Save"), Modifier.weight(1f)) { if (n.isNotBlank()) { Store.putCat(c.copy(name = if (!isNew && c.name.isEmpty() && n == Store.catName(c.id)) "" else n.trim(), icon = i, fixed = f)); ed = null } } }
            if (!isNew && !Store.canDelete(c.id) && c.id != "altro") Dim(tr("Ha spese registrate: per eliminarla spostale prima in un’altra.", "It has expenses: move them to another one before deleting it."), Modifier.padding(top = 10.dp)) } }
}

@Composable fun Welcome(a: Actions, done: () -> Unit) = Column(Modifier.fillMaxSize().background(pal.bg).safeDrawingPadding().imePadding()) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Mark(Modifier.padding(top = 28.dp).size(64.dp)); T(tr("Ciao, sono Orma", "Hi, I’m Orma"), Modifier.padding(top = 18.dp), 32, FontWeight.Bold); T(tr("Dimmi cosa spendi, cosa mangi e come ti muovi: ai conti penso io. Puoi cambiare tutto dopo.", "Tell me what you spend, eat and do: I’ll do the maths. You can change everything later."), Modifier.padding(top = 6.dp), c = pal.dim)
        Row(Modifier.padding(top = 14.dp)) { Seg(listOf("Italiano", "English"), if (Store.s.lang == "it") 0 else 1, field = false) { Store.set(Store.s.copy(lang = if (it == 0) "it" else "en")) } }
        Head(tr("Soldi", "Money")); MoneyFields(); Head(tr("Tu", "You")); MeFields(); Head(tr("Movimento", "Movement")); Toggle(tr("Conta i passi", "Count steps"), com.tachionx.orma.sys.Steps.on(ctx), tr("Anche con l’app chiusa", "Also with the app closed")) { a.steps(it) }; Spacer(Modifier.height(20.dp))
    }
    Btn(tr("Inizia", "Start"), Modifier.fillMaxWidth().padding(20.dp, 10.dp)) { done() }
}
