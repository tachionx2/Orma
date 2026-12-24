package com.tachionx.orma.data

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tachionx.orma.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant

/** The app's single source of truth. Screens read it; everything written goes to the database first. */
@SuppressLint("StaticFieldLeak")
object Store {
    private lateinit var ctx: Context
    lateinit var db: Db; private set
    lateinit var foods: FoodBook; private set
    lateinit var parser: Parser; private set
    var rev by mutableIntStateOf(0); private set
    var s by mutableStateOf(Settings()); private set
    var x by mutableStateOf(Extra()); private set
    var entries: List<Entry> = emptyList(); private set
    var steps: List<HourSteps> = emptyList(); private set
    var cats: List<Category> = emptyList(); private set
    var learned: Map<String, String> = emptyMap(); private set
    var budgets: List<Pair<Long, Long>> = emptyList(); private set
    var tasks: List<Task> = emptyList(); private set
    private var names = TaskNames(emptyList())
    private var ledger: Ledger? = null
    private var ready = false
    val zone: ZoneId get() = ZoneId.systemDefault()
    fun today(): LocalDate = LocalDate.now(zone)

    @Synchronized fun init(c: Context) {
        if (ready) return
        ctx = c.applicationContext; db = Db(ctx)
        foods = FoodBook(ctx.assets.open("foods.tsv").bufferedReader().readText()); parser = Parser(foods)
        val raw = prefs().getString("s", null)
        s = if (raw != null) Settings.of(JSONObject(raw)) else Settings(lang = if (java.util.Locale.getDefault().language == "it") "it" else "en")
        x = runCatching { Extra.of(prefs().getString("x", null)?.let { JSONObject(it) }) }.getOrDefault(Extra())
        load(); ready = true; book()
    }
    private fun prefs() = ctx.getSharedPreferences("orma", Context.MODE_PRIVATE)
    val context: Context get() = ctx
    val sensor get() = ctx.getSharedPreferences("sensor", Context.MODE_PRIVATE)

    private fun load() {
        if (db.categories().isEmpty()) db.tx { Cats.seed.forEachIndexed { i, x -> db.put(Category(x.id, "", x.icon, x.fixed, i)) } }
        cats = db.categories(); learned = db.learned(); entries = db.entries(); steps = db.steps(); budgets = db.budgets(); setTasks()
        foods.setCustom(db.foods().map { asFood(it) })
        val u = entries.mapNotNull { e -> e.food.takeIf { it.startsWith("u:") && foods[it] == null } }.toSet()
        if (u.isNotEmpty()) usda().forEach { if (it.key in u) foods.remember(it) }
    }
    private fun asFood(f: CustomFood) = Food("c:" + f.id, listOf(f.name.lowercase()), listOf(f.name.lowercase()), f.name, f.name, f.portion, f.portion, f.portion / 2, FoodBook.vec(f.v), "c")
    fun reload() { load(); touch() }
    private fun touch() { ledger = null; rev++ }

    fun ledger(): Ledger { rev; return ledger ?: Ledger(entries, steps, foods, cats.filter { it.fixed }.map { it.id }.toSet(), zone).also { ledger = it } }
    fun amountFor(d: LocalDate): Long = (budgets.lastOrNull { it.first <= d.toEpochDay() } ?: budgets.firstOrNull())?.second ?: 0L
    fun budget(d: LocalDate = today()) = ledger().budget(d, s.first, s.start) { amountFor(it) }

