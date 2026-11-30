package com.example.blockingsubtitles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp

internal enum class GuideStep { PERMISSION, TAP, DRAG, CLOSE }

private val diagramInk = Color(0xff2b3051)
private val accent = Color(0xff6b53b1)
private val soft = Color(0xffd9cdf7)
private val paper = Color(0xfffffcf7)
private val mist = Color(0xffeee6f8)

@Composable
internal fun GuideIllustration(step: GuideStep) {
    Canvas(
        Modifier.fillMaxWidth().height(114.dp)
            .background(mist, RoundedCornerShape(14.dp))
    ) {
        val factor = minOf(size.width / 300f, size.height / 122f)
        val left = (size.width - 300f * factor) / 2
        val top = (size.height - 122f * factor) / 2
        withTransform({
            translate(left, top)
            scale(factor, factor, pivot = Offset.Zero)
        }) {
            when (step) {
                GuideStep.PERMISSION -> permissionDiagram()
                GuideStep.TAP -> tapDiagram()
                GuideStep.DRAG -> dragDiagram()
                GuideStep.CLOSE -> closeDiagram()
            }
        }
    }
}

private fun DrawScope.permissionDiagram() {
    panel(56f, 17f, 188f, 88f, 16f)
    line(diagramInk, 72f, 36f, 132f, 36f, 4f)
    line(soft, 72f, 47f, 108f, 47f, 4f)
    drawRoundRect(soft, Offset(71f, 60f), Size(158f, 29f), CornerRadius(10f))
    line(accent, 82f, 74f, 141f, 74f, 4f)
    drawRoundRect(accent, Offset(181f, 65f), Size(38f, 19f), CornerRadius(10f))
    drawCircle(paper, 7f, Offset(209f, 74.5f))
    line(accent, 253f, 53f, 259f, 59f, 3f)
    line(accent, 259f, 59f, 271f, 45f, 3f)
}

private fun DrawScope.tapDiagram() {
    video(56f, 17f, 188f, 88f)
    val middle = Offset(150f, 79f)
    drawCircle(accent.copy(alpha = 0.23f), 22f, middle)
    drawCircle(accent, 15f, middle, style = Stroke(2f))
    drawCircle(paper, 6f, middle)
    line(paper, 150f, 85f, 150f, 101f, 4f)
}

private fun DrawScope.dragDiagram() {
    video(49f, 17f, 202f, 88f)
    drawLine(
        accent, Offset(150f, 27f), Offset(150f, 96f), strokeWidth = 1.6f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)),
    )
    val border = Color(0xff523c9b)
    drawRoundRect(border, Offset(85f, 68f), Size(130f, 22f), CornerRadius(4f), style = Stroke(1.5f))
    listOf(85f, 215f).forEach { x ->
        listOf(68f, 90f).forEach { y ->
            drawCircle(border, 5.5f, Offset(x, y))
            drawCircle(paper, 3.5f, Offset(x, y))
        }
    }
    line(accent, 102f, 57f, 198f, 57f, 2f)
    line(accent, 102f, 57f, 109f, 52f, 2f)
    line(accent, 102f, 57f, 109f, 62f, 2f)
    line(accent, 198f, 57f, 191f, 52f, 2f)
    line(accent, 198f, 57f, 191f, 62f, 2f)
}

private fun DrawScope.closeDiagram() {
    video(23f, 25f, 109f, 73f)
    video(169f, 25f, 109f, 73f)
    drawRoundRect(diagramInk, Offset(102f, 53f), Size(21f, 21f), CornerRadius(6f))
    line(paper, 109f, 60f, 116f, 67f, 2f)
    line(paper, 116f, 60f, 109f, 67f, 2f)
    line(accent, 139f, 61f, 161f, 61f, 2.5f)
    line(accent, 161f, 61f, 154f, 55f, 2.5f)
    line(accent, 161f, 61f, 154f, 67f, 2.5f)
    drawRoundRect(paper, Offset(181f, 72f), Size(85f, 15f), CornerRadius(3f))
    line(diagramInk, 196f, 76f, 251f, 76f, 2f)
    line(diagramInk, 205f, 83f, 242f, 83f, 2f)
}

private fun DrawScope.video(x: Float, y: Float, w: Float, h: Float) {
    panel(x, y, w, h, 15f)
    val cx = x + w / 2
    val cy = y + h * 0.38f
    line(diagramInk, cx - 6, cy - 8, cx - 6, cy + 8, 2f)
    line(diagramInk, cx - 6, cy - 8, cx + 8, cy, 2f)
    line(diagramInk, cx + 8, cy, cx - 6, cy + 8, 2f)
    val stripTop = y + h * 0.65f
    drawRoundRect(soft, Offset(x + 12f, stripTop), Size(w - 24f, h * 0.23f), CornerRadius(5f))
    line(accent.copy(alpha = 0.45f), cx - w * 0.17f, stripTop + 7f, cx + w * 0.17f, stripTop + 7f, 2f)
    line(accent.copy(alpha = 0.45f), cx - w * 0.12f, stripTop + 12f, cx + w * 0.12f, stripTop + 12f, 2f)
}

private fun DrawScope.panel(x: Float, y: Float, w: Float, h: Float, radius: Float) {
    drawRoundRect(paper, Offset(x, y), Size(w, h), CornerRadius(radius))
    drawRoundRect(diagramInk, Offset(x, y), Size(w, h), CornerRadius(radius), style = Stroke(2f))
}

private fun DrawScope.line(color: Color, x: Float, y: Float, endX: Float, endY: Float, width: Float) {
    drawLine(color, Offset(x, y), Offset(endX, endY), strokeWidth = width, cap = StrokeCap.Round)
}
