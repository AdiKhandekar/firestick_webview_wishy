package org.wishy.browser

import android.content.Intent
import org.json.JSONObject
import org.json.JSONArray
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.wishy.browser.ui.Sym
import org.wishy.browser.ui.WishyApp

/**
 * Thin host: everything you see is Compose (see ui/), and everything the browser does lives in
 * [BrowserController]. This class only does what an Activity must: key events, result launchers,
 * system bars, and the first page load.
 */
class MainActivity : ComponentActivity(), ActivityBridge {

    private val remote by lazy { RemoteServer(this, ::remoteAction) }
    private var revision by androidx.compose.runtime.mutableIntStateOf(0)
    private fun checkedUrl(raw:String):String {
        require(raw.length in 1..4096 && !raw.contains('\\'))
        val uri = java.net.URI(raw)
        require(uri.scheme in listOf("http","https") && uri.host!=null && uri.rawUserInfo==null && StreamySite.canSave(raw))
        return raw
    }
    private fun remoteAction(q:JSONObject):JSONObject {
        val action=q.getString("action")
        fun fail(message:String)=JSONObject().put("error",message)
        if(remote.busy && action!="list") return fail("Finish editing or close the Remote panel on TV first")
        fun vacant() = generateSequence(0){it+1}.first { tabs[it]==null && directory.site(it)==null }
        fun existing():SavedSite {
            val site=directory.site(q.getInt("id")) ?: error("Missing site")
            require(site.url==q.getString("original"))
            return site
        }
        fun free(id:Int) {
            if(tabs[id]!=null && active.value==id && !libraryOpen) library()
            invalidateSite(id)
        }
        when(action) {
            "list" -> Unit
            "add","edit" -> {
                val url=checkedUrl(q.getString("url"))
                val old=if(action=="edit") existing() else null
                if(directory.sites().any { it.url==url && it.id!=old?.id }) return fail("Already saved")
                val id=old?.id ?: vacant()
                if(old!=null && old.url!=url) free(id)
                directory.save(id,q.optString("name").take(40),url)
                if(old?.url!=url) directory.configure(id,historyDefault(url))
                revision++
            }
            "restore" -> {
                val data=q.getJSONArray("sites")
                require(data.length() in 1..200)
                val rows=List(data.length()) { i ->
                    val row=data.getJSONObject(i)
                    checkedUrl(row.getString("url"))
                    row
                }
                val seen=directory.sites().map { it.url }.toMutableSet()
                for(row in rows) {
                    val url=row.getString("url")
                    if(!seen.add(url)) continue
                    val id=vacant()
                    directory.save(id,row.optString("name").take(40),url)
                    directory.configure(id,row.optBoolean("history",historyDefault(url)))
                }
                revision++
            }
            "remove" -> {
                val site=existing()
                free(site.id)
                directory.remove(site.id)
                revision++
            }
            "open" -> {
                val url=checkedUrl(q.getString("url"))
                val sites=directory.sites()
                val match=sites.find { it.url==url } ?: sites.find { StreamySite.sameOrigin(it.url,url) }
                if(!libraryOpen) library()
                val id=match?.id ?: Int.MAX_VALUE
                if(match==null) invalidateSite(id)
                select(id,url)
            }
            "home" -> library()
            "toggle","rewind","forward" -> {
                if(libraryOpen || !controller.remoteMedia(action)) return fail("Open a video on the TV first")
            }
            else -> return fail("Unsupported action")
        }
        val rows=JSONArray()
        directory.sites().forEach { site ->
            rows.put(JSONObject().put("id",site.id).put("name",site.name).put("url",site.url)
                .put("history",directory.remembers(site.id,site.url)))
        }
        return JSONObject().put("sites",rows)
    }

    private val directory by lazy { SiteDirectory(this) }
    private var libraryOpen by androidx.compose.runtime.mutableStateOf(true)
    private var started = false

    override fun library() {
        if (libraryOpen) return
        controller.leavePlayer()
        controller.closeAll()
        controller.onPause()
        libraryOpen = true
    }

    private fun invalidateSite(id: Int) {
        tabs.remove(id)?.onDestroy(evicted = true)
        active.value = tabs.currentId()
    }

    private val tabs = WebsiteManager<BrowserController>()
    private val active = androidx.compose.runtime.mutableStateOf(0)
    private val controller: BrowserController get() = checkNotNull(tabs[active.value])

    private fun previous(): Int {
        val cached = tabs.alternate()
        return if (cached != active.value && tabs[cached] != null) cached
        else directory.sites().firstOrNull { it.id != active.value }?.id ?: -1
    }