    /* ---- writing ---- */
    fun set(n: Settings) { s = n; prefs().edit().putString("s", n.json().toString()).apply(); touch() }
    fun setBudget(cents: Long) { val a = Ledger.monthOf(today(), s.first).first; db.putBudget(a.toEpochDay(), cents); budgets = db.budgets(); touch() }
    private fun sorted(l: List<Entry>) = l.sortedWith(compareByDescending<Entry> { it.t }.thenByDescending { it.id })
    fun add(l: List<Entry>): List<Entry> { val r = db.tx { l.map { db.put(it) } }; entries = sorted(entries + r); weigh(r); touch(); return r }
    fun update(e: Entry) { db.put(e); entries = sorted(entries.map { if (it.id == e.id) e else it }); weigh(listOf(e)); touch() }
    fun remove(ids: Collection<Long>) {
        val gone = entries.filter { it.id in ids }; db.tx { ids.forEach { db.delete(it) } }; entries = entries.filter { it.id !in ids }
        gone.forEach { if (it.photo.isNotEmpty()) File(it.photo).delete() }
        if (gone.any { it.kind == Entry.WEIGHT }) entries.firstOrNull { it.kind == Entry.WEIGHT }?.let { weigh(listOf(it)) }
        touch()
    }
    /** The latest weight drives calories and targets. */
    private fun weigh(l: List<Entry>) {
        if (l.none { it.kind == Entry.WEIGHT }) return
        val last = entries.filter { it.kind == Entry.WEIGHT }.maxByOrNull { it.t } ?: return
        if (last.kg in 30.0..300.0 && last.kg != s.me.w) set(s.copy(me = s.me.copy(w = last.kg)))
    }

    fun parse(text: String): Parsed {
        val names = HashMap<String, String>()
        cats.forEach { c -> if (c.name.isNotEmpty()) Txt.norm(c.name).split(' ').filter { it.length > 3 }.forEach { names.putIfAbsent(it, c.id) } }
        val z = java.time.LocalTime.now(zone); val r = parser.parse(text, s.lang, today(), s.me.w, names + learned, this.names, z.hour * 60 + z.minute)
        val now = System.currentTimeMillis(); val day = today().plusDays(r.dayOffset.toLong()); val t = if (r.dayOffset == 0) now else Instant.ofEpochMilli(now).atZone(zone).plusDays(r.dayOffset.toLong()).toInstant().toEpochMilli()
        val known = cats.map { it.id }.toSet()
        return Parsed(r.items.map { if (it.kind == Entry.TIME) span(it.cat, day, (it.t - 1).toInt(), it.minutes, now) else if (it.t > 0) it.copy(t = minute(day, (it.t - 1).toInt())) else it.copy(t = t, cat = if (it.kind == Entry.MONEY && it.amount < 0 && it.cat !in known) (if ("altro" in known) "altro" else cats.first().id) else it.cat) }, r.unknown, r.dayOffset, r.start, r.stop, r.startSport, r.stopSport, r.newTask, r.at)
    }

    /* ---- time ---- */
    private fun setTasks() { tasks = db.tasks(); names = TaskNames(tasks) }
    fun minute(d: LocalDate, m: Int) = d.atStartOfDay().plusMinutes(m.toLong()).atZone(zone).toInstant().toEpochMilli()
    /** Without a start: today it ends now, on another day it starts at nine. */
    fun span(task: String, d: LocalDate, start: Int, minutes: Int, now: Long): Entry {
        val a = if (start >= 0) minute(d, start) else if (d == today()) now - minutes * 60000L else minute(d, 540)
        return Entry(kind = Entry.TIME, cat = task, t = a, end = a + minutes * 60000L)
    }
    fun task(id: String) = tasks.firstOrNull { it.id == id }
    fun addTask(name: String): Task {
        val n = name.trim().replace(Regex("\\s+"), " ").take(40); tasks.firstOrNull { Txt.norm(it.name) == Txt.norm(n) }?.let { if (it.hidden) putTask(it.copy(hidden = false)); return task(it.id)!! }
        val t = Task("t" + System.currentTimeMillis() + tasks.size, n, (0..7).minByOrNull { c -> tasks.count { !it.hidden && it.color == c } } ?: 0, (tasks.maxOfOrNull { it.sort } ?: 0) + 1); putTask(t); return t
    }
    fun putTask(t: Task) { db.put(t); setTasks(); touch() }
    fun deleteTask(id: String) { db.tx { db.deleteTask(id) }; entries = entries.filter { it.kind != Entry.TIME || it.cat != id }; setTasks(); touch() }
    val running: List<Entry> get() = entries.filter { it.kind == Entry.TIME && it.end == 0L }
    /** Several activities can run together, but each one only once. */
    fun startTask(id: String, at: Long = System.currentTimeMillis()) { if (running.none { it.cat == id }) add(listOf(Entry(kind = Entry.TIME, cat = id, t = minOf(at, System.currentTimeMillis())))) }
    /** Returns what was saved; a tap undone within three seconds leaves no trace. */
    fun stopTask(id: String, at: Long = System.currentTimeMillis()): Entry? { val e = running.firstOrNull { it.cat == id } ?: return null; val end = if (at > e.t) at else System.currentTimeMillis()
        if (end - e.t < 3000) { remove(listOf(e.id)); return null }; val n = e.copy(end = end); update(n); return n }
    private var seen: LocalDate? = null
    /** Screens left open over midnight move on to the new day. */
    fun newDay() { val d = today(); if (seen != null && seen != d) { touch(); book() }; seen = d }

