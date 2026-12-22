package org.wishy.browser

import android.content.Context
import android.net.Uri

internal data class SavedSite(val id: Int, val name: String, val url: String, val visited: Long)

internal class SiteDirectory(private val context: Context) {
    private val data = context.getSharedPreferences("wishy_prefs", Context.MODE_PRIVATE)
    var startup: Int
        get() = data.getInt("startup", -1)
        set(value) = data.edit().putInt("startup", value).apply()

    fun site(id: Int): SavedSite? {
        if (id < 0) return null
        val url = Prefs(context, id).homeUrl ?: return null
        val host = Uri.parse(url).host ?: return null
        return SavedSite(id, data.getString("label_$id", null)?.takeIf { it.isNotBlank() } ?: host,
            url, data.getLong("visited_$id", 0))
    }

    fun sites(): List<SavedSite> = data.all.keys.asSequence()
        .filter { it.startsWith("registered_") }
        .mapNotNull { it.substringAfter('_').toIntOrNull() }
        .mapNotNull { site(it) }
        .sortedWith(compareByDescending<SavedSite> { it.visited }.thenBy { it.id })
        .toList()

    fun startSite(): Int? = when(val mode = startup) {
        -2 -> sites().firstOrNull { it.visited > 0 }?.id
        else -> site(mode)?.id
    }

    var privateMode: Boolean
        get() = data.getBoolean("private_playback",false)
        set(value) = data.edit().putBoolean("private_playback",value).apply()
    fun remembers(id:Int,url:String) = data.getBoolean("watch_$id",historyDefault(url))
    fun configure(id:Int,enabled:Boolean) {
        data.edit().putBoolean("watch_$id",enabled).apply()
        if(!enabled) PlaybackHistory.forget(context,id)
    }
    fun touch(id:Int) {
        if (!privateMode) data.edit().putLong("visited_$id",System.currentTimeMillis()).apply()
    }

    fun save(id: Int, name: String, url: String) {
        val p = Prefs(context, id)
        if (p.homeUrl != url) { p.lastSitePage = null; PlaybackHistory.forget(context,id) }
        p.homeUrl = url
        data.edit().putString("label_$id", name.trim()).apply()
    }

    fun remove(id: Int) {
        PlaybackHistory.forget(context,id)
        data.edit().remove("watch_$id").apply()
        Prefs(context, id).removeSite()
        data.edit().remove("label_$id").remove("visited_$id").apply()
        if (startup == id) startup = -1
    }
}
