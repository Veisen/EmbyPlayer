package cz.embyplayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cz.embyplayer.i18n.LocalAppStrings

data class QrMatrix(
    val size: Int,
    val bits: BooleanArray
) {
    fun get(x: Int, y: Int): Boolean = bits[y * size + x]
}

expect fun encodeQrMatrix(content: String): QrMatrix?

@Composable
fun QrCodeImage(
    content: String,
    size: Dp = 220.dp,
    modifier: Modifier = Modifier
) {
    val matrix = remember(content) { encodeQrMatrix(content) }
    Box(
        modifier = modifier
            .background(Color.White, RoundedCornerShape(12.dp))
            .padding(14.dp)
            .size(size),
        contentAlignment = Alignment.Center
    ) {
        if (matrix == null) {
            Text(LocalAppStrings.current.common.qrError, color = Color.Black)
        } else {
            Canvas(modifier = Modifier.size(size)) {
                val cellW = this.size.width / matrix.size
                val cellH = this.size.height / matrix.size
                for (y in 0 until matrix.size) {
                    for (x in 0 until matrix.size) {
                        if (matrix.get(x, y)) {
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(x * cellW, y * cellH),
                                size = Size(cellW + 0.5f, cellH + 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }
}
