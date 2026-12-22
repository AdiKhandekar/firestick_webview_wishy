package org.wishy.browser

import android.content.Intent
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

    private val tabs = WebsiteManager<BrowserController>()
    private val active = androidx.compose.runtime.mutableStateOf(0)
    private val controller: BrowserController get() = checkNotNull(tabs[active.value])

    private fun select(slot: Int, target: String? = null) {
        val old = tabs[active.value]
        if (old != null && old.slot != slot) {
            old.leavePlayer()
            old.closeAll()
            old.onPause()
        }
        val existing = tabs[slot]
        val next = tabs.select(slot, {
            BrowserController(this, this, slot, old == null, { tabs.alternate() }) {
                select(tabs.alternate())
            }
        }, { it.onDestroy(evicted = true) })
        active.value = slot
        if (target != null) next.loadUri(target)
        else if (existing == null) next.loadUri(next.launchTarget())
        if (old != null && old !== next) next.onResume()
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
        select(slotFor(intent), viewIntentUrl(intent))
        ExitReport.take()?.let { controller.notify(NoteKind.WARNING, "Last session ended unexpectedly", it, Sym.Refresh, 12_000L) }
        // Android tells the app when memory is short; the controller drops its page previews.
        addOnTrimMemoryListener { level -> tabs.each { it.onTrimMemory(level) } }

        setContent {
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

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        (tabs[active.value] != null && controller.handleKey(event)) || super.dispatchKeyEvent(event)

    override fun onPause() {
        if (tabs[active.value] != null) controller.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (tabs[active.value] != null) controller.onResume()
    }

    override fun onDestroy() {
        tabs.each { it.onDestroy() }
        super.onDestroy()
    }
}
