package com.example.medtracker.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Мягкая цветная подсветка вокруг карточки, чуть смещённая вниз —
 * как свет, который карточка отбрасывает на пол. Рисуется слоями, работает на любых версиях Android.
 */
fun Modifier.glow(
    color: Color,
    cornerRadius: Dp = 16.dp,
    radius: Dp = 7.dp,
    yOffset: Dp = 2.dp,
    layerAlpha: Float = 0.04f,
    steps: Int = 10,
): Modifier = drawBehind {
    val r = radius.toPx()
    val dy = yOffset.toPx()
    val cr = cornerRadius.toPx()
    for (i in 1..steps) {
        val grow = r * i / steps
        drawRoundRect(
            color = color.copy(alpha = layerAlpha),
            topLeft = Offset(-grow, -grow + dy),
            size = Size(size.width + 2 * grow, size.height + 2 * grow),
            cornerRadius = CornerRadius(cr + grow),
        )
    }
}
