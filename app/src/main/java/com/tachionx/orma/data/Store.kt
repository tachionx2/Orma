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
    var entries: List<Entry> = emptyList(); private set
    var steps: List<HourSteps> = emptyList(); private set
    var cats: List<Category> = emptyList(); private set
    var learned: Map<String, String> = emptyMap(); private set
    var budgets: List<Pair<Long, Long>> = emptyList(); private set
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
        load(); ready = true
    }
    private fun prefs() = ctx.getSharedPreferences("orma", Context.MODE_PRIVATE)
    val context: Context get() = ctx
    val sensor get() = ctx.getSharedPreferences("sensor", Context.MODE_PRIVATE)

    private fun load() {
        if (db.categories().isEmpty()) db.tx { Cats.seed.forEachIndexed { i, x -> db.put(Category(x.id, "", x.icon, x.fixed, i)) } }
        cats = db.categories(); learned = db.learned(); entries = db.entries(); steps = db.steps(); budgets = db.budgets()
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
        val r = parser.parse(text, s.lang, today(), s.me.w, names + learned)
        val now = System.currentTimeMillis(); val t = if (r.dayOffset == 0) now else Instant.ofEpochMilli(now).atZone(zone).plusDays(r.dayOffset.toLong()).toInstant().toEpochMilli()
        val known = cats.map { it.id }.toSet()
        return Parsed(r.items.map { it.copy(t = t, cat = if (it.kind == Entry.MONEY && it.amount < 0 && it.cat !in known) (if ("altro" in known) "altro" else cats.first().id) else it.cat) }, r.unknown, r.dayOffset)
    }
    fun learn(note: String, cat: String) { Txt.norm(note).split(' ').filter { it.length > 3 && !it[0].isDigit() }.forEach { db.learn(it, cat) }; learned = db.learned() }

    fun putCat(c: Category) { db.put(c); cats = db.categories(); touch() }
    fun canDelete(id: String) = id != "altro" && entries.none { it.kind == Entry.MONEY && it.cat == id }
    fun deleteCat(id: String) { if (canDelete(id)) { db.deleteCategory(id); cats = db.categories(); learned = db.learned(); touch() } }
    fun catName(id: String): String {
        if (id == Cats.INCOME) return if (s.lang == "it") "Entrata" else "Income"
        val c = cats.firstOrNull { it.id == id }; if (c != null && c.name.isNotEmpty()) return c.name
        return Cats.seed.firstOrNull { it.id == id }?.let { if (s.lang == "it") it.it else it.en } ?: id
    }

    fun addFood(name: String, portion: Double, v: DoubleArray): Food {
        db.putFood(CustomFood(0, name.trim(), portion, v.joinToString(" "))); foods.setCustom(db.foods().map { asFood(it) }); touch(); return foods.custom.last()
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
    fun backup(): String = JSONObject().apply {
        put("app", "orma"); put("version", 1); put("settings", s.json())
        put("entries", JSONArray(entries.map { e -> JSONArray(listOf(e.kind, e.t, e.amount, e.cat, e.note, e.food, e.grams, e.act, e.minutes, e.km, e.kcal, e.steps, e.kg)) }))
        put("categories", JSONArray(cats.map { JSONArray(listOf(it.id, it.name, it.icon, it.fixed, it.sort)) }))
        put("learned", JSONObject(learned)); put("budgets", JSONArray(budgets.map { JSONArray(listOf(it.first, it.second)) }))
        put("foods", JSONArray(db.foods().map { JSONArray(listOf(it.id, it.name, it.portion, it.v)) }))
        put("steps", JSONArray(steps.map { JSONArray(listOf(it.day, it.hour, it.n, it.fast)) }))
    }.toString()

    /** Replaces everything, in one transaction: a broken file changes nothing. */
    fun restore(text: String) {
        val j = JSONObject(text); require(j.optString("app") == "orma")
        fun rows(k: String): List<JSONArray> = j.getJSONArray(k).let { a -> (0 until a.length()).map { a.getJSONArray(it) } }
        db.tx {
            db.wipe()
            rows("entries").forEach { a -> db.put(Entry(0, a.getString(0), a.getLong(1), a.getLong(2), a.getString(3), a.getString(4), a.getString(5), a.getDouble(6), a.getString(7), a.getInt(8), a.getDouble(9), a.getInt(10), a.getInt(11), a.getDouble(12))) }
            rows("categories").forEach { a -> db.put(Category(a.getString(0), a.getString(1), a.getString(2), a.getBoolean(3), a.getInt(4))) }
            j.getJSONObject("learned").let { l -> l.keys().forEach { db.learn(it, l.getString(it)) } }
            rows("budgets").forEach { a -> db.putBudget(a.getLong(0), a.getLong(1)) }
            rows("foods").forEach { a -> db.putFood(CustomFood(a.getLong(0), a.getString(1), a.getDouble(2), a.getString(3))) }
            rows("steps").forEach { a -> db.addSteps(HourSteps(a.getLong(0), a.getInt(1), a.getInt(2), a.getInt(3))) }
        }
        load(); set(Settings.of(j.getJSONObject("settings")).copy(runAct = "", runStart = 0, runSteps = 0))
    }
}
