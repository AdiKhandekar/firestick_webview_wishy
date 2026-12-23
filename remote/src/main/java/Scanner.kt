package com.adikhandekar.streamy.remote

import android.app.AlertDialog
import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import java.util.concurrent.Executors

internal fun scanDialog(host:ComponentActivity, onCode:(String)->Unit):AlertDialog {
    val view=PreviewView(host).apply { implementationMode=PreviewView.ImplementationMode.COMPATIBLE }
    val hint=TextView(host).apply { text="Opening camera…"; setPadding(36,24,36,24) }
    val panel=LinearLayout(host).apply {
        orientation=LinearLayout.VERTICAL
        addView(hint)
        addView(view,-1,(host.resources.displayMetrics.heightPixels*.48).toInt())
    }
    val dialog=AlertDialog.Builder(host).setTitle("Scan TV code").setView(panel)
        .setNegativeButton("Cancel",null).show()
    val analysisThread=Executors.newSingleThreadExecutor()
    val main=ContextCompat.getMainExecutor(host)
    var provider:ProcessCameraProvider?=null
    val preview=Preview.Builder().build()
    val analysis=ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
    dialog.setOnDismissListener {
        provider?.unbind(preview,analysis)
        analysisThread.shutdown()
    }
    fun failed() { hint.text="Camera unavailable. Close this window and choose Use photo." }
    runCatching {
        val future=ProcessCameraProvider.getInstance(host)
        future.addListener({
            if(dialog.isShowing && !host.isDestroyed) runCatching {
                val cameraProvider=future.get()
                provider=cameraProvider
                preview.setSurfaceProvider(view.surfaceProvider)
                analysis.setAnalyzer(analysisThread) { image ->
                    try {
                        val plane=image.planes[0]
                        val buffer=plane.buffer
                        val data=ByteArray(buffer.remaining())
                        buffer.get(data)
                        val code=decodeCode(PlanarYUVLuminanceSource(data,plane.rowStride,image.height,
                            0,0,image.width,image.height,false))
                        if(code!=null) main.execute {
                            if(dialog.isShowing && !host.isDestroyed) {
                                dialog.dismiss()
                                onCode(code)
                            }
                        }
                    } catch (_:Exception) {
                        main.execute { if(dialog.isShowing) failed() }
                    } finally { image.close() }
                }
                val camera=cameraProvider.bindToLifecycle(host,CameraSelector.DEFAULT_BACK_CAMERA,preview,analysis)
                hint.text="Center the QR code on your TV in the preview."
                camera.cameraInfo.cameraState.observe(host) { if(dialog.isShowing && it.error!=null) failed() }
                dialog.setOnDismissListener {
                    camera.cameraInfo.cameraState.removeObservers(host)
                    cameraProvider.unbind(preview,analysis)
                    analysisThread.shutdown()
                }
            }.onFailure { failed() }
        },main)
    }.onFailure { failed() }
    return dialog
}

internal fun readPhoto(resolver:ContentResolver,uri:Uri):String? {
    require(uri.scheme=="content")
    val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,opts) }
    require(opts.outWidth>0 && opts.outHeight>0)
    while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize.coerceAtLeast(1)>2000)
        opts.inSampleSize=opts.inSampleSize.coerceAtLeast(1)*2
    opts.inJustDecodeBounds=false
    val bitmap=resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,opts) } ?: return null
    try {
        val pixels=IntArray(bitmap.width*bitmap.height)
        bitmap.getPixels(pixels,0,bitmap.width,0,0,bitmap.width,bitmap.height)
        return decodeCode(RGBLuminanceSource(bitmap.width,bitmap.height,pixels))
    } finally { bitmap.recycle() }
}
