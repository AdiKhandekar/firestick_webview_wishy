package org.wishy.browser

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import kotlinx.coroutines.*
import java.util.concurrent.Executors

internal data class Watch(val slot:Int, val page:String, val title:String, val seconds:Int, val duration:Int) {
    val key get() = "$slot|$duration|$page"
    fun stamp(t:Int) = "%d:%02d:%02d".format(t/3600,t/60%60,t%60)
}

internal object PlaybackHistory {
    private val worker = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + worker)
    private var helper: SQLiteOpenHelper? = null
    private fun db(ctx:Context): SQLiteDatabase {
        val h = helper ?: object:SQLiteOpenHelper(ctx.applicationContext,"streamy-history.db",null,1) {
            override fun onCreate(db:SQLiteDatabase) {
                db.execSQL("CREATE TABLE watch (id TEXT UNIQUE, site INTEGER, page TEXT, title TEXT, position INTEGER, duration INTEGER)")
            }
            override fun onUpgrade(db:SQLiteDatabase, old:Int, new:Int) = Unit
        }.also { helper=it }
        return h.writableDatabase
    }
    private fun write(ctx:Context, action:(SQLiteDatabase)->Unit) {
        val app=ctx.applicationContext
        scope.launch { runCatching { action(db(app)) } }
    }
    fun record(ctx:Context,w:Watch) = write(ctx) { db ->
        if (Completion.reached(w.seconds, w.duration)) db.delete("watch","id=?",arrayOf(w.key))
        else if (w.seconds >= 60) {
            db.execSQL("INSERT OR REPLACE INTO watch VALUES(?,?,?,?,?,?)",
                arrayOf<Any>(w.key,w.slot,w.page,w.title,w.seconds,w.duration))
            db.execSQL("DELETE FROM watch WHERE rowid IN (SELECT rowid FROM watch ORDER BY rowid DESC LIMIT -1 OFFSET 100)")
        }
    }
    fun remove(ctx:Context,w:Watch) = write(ctx) { it.delete("watch","id=?",arrayOf(w.key)) }
    fun forget(ctx:Context,id:Int) = write(ctx) { it.delete("watch","site=?",arrayOf(id.toString())) }
    fun clear(ctx:Context) = write(ctx) { it.delete("watch",null,null) }
    suspend fun recent(ctx:Context):List<Watch> = withContext(worker) {
        runCatching {
            db(ctx).rawQuery("SELECT site,page,title,position,duration FROM watch ORDER BY rowid DESC",null).use { c ->
                buildList {
                    while(c.moveToNext()) add(Watch(c.getInt(0),c.getString(1),c.getString(2),c.getInt(3),c.getInt(4)))
                }
            }
        }.getOrDefault(emptyList())
    }
}

internal fun historyDefault(url:String):Boolean =
    Uri.parse(url).host?.lowercase()?.removePrefix("www.") == "cinejoy.pk"
