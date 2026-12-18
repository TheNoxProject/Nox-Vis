package com.noxproject.noxdiet.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noxproject.noxdiet.ui.theme.NoxColors
import java.util.Locale

/** Weight readings as dots with a 7 day and a 30 day moving average line. */
@Composable
fun WeightChart(points: List<TrendPoint>, ma7: List<TrendPoint>, ma30: List<TrendPoint>, modifier: Modifier = Modifier) {
    if (points.size < 2) {
        Text(
            "Log your weight on a few different days to see a trend.",
            color = NoxColors.TextSecondary, fontSize = 13.sp, modifier = modifier
        )
        return
    }
    val minKg = points.minOf { it.kg } - 0.5f
    val maxKg = points.maxOf { it.kg } + 0.5f
    val first = points.first().date
    val spanDays = HistoryMath.daysBetween(first, points.last().date).coerceAtLeast(1)
    val summary = "Weight chart. Latest ${String.format(Locale.US, "%.1f", points.last().kg)} kilograms, " +
        "7 day average ${String.format(Locale.US, "%.1f", ma7.last().kg)}, 30 day average ${String.format(Locale.US, "%.1f", ma30.last().kg)}."

    Column(modifier = modifier.semantics { contentDescription = summary }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${String.format(Locale.US, "%.1f", maxKg)} kg", color = NoxColors.TextSecondary, fontSize = 11.sp)
            Text("${String.format(Locale.US, "%.1f", minKg)} kg", color = NoxColors.TextSecondary, fontSize = 11.sp)
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
            fun x(p: TrendPoint) = size.width * HistoryMath.daysBetween(first, p.date) / spanDays
            fun y(kg: Float) = size.height * (1f - (kg - minKg) / (maxKg - minKg))
            drawLine(NoxColors.Border, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
            points.forEach { p ->
                drawCircle(NoxColors.TextSecondary.copy(alpha = 0.6f), radius = 3.dp.toPx(), center = Offset(x(p), y(p.kg)))
            }
            drawSeries(ma30, NoxColors.Energy, ::x, ::y)
            drawSeries(ma7, NoxColors.Carbs, ::x, ::y)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("7 day average", color = NoxColors.Carbs, fontSize = 11.sp)
            Text("30 day average", color = NoxColors.Energy, fontSize = 11.sp)
        }
    }
}

private fun DrawScope.drawSeries(
    series: List<TrendPoint>, color: Color, x: (TrendPoint) -> Float, y: (Float) -> Float
) {
    if (series.size < 2) return
    val path = Path()
    series.forEachIndexed { i, p ->
        if (i == 0) path.moveTo(x(p), y(p.kg)) else path.lineTo(x(p), y(p.kg))
    }
    drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
}
