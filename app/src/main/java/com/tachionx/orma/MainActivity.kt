package com.tachionx.orma

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.tachionx.orma.core.*
import com.tachionx.orma.data.Demo
import com.tachionx.orma.data.Report
import com.tachionx.orma.data.Store
import com.tachionx.orma.sys.*
import com.tachionx.orma.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

const val VOICE = "com.tachionx.orma.VOICE"
const val TIME = "com.tachionx.orma.TIME"

class MainActivity : ComponentActivity() {
    private var wantVoice by mutableStateOf(false)
    private var said by mutableStateOf("")
    var shown by mutableStateOf("")
    var toTime by mutableStateOf(false)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); Store.init(this); Alerts.channels(this); take(intent)
        setContent {
            val dark = when (Store.s.theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
            DisposableEffect(dark) { val t = android.graphics.Color.TRANSPARENT; val st = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t); enableEdgeToEdge(st, st); onDispose {} }
            Look { App(this, wantVoice, { wantVoice = false }, said) { said = "" } }
        }
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); take(i) }
    private fun take(i: Intent?) {
        if (i?.action == VOICE) { wantVoice = true; i.action = Intent.ACTION_MAIN }
        if (i?.action == TIME) { toTime = true; i.action = Intent.ACTION_MAIN }
        // test builds only: sample data and a sentence can be passed in from outside
        if (BuildConfig.PROBE) { if (i?.hasExtra("demo") == true) Demo.fill(i.getStringExtra("demo") ?: "it"); i?.getStringExtra("say")?.let { said = it }; i?.getStringExtra("photo")?.let { shown = it }; if (i?.hasExtra("probe") == true) lifecycleScope.launch { Demo.probe(this@MainActivity) } }
    }
    override fun onResume() { super.onResume(); Steps.start(this); lifecycleScope.launch { Steps.subscribe(this@MainActivity); while (true) { Store.newDay(); Steps.sync(this@MainActivity); delay(60000) } }.also { job = it }; Alerts.schedule(this); Alerts.timers(this) }
    private var job: kotlinx.coroutines.Job? = null
    override fun onPause() { super.onPause(); job?.cancel(); Steps.stop(this); Widget.refresh(this) }
}

@Composable fun Mark(m: Modifier) { val ink = pal.ink; val bg = pal.bg
    Canvas(m) { val u = size.width / 48; drawRoundRect(ink, cornerRadius = CornerRadius(13 * u)); fun leg(x: Float, y: Float, c: Color) = rotate(14f, Offset((x + 5.5f) * u, (y + 10) * u)) { drawRoundRect(c, Offset(x * u, y * u), Size(11 * u, 20 * u), CornerRadius(5.5f * u)) }
        leg(11f, 19f, bg); leg(26f, 9f, Color(0xFFFF6A45)) } }

