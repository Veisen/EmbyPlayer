package cz.embyplayer.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.dp

object EstuaryColors {
    val Background = Color(0xFF04121F)
    val BackdropTintTop = Color(0xD9031526)
    val BackdropTintMid = Color(0xB3073052)
    val BackdropTintBottom = Color(0xEB030E1A)
    val SidebarBackground = Color(0xC8051626)
    val ListPanelBackground = Color(0xB8051A2E)
    val Surface = Color(0xD90A1F33)
    val SurfaceGlass = Color(0xC8081E34)
    val SurfaceSolid = Color(0xFF0A1F33)
    val SurfaceElevated = Color(0xFF102C46)
    val CardBackgroundTop = Color(0xFF0E2942)
    val CardBackgroundBottom = Color(0xFF061626)
    val Accent = Color(0xFF12B5E5)
    val AccentBright = Color(0xFF28C9F7)
    val AccentGradientStart = Color(0xFF1CC5F2)
    val AccentGradientEnd = Color(0xFF0B85C4)
    val BannerBlue = Color(0xFF1942C9)
    val BannerGradientStart = Color(0xFF1D4FD6)
    val BannerGradientEnd = Color(0xFF0F88C7)
    val Gold = Color(0xFFFFC107)
    val Success = Color(0xFF4CAF50)
    val Warning = Color(0xFFFF9800)
    val Error = Color(0xFFEF5350)
    val TextPrimary = Color(0xFFF5F8FC)
    val TextSecondary = Color(0xFFB4C6D8)
    val BorderSubtle = Color(0x3D4692C9)
    val SurfaceTopHighlight = Color(0x38FFFFFF)
    val SoftWhiteBorder = Color(0x28FFFFFF)
}

object EstuaryShapes {
    val Badge = RoundedCornerShape(6.dp)
    val RowItem = RoundedCornerShape(8.dp)
    val Button = RoundedCornerShape(10.dp)
    val Card = RoundedCornerShape(10.dp)
    val Poster = RoundedCornerShape(12.dp)
    val Panel = RoundedCornerShape(14.dp)
    val Dialog = RoundedCornerShape(18.dp)
    val Chip = RoundedCornerShape(50)
}

private val EstuaryDarkScheme = darkColorScheme(
    primary = EstuaryColors.Accent,
    onPrimary = Color.White,
    secondary = EstuaryColors.AccentBright,
    background = EstuaryColors.Background,
    surface = EstuaryColors.SurfaceSolid,
    surfaceVariant = EstuaryColors.SurfaceElevated,
    onBackground = EstuaryColors.TextPrimary,
    onSurface = EstuaryColors.TextPrimary,
    onSurfaceVariant = EstuaryColors.TextSecondary,
    error = EstuaryColors.Error
)

@Composable
fun EstuaryTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EstuaryDarkScheme,
        content = content
    )
}

private class EstuaryFocusBorderNode(
    var shape: Shape,
    var scaleOnFocus: Float,
    var onFocused: (() -> Unit)?
) : Modifier.Node(), FocusEventModifierNode, DrawModifierNode {
    private var hasFocus = false

    override fun onFocusEvent(focusState: FocusState) {
        val nowFocused = focusState.isFocused || focusState.hasFocus
        if (hasFocus != nowFocused) {
            hasFocus = nowFocused
            invalidateDraw()
            if (nowFocused) {
                onFocused?.invoke()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val s = if (hasFocus && scaleOnFocus != 1f) scaleOnFocus else 1f
        if (s != 1f) {
            scale(scaleX = s, scaleY = s) {
                this@draw.drawContent()
                this@draw.drawBorderOutline()
            }
        } else {
            drawContent()
            drawBorderOutline()
        }
    }

    private fun ContentDrawScope.drawBorderOutline() {
        val outline = shape.createOutline(size, layoutDirection, this)
        if (hasFocus) {
            drawOutline(
                outline = outline,
                color = EstuaryColors.AccentBright.copy(alpha = 0.28f),
                style = Stroke(width = 5.dp.toPx())
            )
        }
        val strokeWidthPx = (if (hasFocus) 2.2.dp else 1.dp).toPx()
        val color = if (hasFocus) EstuaryColors.AccentBright else EstuaryColors.BorderSubtle
        drawOutline(
            outline = outline,
            color = color,
            style = Stroke(width = strokeWidthPx)
        )
    }
}

private class EstuaryFocusBorderElement(
    private val shape: Shape,
    private val scaleOnFocus: Float,
    private val onFocused: (() -> Unit)?
) : ModifierNodeElement<EstuaryFocusBorderNode>() {
    override fun create(): EstuaryFocusBorderNode = EstuaryFocusBorderNode(shape, scaleOnFocus, onFocused)

    override fun update(node: EstuaryFocusBorderNode) {
        val shapeChanged = node.shape != shape
        node.shape = shape
        node.scaleOnFocus = scaleOnFocus
        node.onFocused = onFocused
        if (shapeChanged) {
            node.invalidateDraw()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "estuaryFocusBorder"
        properties["shape"] = shape
        properties["scaleOnFocus"] = scaleOnFocus
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EstuaryFocusBorderElement) return false
        return shape == other.shape && scaleOnFocus == other.scaleOnFocus
    }

    override fun hashCode(): Int = 31 * shape.hashCode() + scaleOnFocus.hashCode()
}

fun Modifier.estuaryFocusBorder(
    shape: Shape = EstuaryShapes.Button,
    scaleOnFocus: Float = 1.025f,
    addFocusable: Boolean = false,
    onFocused: (() -> Unit)? = null
): Modifier {
    val base = this.then(EstuaryFocusBorderElement(shape, scaleOnFocus, onFocused))
    return if (addFocusable) base.focusable() else base
}

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val minStr = minutes.toString().padStart(if (hours > 0) 2 else 1, '0')
    val secStr = seconds.toString().padStart(2, '0')
    return if (hours > 0) "$hours:$minStr:$secStr" else "$minStr:$secStr"
}

fun formatKodiFlagDurationMs(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    val hStr = hours.toString().padStart(2, '0')
    val mStr = minutes.toString().padStart(2, '0')
    val sStr = seconds.toString().padStart(2, '0')
    return if (hours > 0) "$hStr:$mStr:$sStr" else "$mStr:$sStr"
}
