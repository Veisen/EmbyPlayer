package cz.embyplayer.ui

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

actual fun encodeQrMatrix(content: String): QrMatrix? = runCatching {
    if (content.isBlank()) return null
    val hints = mapOf(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 1
    )
    val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
    val w = bitMatrix.width
    val h = bitMatrix.height
    val bits = BooleanArray(w * h)
    for (y in 0 until h) {
        for (x in 0 until w) {
            bits[y * w + x] = bitMatrix.get(x, y)
        }
    }
    QrMatrix(size = w, bits = bits)
}.getOrNull()