private class Shown(val ids: List<Long>, val unknown: List<String> = emptyList(), val fresh: Boolean = true, val note: String = "", val create: NewTask? = null, val day: Int = 0)

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun App(act: MainActivity, wantVoice: Boolean, voiceTaken: () -> Unit, said: String, saidTaken: () -> Unit) {
    val nav = remember { Nav() }; val fm = LocalFocusManager.current; val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }; var card by remember { mutableStateOf<Shown?>(null) }; var settings by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf<Triple<String, List<String>, String>?>(null) }; var ask by remember { mutableStateOf<Pair<Entry, String>?>(null) }; var cam by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }
    fun toast(s: String) = Toast.makeText(act, s, Toast.LENGTH_LONG).show()

    fun add(l: List<Entry>, unk: List<String> = emptyList(), note: String = "", create: NewTask? = null, day: Int = 0) { val r = Store.add(l); card = Shown(r.map { it.id }, unk, true, note, create, day); Alerts.check(act, r.map { it.kind }.toSet()); Widget.refresh(act) }
    var begin by remember { mutableStateOf<String?>(null) }; var halt by remember { mutableStateOf(false) }
    fun name(id: String) = Store.task(id)?.name ?: ""
    fun startTask(id: String, at: Int = -1) { Store.startTask(id, if (at >= 0) Store.minute(Store.today(), at) else System.currentTimeMillis()); Alerts.timers(act) }
    fun stopTask(id: String, at: Int = -1) { Store.stopTask(id, if (at >= 0) Store.minute(Store.today(), at) else System.currentTimeMillis()); Alerts.timers(act) }
    fun submit(s: String) {
        if (s.isBlank()) return; val r = Store.parse(s); fm.clearFocus(); q = ""
        r.startSport?.let { begin = it; nav.go(3); return }
        r.stop?.let { ids -> val l = ids.ifEmpty { Store.running.map { it.cat } }.filter { i -> Store.running.any { it.cat == i } }; l.forEach { stopTask(it, r.at) }; if (ids.isEmpty() && Store.s.runStart > 0) halt = true
            toast(if (l.isNotEmpty()) tr("Fermato: ", "Stopped: ") + l.joinToString(", ") { name(it) } else if (halt) tr("Sessione fermata.", "Session stopped.") else tr("Non c’era nulla in corso.", "Nothing was running.")); if (l.isNotEmpty()) nav.go(4); return }
        if (r.start.isNotEmpty()) { r.start.forEach { startTask(it, r.at) }; toast(tr("In corso: ", "Running: ") + r.start.joinToString(", ") { name(it) }); if (r.items.isEmpty()) { nav.go(4); return } }
        add(r.items, r.unknown.ifEmpty { if (r.items.isEmpty() && r.newTask == null) listOf(s) else emptyList() }, create = r.newTask, day = r.dayOffset)
    }
    LaunchedEffect(act.toTime) { if (act.toTime) { nav.go(4); act.toTime = false } }
    val voice = remember { Voice(act) { submit(it) } }; DisposableEffect(Unit) { onDispose { voice.destroy() } }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) voice.start(Store.s.lang) else toast(tr("Senza microfono puoi scrivere la stessa frase.", "Without the microphone you can type the same sentence.")) }
    fun speak() { fm.clearFocus(); if (!voice.available) toast(tr("Su questo telefono manca il riconoscimento vocale: usa il microfono della tastiera.", "This phone has no speech recognition: use the keyboard’s microphone.")) else if (act.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) voice.start(Store.s.lang) else mic.launch(Manifest.permission.RECORD_AUDIO) }
    LaunchedEffect(wantVoice) { if (wantVoice && Store.s.setUp) { delay(350); speak(); voiceTaken() } }
    LaunchedEffect(said) { if (said.isNotEmpty()) { submit(said); saidTaken() } }

    /* photos */
    var file by remember { mutableStateOf<File?>(null) }; var receipt by remember { mutableStateOf(true) }
    fun read(from: Uri, to: File) { busy = true; scope.launch {
        val b = withContext(Dispatchers.IO) { runCatching { Vision.prepare(act, from, to) }.getOrNull() }
        if (b == null) { busy = false; to.delete(); toast(tr("Non riesco ad aprire la foto.", "I can’t open the photo.")); return@launch }
        if (receipt) Vision.receipt(b) { r -> busy = false; val t = (r?.date?.takeIf { it != Store.today() }?.atTime(12, 0)?.atZone(Store.zone)?.toInstant()?.toEpochMilli()) ?: System.currentTimeMillis()
            val cents = r?.cents; val shop = r?.shop ?: ""; val c = Cats.of(shop, Store.learned, Store.foods).let { x -> if (Store.cats.any { it.id == x }) x else "altro" }
            val e = Entry(kind = Entry.MONEY, t = t, amount = -(cents ?: 0L), cat = c, note = shop.ifEmpty { tr("Scontrino", "Receipt") }, photo = to.absolutePath)
            if (cents == null) ask = e to tr("Non ho trovato il totale nella foto: scrivilo tu.", "I couldn’t find the total in the photo: please type it.") else add(listOf(e), note = tr("Controlla che l’importo sia giusto.", "Check that the amount is right.")) }
        else Vision.food(b) { g -> busy = false; to.delete(); pick = Triple("", g, if (g.isEmpty()) tr("Dalla foto non lo riconosco: scrivi il nome.", "I can’t tell from the photo: type its name.") else tr("Dalla foto potrebbe essere uno di questi. La quantità la confermi tu.", "From the photo it could be one of these. You confirm the amount.")) }
    } }
    LaunchedEffect(act.shown) { if (act.shown.isNotEmpty()) { val (k, f) = act.shown.split(":"); act.shown = ""; receipt = k == "receipt"; read(Uri.fromFile(File(act.filesDir, f)), Vision.newPhoto(act).first) } }
    val shoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> val f = file; if (ok && f != null) read(androidx.core.content.FileProvider.getUriForFile(act, act.packageName + ".files", f), f) else f?.delete() }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) read(u, Vision.newPhoto(act).first) }

    /* permissions and files */
    val walk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) { Store.set(Store.s.copy(trackSteps = true)); Steps.start(act); Alerts.schedule(act); scope.launch { Steps.subscribe(act); Steps.sync(act) } } else toast(tr("Per contare i passi serve il permesso Attività fisica, nelle impostazioni del telefono.", "Counting steps needs the Physical activity permission, in the phone’s settings.")) }
    fun steps(on: Boolean) { if (on) { if (Build.VERSION.SDK_INT >= 29) walk.launch(Manifest.permission.ACTIVITY_RECOGNITION) else { Store.set(Store.s.copy(trackSteps = true)); Steps.start(act); scope.launch { Steps.subscribe(act) } } } else { Store.set(Store.s.copy(trackSteps = false)); Steps.stop(act); Alerts.schedule(act); scope.launch { Steps.unsubscribe(act) } } }
    var after by remember { mutableStateOf<(() -> Unit)?>(null) }
    val bell = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) after?.invoke() else toast(tr("Le notifiche sono bloccate nelle impostazioni del telefono.", "Notifications are blocked in the phone’s settings.")); after = null }
    var write by remember { mutableStateOf<((java.io.OutputStream) -> Unit)?>(null) }
    fun out(u: Uri?) { val w = write; write = null; if (u == null || w == null) return; scope.launch { val ok = withContext(Dispatchers.IO) { runCatching { act.contentResolver.openOutputStream(u)!!.use(w) }.isSuccess }; toast(if (ok) tr("File salvato.", "File saved.") else tr("Non sono riuscito a salvare il file.", "I couldn’t save the file.")) } }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { out(it) }
    val xls = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { out(it) }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { out(it) }
    var incoming by remember { mutableStateOf<String?>(null) }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { incoming = withContext(Dispatchers.IO) { runCatching { act.contentResolver.openInputStream(u)!!.bufferedReader().readText() }.getOrNull() } ?: "" } }
    val actions = Actions({ steps(it) }, { go -> if (Alerts.allowed(act)) go() else { after = go; bell.launch("android.permission.POST_NOTIFICATIONS") } }, { val t = Store.backup(); write = { it.write(t.toByteArray()) }; json.launch("Orma ${Store.today()}.json") }, { load.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }, { runCatching { act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://paypal.me/tachionx"))) } })

    fun start(id: String) { Store.set(Store.s.copy(runAct = id, runStart = System.currentTimeMillis(), runSteps = Steps.total())); val go = { Alerts.session(act, Body.act(id)!!.name(Store.s.lang), Store.s.runStart) }; if (Alerts.allowed(act)) go() else { after = go; bell.launch("android.permission.POST_NOTIFICATIONS") } }
    fun stop() { val s = Store.s; val now = System.currentTimeMillis(); val min = Math.round((now - s.runStart) / 60000.0).toInt().coerceIn(1, 1440); val walked = if (s.runSteps > 0) (Steps.total() - s.runSteps).coerceAtLeast(0) else 0
        val foot = s.runAct in setOf("corsa", "camminata", "escursione"); val km = if (foot && walked > 100) Math.round(Body.stepKm(walked, if (s.runAct == "corsa") walked else 0, s.me) * 100) / 100.0 else 0.0
        Store.set(s.copy(runAct = "", runStart = 0, runSteps = 0)); Alerts.session(act, null, 0)
        add(listOf(Entry(kind = Entry.SPORT, t = now, act = s.runAct, minutes = min, km = km, steps = walked, kcal = Math.round(Body.sport(s.runAct, min.toDouble(), km, s.me.w)).toInt())), note = if (km > 0) tr("La distanza è stimata dai passi: correggila se la conosci.", "Distance is estimated from steps: correct it if you know it.") else "") }

    LaunchedEffect(begin) { begin?.let { if (Store.s.runStart == 0L) start(it); begin = null } }; LaunchedEffect(halt) { if (halt) { halt = false; stop() } }

    if (!Store.s.setUp) { Welcome(actions) { Store.set(Store.s.copy(setUp = true)) }; return }
    if (settings) { SettingsPage(actions) { settings = false }; Restore(incoming, { incoming = null }, { s -> toast(s) }); return }
    BackHandler(nav.tab != 0) { nav.go(0) }

    Column(Modifier.fillMaxSize().background(pal.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Mark(Modifier.size(28.dp)); T(listOf("Orma", tr("Soldi", "Money"), tr("Cibo", "Food"), tr("Movimento", "Movement"), tr("Tempo", "Time"))[nav.tab], Modifier.weight(1f), 20, FontWeight.Bold); IconBtn(Icons.Filled.Tune, tr("Impostazioni", "Settings")) { settings = true } }
        Box(Modifier.weight(1f)) {
            fun save(time: Boolean, isPdf: Boolean, a: LocalDate, b: LocalDate, t: String) { val r = Report(t, a, b, time); write = { o -> if (isPdf) r.pdf(o) else r.xlsx(o) }; val n = "Orma ${if (time) tr("tempo ", "time ") else ""}$t".replace("–", "-"); if (isPdf) pdf.launch("$n.pdf") else xls.launch("$n.xlsx") }
            val open = { ids: List<Long> -> card = Shown(ids, fresh = false) }
            key(nav.tab) { when (nav.tab) { 0 -> Today(nav, open); 1 -> Money(nav, open) { isPdf, a, b, t -> save(false, isPdf, a, b, t) }
                2 -> Eat(nav, open); 3 -> Move(nav, open, { start(it) }, { stop() }, { steps(true) }); else -> TimeTab(nav, open, { startTask(it) }, { stopTask(it) }) { isPdf, a, b, t -> save(true, isPdf, a, b, t) } } }
        }
        /* one line understands everything */
        Column(Modifier.fillMaxWidth().background(pal.bg).navigationBarsPadding().imePadding()) {
            Rule()
            val seen = remember(q, Store.rev) { if (q.isBlank()) "" else Store.parse(q).let { r -> (r.items.map { brief(it) } + r.start.map { tr("avvia ", "start ") + name(it) } + (r.stop?.map { tr("ferma ", "stop ") + name(it) } ?: emptyList()) + listOfNotNull(r.newTask?.name)).joinToString(", ") } }
            if (voice.listening || busy) Row(Modifier.fillMaxWidth().padding(20.dp, 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(if (busy) tr("Leggo la foto…", "Reading the photo…") else voice.partial.ifEmpty { tr("Ti ascolto…", "Listening…") }, size = 20, w = FontWeight.SemiBold); if (!busy) Dim(tr("Puoi dire più cose insieme", "You can say several things at once")) }; if (!busy) IconBtn(Icons.Filled.Close, tr("Annulla", "Cancel")) { voice.cancel() } }
            else if (seen.isNotEmpty()) Dim(seen, Modifier.padding(24.dp, 8.dp, 24.dp, 0.dp))
            else if (voice.error > 0) Dim(when (voice.error) { 1 -> tr("Non ho sentito nulla. Riprova.", "I heard nothing. Try again."); 3 -> tr("Serve la rete, oppure scarica l’italiano offline nelle impostazioni vocali di Google.", "Needs a connection, or download the offline language in Google’s voice settings."); else -> tr("Il riconoscimento vocale non è pronto: controlla che la lingua sia installata.", "Speech recognition isn’t ready: check that the language is installed.") }, Modifier.padding(24.dp, 8.dp, 24.dp, 0.dp))
            Row(Modifier.padding(12.dp, 10.dp, 12.dp, 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Row(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(28.dp)).background(pal.soft).padding(start = if (nav.tab < 3) 4.dp else 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (nav.tab < 3) Box { IconBtn(Icons.Filled.PhotoCamera, tr("Foto", "Photo"), tint = pal.dim) { cam = true }
                        DropdownMenu(cam, { cam = false }) { fun item(rc: Boolean, g: Boolean) { cam = false; receipt = rc; if (g) gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) else { val (f, u) = Vision.newPhoto(act); file = f; runCatching { shoot.launch(u) }.onFailure { toast(tr("Nessuna fotocamera disponibile.", "No camera available.")) } } }
                            if (nav.tab != 2) { DropdownMenuItem({ T(tr("Fotografa lo scontrino", "Photograph a receipt")) }, { item(true, false) }); DropdownMenuItem({ T(tr("Scontrino dalla galleria", "Receipt from gallery")) }, { item(true, true) }) }; if (nav.tab != 1) { DropdownMenuItem({ T(tr("Fotografa il piatto", "Photograph your plate")) }, { item(false, false) }); DropdownMenuItem({ T(tr("Piatto dalla galleria", "Plate from gallery")) }, { item(false, true) }) } } }
                    val hint = listOf(tr("12 € benzina, una mela…", "€12 petrol, an apple…"), tr("12 € benzina…", "€12 petrol…"), tr("una mela e un caffè…", "an apple and a coffee…"), tr("corso 30 minuti…", "ran 30 minutes…"), tr("lavoro dalle 9 alle 12…", "work from 9 to 12…"))[nav.tab]
                    BasicTextField(q, { q = it.take(400) }, Modifier.weight(1f).padding(end = 14.dp).semantics { contentDescription = hint }, singleLine = true, textStyle = LocalTextStyle.current.copy(color = pal.ink), cursorBrush = SolidColor(pal.ink), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { submit(q) }), decorationBox = { f -> Box(contentAlignment = Alignment.CenterStart) { if (q.isEmpty()) T(hint, c = pal.dim, lines = 1); f() } })
                }
                val on = voice.listening
                Box(Modifier.size(56.dp).scale(if (on) 1f + voice.level * .16f else 1f).clip(CircleShape).background(if (on) pal.food else pal.ink).clickable(role = Role.Button) { if (q.isNotBlank()) submit(q) else if (on) voice.stop() else speak() }, Alignment.Center) { Icon(if (q.isNotBlank()) Icons.Filled.ArrowUpward else if (on) Icons.Filled.Stop else Icons.Filled.Mic, if (q.isNotBlank()) tr("Registra", "Log it") else tr("Parla", "Speak"), Modifier.size(26.dp), if (on) Color.White else pal.bg) }
            }
            if (WindowInsets.isImeVisible) Spacer(Modifier.height(6.dp)) else Row(Modifier.fillMaxWidth()) { listOf(Icons.Filled.Today to tr("Oggi", "Today"), Icons.Filled.AccountBalanceWallet to tr("Soldi", "Money"), Icons.Filled.Restaurant to tr("Cibo", "Food"), Icons.AutoMirrored.Filled.DirectionsRun to if (tight) tr("Moto", "Move") else tr("Movimento", "Movement"), Icons.Filled.Timer to tr("Tempo", "Time")).forEachIndexed { i, (ic, l) -> val s = nav.tab == i; Column(Modifier.weight(1f).clickable(role = Role.Tab) { nav.go(i) }.semantics { selected = s }.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(56.dp, 30.dp).clip(RoundedCornerShape(15.dp)).background(if (s) listOf(pal.ink, pal.money, pal.food, pal.move, pal.time)[i] else Color.Transparent), Alignment.Center) { Icon(ic, null, Modifier.size(22.dp), if (!s) pal.dim else if (i == 0) pal.bg else Color.White) }; T(l, size = if (tight) 10 else 12, w = if (s) FontWeight.SemiBold else FontWeight.Normal, c = if (s) pal.ink else pal.dim, lines = 1, align = TextAlign.Center) } } }
        }
    }
    card?.let { c -> key(c) { Card(c.ids, c.unknown, c.fresh, c.note, { card = null; ask = it to "" }, { w -> pick = Triple(w, emptyList(), "") }, c.create, { n -> val t = Store.addTask(n.name); if (n.run) { card = null; startTask(t.id, n.start); nav.go(4) } else add(listOf(Store.span(t.id, Store.today().plusDays(c.day.toLong()), n.start, n.minutes, System.currentTimeMillis()))) }) { card = null; Alerts.timers(act); Widget.refresh(act) } } }
    ask?.let { (e, n) -> Ask(e, n, { x -> ask = null; add(listOf(x)) }) { ask = null; if (e.photo.isNotEmpty()) File(e.photo).delete() } }
    pick?.let { p -> Picker(p.first, p.second, p.third, { f -> pick = null; card = null; add(listOf(Entry(kind = Entry.FOOD, t = System.currentTimeMillis(), food = f.key, grams = f.portion))) }) { pick = null } }
}