    /* ---- what looks ahead: goals, repeated costs, reminders, medicines ---- */
    fun keep(n: Extra) { x = n; prefs().edit().putString("x", n.json().toString()).apply(); rev++ }
    fun id() = java.util.UUID.randomUUID().toString().take(8)
    fun put(g: Goal) = keep(x.copy(goals = x.goals.filter { it.id != g.id } + g))
    fun put(r: Repeat) = keep(x.copy(repeats = x.repeats.filter { it.id != r.id } + r)).also { book() }
    fun put(n: Note) = keep(x.copy(notes = (x.notes.filter { it.id != n.id } + n).sortedBy { it.at }))
    fun put(m: Med) = keep(x.copy(meds = x.meds.filter { it.id != m.id } + m.copy(times = m.times.distinct().sorted())))
    /** When a repeated reminder comes next after the time it holds. */
    fun later(n: Note): Long { val z = Instant.ofEpochMilli(n.at).atZone(zone); var d = Plan.after(z.toLocalDate(), n.every, n.days, n.step, n.nth); var k = 0
        while (d.toEpochDay() in n.skips && k++ < 60) d = Plan.after(d, n.every, n.days, n.step, n.nth); return minute(d, z.hour * 60 + z.minute) }
    /** True when [t] falls after the last day of the series. */
    fun over(n: Note, t: Long) = n.until > 0 && Instant.ofEpochMilli(t).atZone(zone).toLocalDate().toEpochDay() > n.until
    /** Moves a repeated reminder past this turn, to the first time still to come. */
    fun skip(n: Note): Note { val now = System.currentTimeMillis(); var t = later(n); var k = 0; while (t <= now && k++ < 800) t = later(n.copy(at = t)); return (if (over(n, t)) n.copy(done = true) else n.copy(at = t, told = false, done = false)).also { put(it) } }
    fun dropGoal(id: String) = keep(x.copy(goals = x.goals.filter { it.id != id }))
    fun dropRepeat(id: String) = keep(x.copy(repeats = x.repeats.filter { it.id != id }))
    fun dropNote(id: String) = keep(x.copy(notes = x.notes.filter { it.id != id }))
    fun dropMed(id: String) = keep(x.copy(meds = x.meds.filter { it.id != id }, taken = x.taken.filterNot { it.startsWith("$id|") }.toSet()))
    fun took(med: String, minute: Int, yes: Boolean) { val k = Plan.key(med, today().toEpochDay(), minute); val old = today().toEpochDay() - 400
        keep(x.copy(taken = (if (yes) x.taken + k else x.taken - k).filterTo(HashSet()) { (it.split('|').getOrNull(1)?.toLongOrNull() ?: 0) >= old })) }
    /** Writes down the repeated costs that have come due, once each, however long the app stayed closed. */
    fun book(): Int {
        val d = today(); val known = cats.map { it.id }.toSet(); val out = ArrayList<Entry>(); var changed = false
        val l = x.repeats.map { r -> if (!r.on) r else { val (days, next) = Plan.due(r, d); if (next.toEpochDay() == r.next) r else { changed = true
            days.forEach { out.add(Entry(kind = Entry.MONEY, t = minute(it, 480), amount = r.amount, cat = if (r.amount > 0) Cats.INCOME else if (r.cat in known) r.cat else if ("altro" in known) "altro" else cats.first().id, note = r.note)) }; r.copy(next = next.toEpochDay()) } } }
        if (changed) { x = x.copy(repeats = l); prefs().edit().putString("x", x.json().toString()).apply(); if (out.isNotEmpty()) add(out) else rev++ }
        return out.size
    }
    /** Glasses of water are ordinary food entries, so saying "ho bevuto un bicchiere d'acqua" counts too. */
    const val GLASS = 200.0
    fun waterMl(d: LocalDate = today()): Double { val l = ledger(); return entries.filter { it.kind == Entry.FOOD && it.food == "acqua" && l.dateOf(it.t) == d }.sumOf { it.grams } }
    fun glass(more: Boolean) { if (more) add(listOf(Entry(kind = Entry.FOOD, t = System.currentTimeMillis(), food = "acqua", grams = GLASS)))
        else { val l = ledger(); entries.firstOrNull { it.kind == Entry.FOOD && it.food == "acqua" && l.dateOf(it.t) == today() }?.let { remove(listOf(it.id)) } } }
    fun learn(note: String, cat: String) { Txt.norm(note).split(' ').filter { it.length > 3 && !it[0].isDigit() }.forEach { db.learn(it, cat) }; learned = db.learned() }

