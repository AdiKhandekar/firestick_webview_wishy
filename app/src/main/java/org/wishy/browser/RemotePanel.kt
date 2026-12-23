package org.wishy.browser

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay

@Composable internal fun RemotePanel(server:RemoteServer, close:()->Unit) {
    val ticket = server.ticket.value
    val ready = server.status.value.startsWith("Ready")
    DisposableEffect(Unit) { onDispose { server.cancel() } }
    LaunchedEffect(ticket) {
        if(ticket.isNotEmpty()) {
            delay(120000)
            server.cancel()
        }
    }
    AlertDialog(onDismissRequest=close,
        title={Text("Streamy Remote")},
        text={
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Text(server.status.value)
                if(ticket.isNotEmpty()) {
                    Text("Scan in Streamy Remote within 2 minutes. Pairing replaces any previous phone.")
                    val image=remember(ticket) {
                        val m=QRCodeWriter().encode(ticket, BarcodeFormat.QR_CODE, 440,440)
                        val pixels=IntArray(440*440){ if(m[it%440,it/440]) 0xff000000.toInt() else -1 }
                        Bitmap.createBitmap(pixels,440,440,Bitmap.Config.ARGB_8888).asImageBitmap()
                    }
                    Image(image,"Pair this TV",Modifier.size(204.dp))
                } else Text(if(server.paired.value) "Phone paired. Keep Streamy open to receive commands."
                    else "Connect a phone on the same Wi-Fi network.")
            }
        },
        confirmButton={TextButton(onClick=close){Text("Done")}},
        dismissButton={Row {
            if(server.paired.value) TextButton(onClick={server.revoke()}){Text("Disconnect")}
            if(ready && ticket.isEmpty()) TextButton(onClick={server.invite()}){Text("Pair phone")}
        }})
}
