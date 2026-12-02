package org.bibleai

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.io.File

class ChatHistory(context: Context) : ExchangeHistory, AutoCloseable {
    private val db = SQLiteDatabase.openOrCreateDatabase(File(context.noBackupFilesDir,"offline-chats-v1.db"),null)
    init {
        db.execSQL("CREATE TABLE IF NOT EXISTS event (id TEXT PRIMARY KEY, grp TEXT NOT NULL, wire BLOB NOT NULL, shared INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE INDEX IF NOT EXISTS by_group ON event(grp)")
    }
    override fun ids(group: String): List<String> = db.rawQuery("SELECT id FROM event WHERE grp=? ORDER BY rowid", arrayOf(group)).use {
        buildList { while (it.moveToNext()) add(it.getString(0)) }
    }
    fun events(group: String) = db.rawQuery("SELECT wire FROM event WHERE grp=? ORDER BY rowid",arrayOf(group)).use {
        buildList { while (it.moveToNext()) add(ChatEvent.parse(it.getBlob(0)).copy(media = byteArrayOf())) }
    }
    fun shared(group: String) = db.rawQuery("SELECT id FROM event WHERE grp=? AND shared=1",arrayOf(group)).use {
        buildSet { while (it.moveToNext()) add(it.getString(0)) }
    }
    override fun wire(group: String, id: String) = db.rawQuery("SELECT wire FROM event WHERE grp=? AND id=?",arrayOf(group,id)).use {
        check(it.moveToFirst()); it.getBlob(0)
    }
    override fun save(event: ChatEvent, exchanged: Boolean) {
        val values = ContentValues().apply { put("id",event.id); put("grp",event.group); put("wire",event.wire()); put("shared",if(exchanged) 1 else 0) }
        val inserted = db.insertWithOnConflict("event",null,values,SQLiteDatabase.CONFLICT_IGNORE)
        if (inserted == -1L) require(wire(event.group, event.id).contentEquals(event.wire()))
        if (exchanged) markShared(event.group,event.id)
    }
    override fun markShared(group:String,id:String) = db.execSQL("UPDATE event SET shared=1 WHERE grp=? AND id=?",arrayOf(group,id))
    override fun close() = db.close()
}