    fun putCat(c: Category) { db.put(c); cats = db.categories(); touch() }
    fun canDelete(id: String) = id != "altro" && entries.none { it.kind == Entry.MONEY && it.cat == id }
    fun deleteCat(id: String) { if (canDelete(id)) { db.deleteCategory(id); cats = db.categories(); learned = db.learned(); if (id in s.caps) set(s.copy(caps = s.caps - id)) else touch() } }
    /** The most to spend on a category in a month, in cents; nothing or zero takes the cap away. */
    fun cap(id: String, cents: Long) = set(s.copy(caps = if (cents > 0) s.caps + (id to cents) else s.caps - id))
    fun catName(id: String): String {
        if (id == Cats.INCOME) return if (s.lang == "it") "Entrata" else "Income"
        val c = cats.firstOrNull { it.id == id }; if (c != null && c.name.isNotEmpty()) return c.name
        return Cats.seed.firstOrNull { it.id == id }?.let { if (s.lang == "it") it.it else it.en } ?: id
    }

    fun addFood(name: String, portion: Double, v: DoubleArray): Food {
        val id = db.putFood(CustomFood(0, name.trim(), portion, v.joinToString(" "))); foods.setCustom(db.foods().map { asFood(it) }); touch(); return foods.custom.first { it.key == "c:$id" }
    }
    fun usda(): Sequence<Food> = ctx.assets.open("usda.tsv").bufferedReader().readLines().asSequence().filter { it.isNotBlank() }.map { FoodBook.usda(it) }

    fun addSteps(l: List<HourSteps>) { db.tx { l.forEach { db.addSteps(it) } }; steps = db.steps(); touch() }

    /** Recorded hours replace what was stored, and never lower it: the phone keeps only the last days. */
    fun setSteps(l: List<HourSteps>) {
        if (l.isEmpty()) return
        val old = steps.associateBy { it.day to it.hour }
        val diff = l.mapNotNull { x -> val o = old[x.day to x.hour]; val n = x.n - (o?.n ?: 0); if (n > 0) HourSteps(x.day, x.hour, n, maxOf(0, x.fast - (o?.fast ?: 0))) else null }
        if (diff.isNotEmpty()) addSteps(diff)
    }

