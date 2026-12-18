package com.noxproject.noxdiet.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.noxproject.noxdiet.MainActivity
import com.noxproject.noxdiet.NoxDietApp
import com.noxproject.noxdiet.R
import com.noxproject.noxdiet.ui.common.Formatting
import com.noxproject.noxdiet.ui.theme.NoxPalette
import com.noxproject.noxdiet.ui.theme.NoxThemes
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/** What the widget shows: today's totals against today's targets. */
data class WidgetData(
    val kcal: Int, val targetKcal: Int,
    val protein: Int, val targetProtein: Int,
    val carbs: Int, val targetCarbs: Int,
    val fat: Int, val targetFat: Int
) {
    /** 0 to 1 for the progress bar. It stops at full even when the day is over target. */
    val progress: Float get() = if (targetKcal <= 0) 0f else (kcal.toFloat() / targetKcal).coerceIn(0f, 1f)
}

/**
 * The home screen widget: calories against target, a progress bar, macro numbers when it is
 * wide enough, and a mic button that opens the app straight into voice logging.
 */
class NoxVisWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(DpSize(180.dp, 110.dp), DpSize(260.dp, 110.dp))
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Read once up front. A database or settings problem shows zeros instead of crashing the widget.
        val container = (context.applicationContext as NoxDietApp).container
        val palette = runCatching { NoxThemes.byId(container.preferences.current().themeId) }.getOrDefault(NoxThemes.Midnight)
        val data = runCatching {
            val day = container.dietRepository.observeToday().first()
            WidgetData(
                kcal = day.totals.kcal.roundToInt(), targetKcal = day.dayLog.targetKcal,
                protein = day.totals.protein.roundToInt(), targetProtein = day.dayLog.targetProtein,
                carbs = day.totals.carbs.roundToInt(), targetCarbs = day.dayLog.targetCarbs,
                fat = day.totals.fat.roundToInt(), targetFat = day.dayLog.targetFat
            )
        }.getOrDefault(WidgetData(0, 0, 0, 0, 0, 0, 0, 0))

        provideContent { WidgetContent(context, palette, data) }
    }
}

class NoxVisWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NoxVisWidget()
}

private fun cp(color: Color) = ColorProvider(color)

@Composable
private fun WidgetContent(context: Context, p: NoxPalette, d: WidgetData) {
    val wide = LocalSize.current.width >= 240.dp
    val voice = actionStartActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse("noxdiet://log?mode=voice")).setPackage(context.packageName)
    )

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(cp(p.background))
            .cornerRadius(20.dp)
            .clickable(actionStartActivity(Intent(context, MainActivity::class.java)))
            .padding(14.dp)
    ) {
        Column(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text("Today", style = TextStyle(color = cp(p.textSecondary), fontSize = 12.sp))
                    Text(
                        text = "${Formatting.kcal(d.kcal)} / ${Formatting.kcal(d.targetKcal)} kcal",
                        style = TextStyle(color = cp(p.energy), fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    )
                }
                Box(
                    modifier = GlanceModifier
                        .size(42.dp)
                        .background(cp(p.surfaceRaised))
                        .cornerRadius(21.dp)
                        .clickable(voice),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_mic),
                        contentDescription = "Log by voice",
                        colorFilter = ColorFilter.tint(cp(p.energy)),
                        modifier = GlanceModifier.size(22.dp)
                    )
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            LinearProgressIndicator(
                progress = d.progress,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                color = cp(p.energy),
                backgroundColor = cp(p.border)
            )
            if (wide) {
                Spacer(GlanceModifier.height(10.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Macro("Protein", d.protein, d.targetProtein, p.protein, p.textPrimary, GlanceModifier.defaultWeight())
                    Macro("Carbs", d.carbs, d.targetCarbs, p.carbs, p.textPrimary, GlanceModifier.defaultWeight())
                    Macro("Fat", d.fat, d.targetFat, p.fat, p.textPrimary, GlanceModifier.defaultWeight())
                }
            }
        }
    }
}

@Composable
private fun Macro(label: String, value: Int, target: Int, color: Color, text: Color, modifier: GlanceModifier) {
    Column(modifier = modifier) {
        Text(label, style = TextStyle(color = cp(color), fontSize = 11.sp))
        Text("$value / $target g", style = TextStyle(color = cp(text), fontSize = 12.sp))
    }
}
