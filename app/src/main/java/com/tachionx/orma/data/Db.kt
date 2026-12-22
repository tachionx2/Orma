package com.tachionx.orma.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.tachionx.orma.core.Entry
import com.tachionx.orma.core.HourSteps

data class Category(val id: String, val name: String, val icon: String, val fixed: Boolean, val sort: Int)

class Db(c: Context) : SQLiteOpenHelper(c, "orma.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE entries (id INTEGER PRIMARY KEY AUTOINCREMENT, kind TEXT NOT NULL, t INTEGER NOT NULL, amount INTEGER NOT NULL DEFAULT 0, cat TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '', food TEXT NOT NULL DEFAULT '', grams REAL NOT NULL DEFAULT 0, act TEXT NOT NULL DEFAULT '', minutes INTEGER NOT NULL DEFAULT 0, km REAL NOT NULL DEFAULT 0, kcal INTEGER NOT NULL DEFAULT 0, steps INTEGER NOT NULL DEFAULT 0, kg REAL NOT NULL DEFAULT 0, photo TEXT NOT NULL DEFAULT '')")
        db.execSQL("CREATE INDEX entries_t ON entries(t)")
        db.execSQL("CREATE TABLE categories (id TEXT PRIMARY KEY, name TEXT NOT NULL, icon TEXT NOT NULL, fixed INTEGER NOT NULL, sort INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE learned (word TEXT PRIMARY KEY, cat TEXT NOT NULL)")
        db.execSQL("CREATE TABLE foods (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, portion REAL NOT NULL, v TEXT NOT NULL)")
        db.execSQL("CREATE TABLE steps (day INTEGER NOT NULL, hour INTEGER NOT NULL, n INTEGER NOT NULL, fast INTEGER NOT NULL, PRIMARY KEY(day, hour))")
        db.execSQL("CREATE TABLE budgets (start INTEGER PRIMARY KEY, amount INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, a: Int, b: Int) {}

    private fun <T> list(sql: String, f: (Cursor) -> T): List<T> = readableDatabase.rawQuery(sql, null).use { c -> ArrayList<T>(c.count).apply { while (c.moveToNext()) add(f(c)) } }

    fun entries() = list("SELECT id,kind,t,amount,cat,note,food,grams,act,minutes,km,kcal,steps,kg,photo FROM entries ORDER BY t DESC, id DESC") {
        Entry(it.getLong(0), it.getString(1), it.getLong(2), it.getLong(3), it.getString(4), it.getString(5), it.getString(6), it.getDouble(7), it.getString(8), it.getInt(9), it.getDouble(10), it.getInt(11), it.getInt(12), it.getDouble(13), it.getString(14))
    }
    fun put(e: Entry): Entry {
        val v = ContentValues().apply {
            if (e.id != 0L) put("id", e.id)
            put("kind", e.kind); put("t", e.t); put("amount", e.amount); put("cat", e.cat); put("note", e.note); put("food", e.food); put("grams", e.grams)
            put("act", e.act); put("minutes", e.minutes); put("km", e.km); put("kcal", e.kcal); put("steps", e.steps); put("kg", e.kg); put("photo", e.photo)
        }
        return e.copy(id = writableDatabase.insertWithOnConflict("entries", null, v, SQLiteDatabase.CONFLICT_REPLACE))
    }
    fun delete(id: Long) { writableDatabase.delete("entries", "id=?", arrayOf(id.toString())) }

    fun categories() = list("SELECT id,name,icon,fixed,sort FROM categories ORDER BY sort,id") { Category(it.getString(0), it.getString(1), it.getString(2), it.getInt(3) == 1, it.getInt(4)) }
    fun put(c: Category) { writableDatabase.execSQL("INSERT OR REPLACE INTO categories VALUES(?,?,?,?,?)", arrayOf<Any>(c.id, c.name, c.icon, if (c.fixed) 1 else 0, c.sort)) }
    fun deleteCategory(id: String) { writableDatabase.delete("categories", "id=?", arrayOf(id)); writableDatabase.delete("learned", "cat=?", arrayOf(id)) }
    fun learned() = list("SELECT word,cat FROM learned") { it.getString(0) to it.getString(1) }.toMap()
    fun learn(w: String, c: String) { writableDatabase.execSQL("INSERT OR REPLACE INTO learned VALUES(?,?)", arrayOf<Any>(w, c)) }

    fun foods() = list("SELECT id,name,portion,v FROM foods") { CustomFood(it.getLong(0), it.getString(1), it.getDouble(2), it.getString(3)) }
    fun putFood(f: CustomFood) { writableDatabase.execSQL("INSERT INTO foods(id,name,portion,v) VALUES(?,?,?,?)", arrayOf(if (f.id == 0L) null else f.id, f.name, f.portion, f.v)) }

    fun steps() = list("SELECT day,hour,n,fast FROM steps") { HourSteps(it.getLong(0), it.getInt(1), it.getInt(2), it.getInt(3)) }
    fun addSteps(s: HourSteps) {
        writableDatabase.execSQL("INSERT OR IGNORE INTO steps VALUES(?,?,0,0)", arrayOf<Any>(s.day, s.hour))
        writableDatabase.execSQL("UPDATE steps SET n=n+?, fast=fast+? WHERE day=? AND hour=?", arrayOf<Any>(s.n, s.fast, s.day, s.hour))
    }
    fun budgets() = list("SELECT start,amount FROM budgets ORDER BY start") { it.getLong(0) to it.getLong(1) }
    fun putBudget(start: Long, amount: Long) { writableDatabase.execSQL("INSERT OR REPLACE INTO budgets VALUES(?,?)", arrayOf<Any>(start, amount)) }

    fun wipe() { listOf("entries", "categories", "learned", "foods", "steps", "budgets").forEach { writableDatabase.delete(it, null, null) } }
    fun <T> tx(f: () -> T): T { val d = writableDatabase; d.beginTransaction(); try { val r = f(); d.setTransactionSuccessful(); return r } finally { d.endTransaction() } }
}

data class CustomFood(val id: Long, val name: String, val portion: Double, val v: String)
