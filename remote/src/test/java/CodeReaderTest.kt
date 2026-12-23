package com.adikhandekar.streamy.remote

import com.google.zxing.*
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.*
import org.junit.Test

class CodeReaderTest {
    @Test fun tvCode() {
        val ticket="streamy5|192.168.1.2|"+"a".repeat(43)+"|"+"b".repeat(43)
        for (value in listOf(ticket,"https://example.org")) {
            val m=QRCodeWriter().encode(value, BarcodeFormat.QR_CODE,440,440)
            val pixels=IntArray(440*440){ if(m[it%440,it/440]) 0xff000000.toInt() else -1 }
            val expected=if(value==ticket) ticket else null
            assertEquals(expected,decodeCode(RGBLuminanceSource(440,440,pixels)))
            val bytes=ByteArray(464*440){ i -> if(i%464<440 && m[i/464,439-i%464]) 0 else -1 }
            assertEquals(expected,decodeCode(PlanarYUVLuminanceSource(bytes,464,440,0,0,440,440,false)))
        }
    }
}
