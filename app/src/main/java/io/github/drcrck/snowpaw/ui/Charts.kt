package io.github.drcrck.snowpaw.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Grafico a linea semplice: [xs] crescenti, [ys] i valori. Area sfumata sotto la linea,
 * etichette di minimo e massimo a destra del titolo.
 */
@Composable
fun LineChart(
    title: String,
    xs: List<Double>,
    ys: List<Double>,
    color: Color,
    format: (Double) -> String,
    modifier: Modifier = Modifier,
) {
    if (xs.size < 2 || ys.size != xs.size) return
    val minY = ys.min()
    val maxY = ys.max()
    Column(modifier) {
        Row {
            Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(
                "${format(minY)} – ${format(maxY)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            val x0 = xs.first()
            val spanX = (xs.last() - x0).takeIf { it > 0 } ?: 1.0
            val spanY = (maxY - minY).takeIf { it > 0 } ?: 1.0
            fun px(i: Int) = ((xs[i] - x0) / spanX * size.width).toFloat()
            fun py(i: Int) = (size.height - (ys[i] - minY) / spanY * size.height * 0.9 - size.height * 0.05).toFloat()
            val line = Path().apply {
                moveTo(px(0), py(0))
                for (i in 1 until xs.size) lineTo(px(i), py(i))
            }
            val area = Path().apply {
                addPath(line)
                lineTo(px(xs.lastIndex), size.height)
                lineTo(px(0), size.height)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), color.copy(alpha = 0.02f))))
            drawPath(line, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawLine(color.copy(alpha = 0.2f), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        }
    }
}

/** Riduce una serie a circa [max] punti, per non disegnare decine di migliaia di segmenti. */
fun <T> List<T>.thin(max: Int = 400): List<T> =
    if (size <= max) this else (0 until max).map { this[(it.toLong() * (size - 1) / (max - 1)).toInt()] }
