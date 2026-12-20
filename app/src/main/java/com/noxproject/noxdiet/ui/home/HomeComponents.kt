package com.noxproject.noxdiet.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noxproject.noxdiet.data.db.Confidence
import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.data.db.effectiveCalories
import com.noxproject.noxdiet.data.db.effectiveCarbs
import com.noxproject.noxdiet.data.db.effectiveFat
import com.noxproject.noxdiet.data.db.effectiveProtein
import com.noxproject.noxdiet.data.prefs.HeroMetric
import com.noxproject.noxdiet.data.repo.DayState
import com.noxproject.noxdiet.ui.common.Formatting
import com.noxproject.noxdiet.ui.theme.NoxColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Digits of equal width so numbers do not jiggle while they count up. */
val Tnum = TextStyle(fontFeatureSettings = "tnum")

/** Small, wide-tracked, muted label used above numbers. */
@Composable
fun MicroLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(Locale.getDefault()), color = NoxColors.TextSecondary, fontSize = 10.sp, letterSpacing = 1.4.sp, modifier = modifier, maxLines = 1)
}

fun HapticFeedback.tick() = performHapticFeedback(HapticFeedbackType.TextHandleMove)

fun HeroMetric.color(): Color = when (this) {
    HeroMetric.CALORIES -> NoxColors.Energy
    HeroMetric.PROTEIN -> NoxColors.Protein
    HeroMetric.CARBS -> NoxColors.Carbs
    HeroMetric.FAT -> NoxColors.Fat
    HeroMetric.FIBER -> NoxColors.Fiber
}

/** One metric for the day: what has been eaten and the target. */
data class MetricValue(val metric: HeroMetric, val consumed: Float, val target: Int)

fun metricsOf(day: DayState): List<MetricValue> = listOf(
    MetricValue(HeroMetric.CALORIES, day.totals.kcal.toFloat(), day.dayLog.targetKcal),
    MetricValue(HeroMetric.PROTEIN, day.totals.protein.toFloat(), day.dayLog.targetProtein),
    MetricValue(HeroMetric.CARBS, day.totals.carbs.toFloat(), day.dayLog.targetCarbs),
    MetricValue(HeroMetric.FAT, day.totals.fat.toFloat(), day.dayLog.targetFat),
    MetricValue(HeroMetric.FIBER, day.totals.fiber.toFloat(), day.dayLog.targetFiber)
)

private fun pct(consumed: Float, target: Int): Int = if (target <= 0) 0 else (consumed / target * 100f).roundToInt()

// region Header and week strip

@Composable
fun DateHeader(date: String) {
    val text = remember(date) {
        runCatching { DateTimeFormatter.ofPattern("EEEE \u2022 d MMM", Locale.ENGLISH).format(LocalDate.parse(date)) }.getOrDefault(date)
    }
    Text(text, color = NoxColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium)
}

@Composable
fun WeekStrip(week: List<WeekDot>, onPick: (String) -> Unit = {}) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        week.forEach { d ->
            val ring = if (d.isSelected) Modifier.border(1.5.dp, NoxColors.Energy, CircleShape)
            else if (d.isToday) Modifier.border(1.dp, NoxColors.Energy.copy(alpha = 0.45f), CircleShape) else Modifier
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (d.logged) NoxColors.Energy.copy(alpha = 0.20f) else NoxColors.Surface)
                    .then(ring)
                    .then(if (d.isFuture) Modifier else Modifier.clickable(onClickLabel = "Show this day") { onPick(d.date) })
                    .semantics { contentDescription = "${d.date}${if (d.logged) ", logged" else ""}${if (d.isToday) ", today" else ""}" },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    d.letter,
                    color = if (d.isFuture) NoxColors.TextSecondary.copy(alpha = 0.35f)
                    else if (d.isSelected || d.logged) NoxColors.TextPrimary else NoxColors.TextSecondary,
                    fontSize = 12.sp, fontWeight = if (d.isSelected) FontWeight.Medium else FontWeight.Normal
                )
            }
        }
    }
}

// endregion

// region Hero