    /* ---- backup ---- */
    private fun photoDir() = File(ctx.filesDir, "photos")
    fun photoFiles(): List<File> = entries.filter { it.photo.isNotEmpty() }.map { File(it.photo) }
    fun backup(): String = JSONObject().apply {
        put("app", "orma"); put("version", 2); put("saved", System.currentTimeMillis()); put("settings", s.json())
        put("entries", JSONArray(entries.map { e -> JSONArray(listOf(e.kind, e.t, e.amount, e.cat, e.note, e.food, e.grams, e.act, e.minutes, e.km, e.kcal, e.steps, e.kg, e.end, if (e.photo.isEmpty()) "" else File(e.photo).name)) }))
        put("tasks", JSONArray(tasks.map { JSONArray(listOf(it.id, it.name, it.color, it.sort, it.hidden)) }))
        put("categories", JSONArray(cats.map { JSONArray(listOf(it.id, it.name, it.icon, it.fixed, it.sort)) }))
        put("learned", JSONObject(learned)); put("budgets", JSONArray(budgets.map { JSONArray(listOf(it.first, it.second)) }))
        put("foods", JSONArray(db.foods().map { JSONArray(listOf(it.id, it.name, it.portion, it.v)) }))
        put("steps", JSONArray(steps.map { JSONArray(listOf(it.day, it.hour, it.n, it.fast)) }))
        put("extra", x.json())
    }.toString()

    /** What a copy holds, to show before it is used; null if the text is not a copy of Orma. */
    fun peek(text: String): Pair<Long, Int>? = runCatching { val j = JSONObject(text); require(whole(j)); j.optLong("saved") to j.getJSONArray("entries").length() }.getOrNull()
    private fun whole(j: JSONObject) = j.optString("app") == "orma" && listOf("entries", "categories", "budgets", "foods", "steps").all { j.optJSONArray(it) != null } && j.optJSONObject("settings") != null && j.optJSONObject("learned") != null
    private val PHOTO = Regex("p\\d{1,20}\\.jpg")

