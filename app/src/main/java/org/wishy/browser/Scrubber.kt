package org.wishy.browser

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.*
import org.json.JSONArray
import java.util.Locale

internal class Scrubber(private val host: Activity, private val browser: () -> WebView?) {
    private val handler = Handler(Looper.getMainLooper())
    private var key = 0
    private var direction = 1
    private var down = 0L
    private var frozen = false
    private var panel: LinearLayout? = null
    private lateinit var label: TextView
    private lateinit var bar: ProgressBar
    private var range: List<Double>? = null
    private var generation = 0

    private fun send(arg: String) {
        browser()?.evaluateJavascript("window.__streamySeek && window.__streamySeek($arg)", null)
    }

    fun start(event: KeyEvent, sign: Int) {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0 || key != 0) return
        direction = sign
        key = event.keyCode
        down = event.downTime
        handler.postAtTime(begin, down + 500)
    }

    fun intercept(event: KeyEvent): Boolean {
        if (key == 0) return false
        if (event.keyCode != key) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                cancel(true)
                return event.keyCode == KeyEvent.KEYCODE_BACK
            }
            return false
        }
        if (event.action == KeyEvent.ACTION_UP) {
            val ms = (event.eventTime - down).coerceAtLeast(0L)
            if (event.isCanceled) cancel(true)
            else {
                if (ms < 500 && !frozen) send((direction * 10).toString())
                else {
                    if (!frozen) send("'freeze'")
                    send("{commit:" + (direction * ScrubClock.seconds(ms)) + "}")
                }
                reset()
            }
        }
        return true
    }

    fun cancel(resume: Boolean) {
        if (frozen) send(if (resume) "'cancel'" else "'discard'")
        reset()
    }

    private fun reset() {
        generation++
        handler.removeCallbacksAndMessages(null)
        panel?.let { (it.parent as? ViewGroup)?.removeView(it) }
        panel = null
        key = 0
        frozen = false
        range = null
    }

    private val begin = Runnable {
        frozen = true
        send("'freeze'")
        val pad = (16 * host.resources.displayMetrics.density).toInt()
        val box = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(0xE611192A.toInt())
        }
        label = TextView(host).apply { setTextColor(-1); textSize = 19f; gravity = Gravity.CENTER }
        bar = ProgressBar(host, null, android.R.attr.progressBarStyleHorizontal).apply { max = 10000 }
        box.addView(label)
        box.addView(bar)
        panel = box
        host.addContentView(box, FrameLayout.LayoutParams(
            (host.window.decorView.width * 0.72).toInt(), -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply { bottomMargin = pad * 3 })
        readRange(generation)
        tick.run()
    }

    private fun readRange(id: Int) {
        browser()?.evaluateJavascript("window.__streamyRange && window.__streamyRange()", { json ->
            if (id != generation) return@evaluateJavascript
            range = runCatching {
                val arr = JSONArray(json)
                List(3) { arr.getDouble(it) }.takeIf { it.all(Double::isFinite) && it[2] > it[0] }
            }.getOrNull()
            if (range == null && SystemClock.uptimeMillis() - down < 2000)
                handler.postDelayed({ readRange(id) }, 100)
        })
    }

    private fun stamp(value: Double): String {
        val t = value.toLong().coerceAtLeast(0L)
        return String.format(Locale.US, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60)
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!frozen) return
            val ms = SystemClock.uptimeMillis() - down
            val r = range
            val speed = (if (direction > 0) "▶▶ " else "◀◀ ") + ScrubClock.speed(ms) + "×"
            if (r != null) {
                val target = (r[1] + direction * ScrubClock.seconds(ms)).coerceIn(r[0], r[2])
                bar.progress = ((target - r[0]) / (r[2] - r[0]) * bar.max).toInt()
                label.text = speed + "     " + stamp(target) + "  /  " + stamp(r[2])
            } else label.text = if (ms < 2000) speed else "Seek range unavailable"
            handler.postDelayed(this, 50)
        }
    }
}
