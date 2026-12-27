package io.github.lbdslbds.cilan

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.content.res.AssetManager
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.system.Os
import java.io.Closeable

class BundledDictionary(private val assets: AssetManager) : Closeable {
    private val handles = mutableListOf<AssetFileDescriptor>()
    private fun open(name: String): Pages {
        val file = assets.openFd(name)
        handles += file
        return Pages { pos, bytes ->
            require(pos >= 0 && pos + bytes.size <= file.length)
            var n = 0
            while (n < bytes.size) {
                val read = Os.pread(file.fileDescriptor, bytes, n, bytes.size - n, file.startOffset + pos + n)
                check(read > 0)
                n += read
            }
        }
    }
    val dictionary by lazy {
        Dictionary(open("words.clx"), open("han.clx")) {
            assets.open("spell.clx", AssetManager.ACCESS_STREAMING)
        }
    }
    override fun close() = handles.forEach { it.close() }
}

data class Item(val key: String, val label: String, val gloss: String)

/** Only word lookups and explicitly saved words are persisted. Never store sentence inputs. */
class Library(context: Context) : SQLiteOpenHelper(context, "library.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        for (table in listOf("stars", "recent"))
            db.execSQL("CREATE TABLE $table (id INTEGER PRIMARY KEY, term TEXT UNIQUE, title TEXT, gloss TEXT)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private fun table(stars: Boolean) = if (stars) "stars" else "recent"
    private fun put(entry: Entry, stars: Boolean) {
        writableDatabase.execSQL("INSERT OR REPLACE INTO " + table(stars) +
            " (term,title,gloss) VALUES (?,?,?)", arrayOf(entry.key, entry.word, entry.brief.take(90)))
    }
    fun mark(entry: Entry, saved: Boolean) {
        if (saved) put(entry, true)
        else writableDatabase.delete("stars", "term = ?", arrayOf(entry.key))
    }
    fun saved(key: String) = readableDatabase.rawQuery(
        "SELECT 1 FROM stars WHERE term = ?", arrayOf(key)).use { it.moveToFirst() }

    fun record(entry: Entry) {
        put(entry, false)
        writableDatabase.execSQL("DELETE FROM recent WHERE id IN (SELECT id FROM recent ORDER BY id DESC LIMIT -1 OFFSET 100)")
    }
    fun clearRecent() { writableDatabase.delete("recent", null, null) }
    fun list(stars: Boolean, size: Int, offset: Int = 0): List<Item> {
        val sql = "SELECT term,title,gloss FROM " + table(stars) + " ORDER BY id DESC LIMIT ? OFFSET ?"
        return readableDatabase.rawQuery(sql, arrayOf(size.toString(), offset.toString())).use { c ->
            buildList { while (c.moveToNext()) add(Item(c.getString(0), c.getString(1), c.getString(2))) }
        }
    }
}

fun Context.topic(key: String): List<Item> = assets.open("topics.txt").bufferedReader().useLines { lines ->
    lines.filter { it.startsWith(key + "\t") }.map {
        val row = it.split('\t')
        Item(row[1], row[2], row[3])
    }.toList()
}