/** The hero ring: one rounded-cap arc, the big number counting up, and a "left" pill. */
@Composable
fun HeroRing(m: MetricValue, modifier: Modifier = Modifier) {
    val color = m.metric.color()
    val fraction = if (m.target <= 0) 0f else (m.consumed / m.target).coerceIn(0f, 1f)
    val sweep by animateFloatAsState(fraction, animationSpec = tween(700), label = "ring")
    val shown by animateIntAsState(m.consumed.roundToInt(), animationSpec = tween(700), label = "count")
    val over = m.target > 0 && m.consumed > m.target
    val remaining = (m.target - m.consumed).roundToInt()
    val pillText = if (over) "${Formatting.kcal(-remaining)} over" else "${Formatting.kcal(remaining)} left"
    val description = "${m.metric.label} ${Formatting.kcal(m.consumed.roundToInt())} of ${Formatting.kcal(m.target)} ${m.metric.unit}, $pillText"

    Column(modifier = modifier.semantics { contentDescription = description }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.size(164.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(164.dp)) {
                val stroke = 10.dp.toPx()
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2, stroke / 2)
                drawArc(NoxColors.SurfaceRaised, -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                if (sweep > 0f) drawArc(color, -90f, 360f * sweep, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    Formatting.kcal(shown), color = NoxColors.TextPrimary, fontSize = 44.sp,
                    fontWeight = FontWeight.Light, style = Tnum, maxLines = 1
                )
                Text(m.metric.unit, color = NoxColors.TextSecondary, fontSize = 11.sp, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    pillText, color = color, fontSize = 11.sp, style = Tnum,
                    modifier = Modifier
                        .background(color.copy(alpha = 0.14f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
        Text("Target: ${Formatting.kcal(m.target)} ${m.metric.unit}", color = NoxColors.TextSecondary, fontSize = 12.sp, style = Tnum)
        Text("${pct(m.consumed, m.target)}% completed", color = NoxColors.TextSecondary, fontSize = 11.sp, style = Tnum)
    }
}

/** A thin rounded bar with no end dots. */
@Composable
fun ThinBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), animationSpec = tween(600), label = "bar")
    Box(modifier = modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(NoxColors.SurfaceRaised)) {
        if (f > 0f) Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(50)).background(color))
    }
}

/** A small card for one metric. Long-press it to make it the hero. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MetricCard(m: MetricValue, onMakeHero: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(14.dp)
    val p = pct(m.consumed, m.target)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(NoxColors.Surface)
            .border(BorderStroke(1.dp, NoxColors.Border), shape)
            .combinedClickable(
                onClick = {},
                onLongClick = { haptic.tick(); onMakeHero() },
                onLongClickLabel = "Make ${m.metric.label} the main ring"
            )
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .semantics { contentDescription = "${m.metric.label} ${Formatting.grams(m.consumed)} of ${m.target} ${m.metric.unit}, $p percent" },
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        MicroLabel(m.metric.label)
        Row(verticalAlignment = Alignment.Bottom) {
            val value = if (m.metric == HeroMetric.CALORIES) Formatting.kcal(m.consumed.roundToInt()) else Formatting.grams(m.consumed)
            Text(
                "$value / ${Formatting.kcal(m.target)}${if (m.metric == HeroMetric.CALORIES) "" else " g"}",
                color = NoxColors.TextPrimary, fontSize = 13.sp, style = Tnum, modifier = Modifier.weight(1f), maxLines = 1
            )
            Text("$p% met", color = NoxColors.TextSecondary, fontSize = 10.sp, style = Tnum, textAlign = TextAlign.End, maxLines = 1)
        }
        ThinBar(if (m.target <= 0) 0f else m.consumed / m.target, m.metric.color())
    }
}

@Composable
fun HeroSection(day: DayState, hero: HeroMetric, onMakeHero: (HeroMetric) -> Unit) {
    val all = remember(day) { metricsOf(day) }
    val main = all.first { it.metric == hero }
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HeroRing(main, modifier = Modifier.weight(1.1f))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            all.filter { it.metric != hero }.forEach { m -> MetricCard(m, onMakeHero = { onMakeHero(m.metric) }) }
        }
    }
}

// endregion

// region Water

@Composable
fun WaterCard(ml: Int, goal: Int, onAdd: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier.fillMaxWidth().clip(shape).background(NoxColors.Surface).border(BorderStroke(1.dp, NoxColors.Border), shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.WaterDrop, contentDescription = null, tint = NoxColors.Carbs, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Water: ${Formatting.kcal(ml)} / ${Formatting.kcal(goal)} ml", color = NoxColors.TextPrimary, fontSize = 14.sp, style = Tnum)
        }
        ThinBar(if (goal <= 0) 0f else ml.toFloat() / goal, NoxColors.Carbs)
        OutlinedPill("+1 glass (250ml)", NoxColors.Carbs) { haptic.tick(); onAdd() }
    }
}

@Composable
fun OutlinedPill(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text, color = color, fontSize = 12.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .border(BorderStroke(1.dp, color.copy(alpha = 0.6f)), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

// endregion

// region Food entry card

private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

fun entryTime(entry: FoodEntry): String =
    timeFormat.format(Instant.ofEpochMilli(entry.timestamp).atZone(ZoneId.systemDefault())).lowercase(Locale.ENGLISH)

/** "1 katori" the desi way, or an approximate gram figure when the portion names a weight. */
fun portionText(entry: FoodEntry, desi: Boolean): String {
    val mult = if (entry.multiplier == 1f) "" else " ${Formatting.multiplier(entry.multiplier)}"
    if (desi) return "${entry.portion}$mult"
    val grams = Regex("""(\d+(?:\.\d+)?)\s*g\b""").find(entry.portion)?.groupValues?.get(1)?.toFloatOrNull()
    return if (grams != null) "${Formatting.grams(grams * entry.multiplier)} g" else "${entry.portion}$mult"
}

