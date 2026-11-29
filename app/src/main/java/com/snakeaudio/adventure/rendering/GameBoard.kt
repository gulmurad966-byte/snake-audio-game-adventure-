package com.snakeaudio.adventure.rendering

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.snakeaudio.adventure.ui.UiState

/** Retro LCD-style board. Draws only from [UiState], so it always matches the real game state. */
@Composable
fun GameBoard(ui: UiState, modifier: Modifier = Modifier) {
    val bg = MaterialTheme.colorScheme.surface
    val fg = MaterialTheme.colorScheme.onSurface
    Canvas(modifier = modifier.aspectRatio(ui.width.toFloat() / ui.height.toFloat())) {
        val cell = size.width / ui.width
        drawRect(bg)
        // faint grid
        for (x in 1 until ui.width) {
            drawLine(fg.copy(alpha = 0.08f), Offset(x * cell, 0f), Offset(x * cell, size.height), 1f)
        }
        for (y in 1 until ui.height) {
            drawLine(fg.copy(alpha = 0.08f), Offset(0f, y * cell), Offset(size.width, y * cell), 1f)
        }
        val inset = cell * 0.08f
        val side = cell - 2 * inset
        ui.snake.forEachIndexed { i, p ->
            val tl = Offset(p.x * cell + inset, p.y * cell + inset)
            drawRect(fg, topLeft = tl, size = Size(side, side))
            if (i == 0) { // head: a light "eye" so the head is distinguishable
                val e = side * 0.28f
                drawRect(bg, topLeft = Offset(tl.x + side * 0.36f, tl.y + side * 0.36f), size = Size(e, e))
            }
        }
        ui.food?.let { f ->
            val cx = f.x * cell + cell / 2
            val cy = f.y * cell + cell / 2
            val r = cell * 0.4f
            val path = Path().apply {
                moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close()
            }
            drawPath(path, fg)
        }
        drawRect(fg, style = Stroke(width = 4f))
    }
}