@Composable private fun Restore(text: String?, close: () -> Unit, say: (String) -> Unit) {
    if (text == null) return
    AlertDialog(close, { TextButton({ val ok = runCatching { Store.restore(text) }.isSuccess; close(); say(if (ok) tr("Dati ripristinati.", "Data restored.") else tr("Questo file non è una copia di Orma. Non ho cambiato nulla.", "This file isn’t an Orma copy. Nothing was changed.")) }) { T(tr("Sostituisci", "Replace"), w = FontWeight.SemiBold) } }, dismissButton = { TextButton(close) { T(tr("Annulla", "Cancel")) } }, title = { T(tr("Ripristinare la copia?", "Restore this copy?"), size = 20, w = FontWeight.Bold) }, text = { T(tr("I dati attuali verranno sostituiti da quelli del file.", "Your current data will be replaced by the file’s.")) }, containerColor = pal.bg)
}

private fun brief(e: Entry) = when (e.kind) { Entry.MONEY -> (if (e.amount > 0) "+" else "") + Fmt.eur(e.amount) + " " + Store.catName(e.cat); Entry.FOOD -> (Store.foods[e.food]?.name(Store.s.lang) ?: "") + " ${Fmt.n(e.grams)} g"; Entry.SPORT -> (Body.act(e.act)?.name(Store.s.lang) ?: "") + " ${e.minutes} min"; Entry.STEPS -> Fmt.n(e.steps.toDouble()) + tr(" passi", " steps"); Entry.TIME -> (Store.task(e.cat)?.name ?: "") + " " + Fmt.hour(e.t) + "–" + Fmt.hour(e.end); else -> Fmt.n(e.kg, 1) + " kg" }
