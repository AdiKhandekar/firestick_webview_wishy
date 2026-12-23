package com.adikhandekar.streamy.remote

import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

internal fun decodeCode(source:LuminanceSource):String? {
    return try {
        QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)),
            mapOf(DecodeHintType.TRY_HARDER to true)).text.takeIf { it.startsWith("streamy5|") }
    } catch (_: ReaderException) { null }
}