    /**
     * Brings a copy back, in one transaction: a broken file changes nothing. Returns how many entries came in.
     * With [merge] what is on the phone stays, and only what is missing is added; otherwise the copy replaces everything.
     */
    fun restore(text: String, merge: Boolean = false, photos: File? = null): Int {
        val j = JSONObject(text); require(whole(j))
        fun rows(k: String): List<JSONArray> = if (!j.has(k)) emptyList() else j.getJSONArray(k).let { a -> (0 until a.length()).map { a.getJSONArray(it) } }
        fun photo(a: JSONArray): String { val n = a.optString(14); return if (!PHOTO.matches(n) || !(photos?.let { File(it, n).isFile } == true || merge && File(photoDir(), n).isFile)) "" else File(photoDir(), n).absolutePath }
        fun entry(a: JSONArray) = Entry(0, a.getString(0), a.getLong(1), a.getLong(2), a.getString(3), a.getString(4), a.getString(5), a.getDouble(6), a.getString(7), a.getInt(8), a.getDouble(9), a.getInt(10), a.getInt(11), a.getDouble(12), photo(a), a.optLong(13))
        fun task(a: JSONArray) = Task(a.getString(0), a.getString(1), a.getInt(2), a.getInt(3), a.getBoolean(4))
        fun cat(a: JSONArray) = Category(a.getString(0), a.getString(1), a.getString(2), a.getBoolean(3), a.getInt(4))
        fun food(a: JSONArray) = CustomFood(a.getLong(0), a.getString(1), a.getDouble(2), a.getString(3))
        val added = db.tx {
            if (!merge) {
                db.wipe()
                val l = rows("entries").map(::entry); l.forEach { db.put(it) }; rows("tasks").forEach { db.put(task(it)) }; rows("categories").forEach { db.put(cat(it)) }
                j.getJSONObject("learned").let { w -> w.keys().forEach { db.learn(it, w.getString(it)) } }
                rows("budgets").forEach { db.putBudget(it.getLong(0), it.getLong(1)) }; rows("foods").forEach { db.putFood(food(it)) }
                rows("steps").forEach { db.addSteps(HourSteps(it.getLong(0), it.getInt(1), it.getInt(2), it.getInt(3))) }
                l.size
            } else {
                // the same activity, category or food may have another id on the other phone: they are matched by name
                val taskId = HashMap<String, String>(); val have = db.tasks()
                rows("tasks").map(::task).forEach { t -> val mine = have.firstOrNull { it.id == t.id } ?: have.firstOrNull { Txt.norm(it.name) == Txt.norm(t.name) }; if (mine != null) taskId[t.id] = mine.id else { db.put(t.copy(sort = have.size + taskId.size)); taskId[t.id] = t.id } }
                val catId = HashMap<String, String>(); val cs = db.categories()
                rows("categories").map(::cat).forEach { c -> val mine = cs.firstOrNull { it.id == c.id } ?: cs.firstOrNull { c.name.isNotEmpty() && Txt.norm(it.name) == Txt.norm(c.name) }; if (mine != null) catId[c.id] = mine.id else { db.put(c.copy(sort = cs.size + catId.size)); catId[c.id] = c.id } }
                val foodId = HashMap<String, String>(); val fs = db.foods()
                rows("foods").map(::food).forEach { f -> val mine = fs.firstOrNull { it.name == f.name && it.v == f.v && it.portion == f.portion }; foodId["c:" + f.id] = "c:" + (mine?.id ?: db.putFood(f.copy(id = 0))) }
                fun key(e: Entry) = listOf(e.kind, e.t, e.amount, e.cat, e.note, e.food, e.grams, e.act, e.minutes, e.km, e.kcal, e.steps, e.kg, e.end)
                val known = db.entries().mapTo(HashSet()) { key(it) }; var n = 0
                rows("entries").map(::entry).forEach { e0 ->
                    if (e0.kind == Entry.TIME && e0.end == 0L) return@forEach        // a timer still running on the other phone
                    val e = e0.copy(cat = when (e0.kind) { Entry.TIME -> taskId[e0.cat] ?: e0.cat; Entry.MONEY -> catId[e0.cat] ?: e0.cat; else -> e0.cat }, food = foodId[e0.food] ?: e0.food)
                    if (known.add(key(e))) { db.put(e); n++ }
                }
                val words = db.learned(); j.getJSONObject("learned").let { w -> w.keys().forEach { if (it !in words) db.learn(it, catId[w.getString(it)] ?: w.getString(it)) } }
                val months = db.budgets().map { it.first }.toSet(); rows("budgets").forEach { if (it.getLong(0) !in months) db.putBudget(it.getLong(0), it.getLong(1)) }
                val hours = db.steps().associateBy { it.day to it.hour }
                rows("steps").forEach { a -> val o = hours[a.getLong(0) to a.getInt(1)]; val d = a.getInt(2) - (o?.n ?: 0); if (d > 0) db.addSteps(HourSteps(a.getLong(0), a.getInt(1), d, maxOf(0, a.getInt(3) - (o?.fast ?: 0)))) }
                n
            }
        }
        // photos move in only once the data is safely written
        photos?.listFiles()?.forEach { f -> val to = File(photoDir().apply { mkdirs() }, f.name); if (!to.exists()) f.copyTo(to) }; photos?.deleteRecursively()
        // what looks ahead: a full restore takes the copy's, a merge adds only what is not here yet; calendar rows belong to the phone they were made on
        val ex = Extra.of(j.optJSONObject("extra")).let { e -> e.copy(notes = e.notes.map { it.copy(event = 0) }) }
        if (!merge) keep(ex) else keep(x.copy(goals = x.goals + ex.goals.filter { g -> x.goals.none { it.id == g.id || it.name == g.name && it.target == g.target } },
            repeats = x.repeats + ex.repeats.filter { r -> x.repeats.none { it.id == r.id || it.note == r.note && it.amount == r.amount && it.day == r.day } },
            notes = (x.notes + ex.notes.filter { n -> x.notes.none { it.id == n.id || it.text == n.text && it.at == n.at } }).sortedBy { it.at },
            meds = x.meds + ex.meds.filter { m -> x.meds.none { it.id == m.id || it.name == m.name } }, taken = x.taken + ex.taken))
        load()
        if (!merge) { val used = entries.mapTo(HashSet()) { it.photo }; photoDir().listFiles()?.forEach { if (it.absolutePath !in used) it.delete() } }
        if (merge) { entries.filter { it.kind == Entry.WEIGHT }.maxByOrNull { it.t }?.let { weigh(listOf(it)) }; touch() }
        else set(Settings.of(j.getJSONObject("settings")).copy(runAct = "", runStart = 0, runSteps = 0, lastBackup = System.currentTimeMillis(), backupSnooze = 0))
        return added
    }
}