@Composable
fun MacroPillSmall(label: String, grams: Float, color: Color) {
    Text(
        "$label ${Formatting.grams(grams)}g", color = color, fontSize = 11.sp, style = Tnum, maxLines = 1,
        modifier = Modifier
            .border(BorderStroke(1.dp, color.copy(alpha = 0.45f)), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

/** One logged food: thin theme-colored accent bar, name and kcal, portion and time, macro pills. */
@Composable
fun EntryCard(entry: FoodEntry, desi: Boolean, onOpen: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(shape)
            .background(NoxColors.Surface)
            .border(BorderStroke(1.dp, NoxColors.Border), shape)
            .clickable(onClickLabel = "Show details") { haptic.tick(); onOpen() }
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(NoxColors.Energy))
        Column(modifier = Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(entry.name, color = NoxColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 2, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                KcalPill(entry.effectiveCalories())
            }
            Text("${portionText(entry, desi)} \u00B7 ${entryTime(entry)}", color = NoxColors.TextSecondary, fontSize = 12.sp, style = Tnum)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MacroPillSmall("Protein", entry.effectiveProtein(), NoxColors.Protein)
                MacroPillSmall("Carbs", entry.effectiveCarbs(), NoxColors.Carbs)
                MacroPillSmall("Fat", entry.effectiveFat(), NoxColors.Fat)
            }
            if (entry.confidence == Confidence.LOW) Text("Low confidence estimate", color = NoxColors.Fiber, fontSize = 11.sp)
        }
    }
}

@Composable
fun KcalPill(kcal: Int) {
    Text(
        "${Formatting.kcal(kcal)} kcal", color = NoxColors.Energy, fontSize = 12.sp, style = Tnum, maxLines = 1,
        modifier = Modifier.background(NoxColors.Energy.copy(alpha = 0.14f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

// endregion

/** A small tappable chip used for favorites, recent foods and saved meals. */
@Composable
fun QuickChip(text: String, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    FilterChip(
        selected = false,
        onClick = { haptic.tick(); onClick() },
        label = { Text(text, maxLines = 1, modifier = Modifier.widthIn(max = 180.dp)) },
        colors = FilterChipDefaults.filterChipColors(containerColor = NoxColors.Surface, labelColor = NoxColors.TextPrimary),
        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = false, borderColor = NoxColors.Border)
    )
}
