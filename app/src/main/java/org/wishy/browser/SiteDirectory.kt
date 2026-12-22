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

    fun touch(id: Int) = data.edit().putLong("visited_$id", System.currentTimeMillis()).apply()

    fun save(id: Int, name: String, url: String) {
        val p = Prefs(context, id)
        if (p.homeUrl != url) p.lastSitePage = null
        p.homeUrl = url
        data.edit().putString("label_$id", name.trim()).apply()
    }

    fun remove(id: Int) {
        Prefs(context, id).removeSite()
        data.edit().remove("label_$id").remove("visited_$id").apply()
        if (startup == id) startup = -1
    }
}