    private fun select(slot: Int, target: String? = null) {
        if (slot < 0) { library(); return }
        val old = tabs[active.value]
        if (!libraryOpen && old != null && old.slot != slot) {
            old.leavePlayer()
            old.closeAll()
            old.onPause()
        }
        val existing = tabs[slot]
        val next = tabs.select(slot, {
            BrowserController(this, this, slot, !started, { previous() }) {
                select(previous())
            }
        }, { it.onDestroy(evicted = true) })
        started = true
        active.value = slot
        if(slot!=Int.MAX_VALUE) directory.touch(slot)
        if (target != null) next.loadUri(target)
        else if (existing == null) next.loadUri(next.launchTarget())
        if (libraryOpen || old !== next) next.onResume()
        libraryOpen = false
    }

    private fun slotFor(i: Intent): Int = i.getIntExtra("slot", 1).coerceAtLeast(1) - 1

    private var filesCallback: ((Array<Uri>?) -> Unit)? = null
    private val filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val cb = filesCallback
        filesCallback = null
        val data = result.data
        val uris: Array<Uri>? = when {
            result.resultCode != RESULT_OK -> null
            data?.clipData != null -> data.clipData!!.let { clip -> Array(clip.itemCount) { i -> clip.getItemAt(i).uri } }
            data?.data != null -> arrayOf(data.data!!)
            else -> null
        }
        cb?.invoke(uris)
    }

    private var permissionCallback: ((Boolean) -> Unit)? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val cb = permissionCallback
        permissionCallback = null
        cb?.invoke(grants.values.all { it })
    }

    override fun pickFiles(intent: Intent, onResult: (Array<Uri>?) -> Unit) {
        filesCallback = onResult
        filePicker.launch(intent)
    }

    override fun requestPermissions(perms: Array<String>, onResult: (Boolean) -> Unit) {
        permissionCallback = onResult
        permissionLauncher.launch(perms)
    }

    override fun finishApp() = finish()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val incoming = viewIntentUrl(intent)
        if (incoming != null) select(slotFor(intent), incoming)
        else directory.startSite()?.let { select(it) }
        if (!libraryOpen) ExitReport.take()?.let { controller.notify(NoteKind.WARNING, "Last session ended unexpectedly", it, Sym.Refresh, 12_000L) }
        // Android tells the app when memory is short; the controller drops its page previews.
        addOnTrimMemoryListener { level -> tabs.each { it.onTrimMemory(level) } }

        setContent {
            if (libraryOpen) {
                androidx.compose.runtime.key(revision) {
                SiteLibrary(remote, directory, { tabs[it] != null }, { select(it) }, ::invalidateSite,
                    { saved ->
                        select(saved.slot)
                        controller.resumeWatch(saved)
                    }, {
                        tabs.each { it.refreshHistory() }
                    }) {
                    finish()
                }
                }
                return@setContent
            }
            val view = LocalView.current
            LaunchedEffect(controller.isFullScreen, controller.hideBar) {
                val bars = WindowCompat.getInsetsController(window, view)
                if (controller.isFullScreen || controller.hideBar) {
                    bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    bars.hide(WindowInsetsCompat.Type.systemBars())
                } else bars.show(WindowInsetsCompat.Type.systemBars())
            }
            androidx.compose.runtime.key(active.value) { WishyApp(controller) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewIntentUrl(intent)?.let { select(slotFor(intent), it) }
    }

    private fun viewIntentUrl(intent: Intent?): String? =
        intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data?.toString()

    private var trackingBack = false
    private var shortBack: BrowserController? = null
    private val homeShortcut = Runnable {
        val source = shortBack
        shortBack = null
        if (source != null && !libraryOpen && source === tabs[active.value]) library()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val page = if (libraryOpen) null else tabs[active.value]
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && page != null) {
                trackingBack = true
                window.decorView.removeCallbacks(homeShortcut)
                // Back during a seek only cancels the seek.
                shortBack = if (page.handleKey(event)) null else page
                if (shortBack != null) window.decorView.postDelayed(homeShortcut, 700L)
                return true
            }
            if (trackingBack) {
                if (event.action == KeyEvent.ACTION_UP) {
                    window.decorView.removeCallbacks(homeShortcut)
                    trackingBack = false
                    val source = shortBack
                    shortBack = null
                    if (!event.isCanceled && source != null && source === page) source.handleBack()
                }
                return true
            }
        }
        return page?.handleKey(event) == true || super.dispatchKeyEvent(event)
    }

    override fun onPause() {
        window.decorView.removeCallbacks(homeShortcut)
        remote.stop()
        trackingBack = false
        shortBack = null
        if (!libraryOpen && tabs[active.value] != null) controller.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        remote.start()
        if (!libraryOpen && tabs[active.value] != null) controller.onResume()
    }

    override fun onDestroy() {
        remote.dispose()
        tabs.each { it.onDestroy() }
        super.onDestroy()
    }
}
