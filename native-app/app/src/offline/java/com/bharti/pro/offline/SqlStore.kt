package com.bharti.pro.offline

import android.annotation.SuppressLint
import android.content.Context
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Offline app ka data: phone ke andar ek SQLite file (bharti_offline.db). Har save disk par pakka hone ke baad hi "ho gaya" maana jaata hai. */
@SuppressLint("StaticFieldLeak")
object SqlStore : LocalDb.Store {
    lateinit var ctx: Context; private set
    private lateinit var h: SQLiteOpenHelper
    /** Test ke liye dobara kholna */
    fun init(c: Context) {
        ctx = c.applicationContext
        h = object : SQLiteOpenHelper(ctx, "bharti_offline.db", null, 1,
            // Android ka apna tareeka file kharab dikhe to use MITA deta hai. Hisaab kabhi apne aap nahi mitna chahiye.
            DatabaseErrorHandler { throw IllegalStateException("Data file me dikkat hai. App band karke phone restart karo; file mitayi nahi gayi hai.") }) {
            override fun onConfigure(db: SQLiteDatabase) { db.enableWriteAheadLogging() }
            override fun onOpen(db: SQLiteDatabase) { db.execSQL("PRAGMA synchronous=FULL") }
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL("CREATE TABLE docs(col TEXT NOT NULL, id TEXT NOT NULL, json TEXT NOT NULL, PRIMARY KEY(col, id))")
                db.execSQL("CREATE TABLE users(email TEXT PRIMARY KEY, salt TEXT NOT NULL, hash TEXT NOT NULL)")
            }
            override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}
        }
    }

    private const val PART = 400_000 // Android ek baar me ~2 MB hi padhta hai; bada record tukdon me

    override fun readAll(col: String): List<Pair<String, String>> {
        val db = h.readableDatabase; val out = ArrayList<Pair<String, String>>(); val big = ArrayList<String>()
        db.rawQuery("SELECT id, json FROM docs WHERE col=? AND length(json)<=$PART ORDER BY id", arrayOf(col)).use { c -> while (c.moveToNext()) out.add(c.getString(0) to c.getString(1)) }
        db.rawQuery("SELECT id FROM docs WHERE col=? AND length(json)>$PART", arrayOf(col)).use { c -> while (c.moveToNext()) big.add(c.getString(0)) }
        big.forEach { id -> read(col, id)?.let { out.add(id to it) } }
        return out
    }
    fun cols(): List<String> = h.readableDatabase.rawQuery("SELECT DISTINCT col FROM docs ORDER BY col", null).use { c -> ArrayList<String>().also { while (c.moveToNext()) it.add(c.getString(0)) } }
    /** Ek-ek record (backup ke liye) */
    fun each(col: String, f: (String, String) -> Unit) {
        val ids = h.readableDatabase.rawQuery("SELECT id FROM docs WHERE col=? ORDER BY id", arrayOf(col)).use { c -> ArrayList<String>().also { while (c.moveToNext()) it.add(c.getString(0)) } }
        ids.forEach { id -> read(col, id)?.let { f(id, it) } }
    }
    override fun read(col: String, id: String): String? {
        val db = h.readableDatabase
        val n = db.rawQuery("SELECT length(json) FROM docs WHERE col=? AND id=?", arrayOf(col, id)).use { c -> if (c.moveToFirst()) c.getInt(0) else return null }
        val b = StringBuilder(n); var at = 1
        while (at <= n) {
            db.rawQuery("SELECT substr(json, $at, $PART) FROM docs WHERE col=? AND id=?", arrayOf(col, id)).use { c -> if (c.moveToFirst()) b.append(c.getString(0)) }
            at += PART
        }
        return b.toString()
    }
    override fun write(list: List<LocalDb.Write>) {
        val db = h.writableDatabase
        db.beginTransaction()
        try {
            val put = db.compileStatement("INSERT OR REPLACE INTO docs(col, id, json) VALUES(?,?,?)")
            val del = db.compileStatement("DELETE FROM docs WHERE col=? AND id=?")
            for (w in list) {
                val s = if (w.json == null) del else put
                s.bindString(1, w.col); s.bindString(2, w.id); if (w.json != null) s.bindString(3, w.json)
                if (w.json == null) s.executeUpdateDelete() else s.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    // ---------- login (isi phone ke) ----------
    fun user(email: String): Pair<String, String>? = h.readableDatabase.rawQuery("SELECT salt, hash FROM users WHERE email=?", arrayOf(email)).use { c -> if (c.moveToFirst()) c.getString(0) to c.getString(1) else null }
    fun addUser(email: String, salt: String, hash: String) { h.writableDatabase.execSQL("INSERT INTO users(email, salt, hash) VALUES(?,?,?)", arrayOf(email, salt, hash)) }
    fun setPass(email: String, salt: String, hash: String) { h.writableDatabase.execSQL("UPDATE users SET salt=?, hash=? WHERE email=?", arrayOf(salt, hash, email)) }
    fun renameUser(old: String, new: String) { h.writableDatabase.execSQL("UPDATE users SET email=? WHERE email=?", arrayOf(new, old)) }
    fun hasData(): Boolean = h.readableDatabase.rawQuery("SELECT 1 FROM docs LIMIT 1", null).use { it.moveToFirst() }
    fun owner(): String? = h.readableDatabase.rawQuery("SELECT email FROM users WHERE email NOT LIKE '%@bhartisales.in' LIMIT 1", null).use { c -> if (c.moveToFirst()) c.getString(0) else null }
    fun hasOwner(): Boolean = h.readableDatabase.rawQuery("SELECT 1 FROM users WHERE email NOT LIKE '%@bhartisales.in' LIMIT 1", null).use { it.moveToFirst() }
}
