package ua.syt0r.kanji.presentation.common.ui.kanji

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

actual fun DrawScope.drawKanjiStroke(
    path: Path,
    color: Color,
    width: Float,
    drawProgress: Float?
) {
    val scale = size.maxDimension / KanjiSize
    withTransform({ scale(scale, scale, pivot = Offset.Zero) }) {
        val effect = drawProgress?.let { progress ->
            val length = PathMeasure().apply { setPath(path, false) }.length
            PathEffect.dashPathEffect(floatArrayOf(length * progress, Float.MAX_VALUE))
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = width,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = effect
            )
        )
    }
}
