package com.noxproject.noxdiet.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noxproject.noxdiet.data.db.Confidence
import com.noxproject.noxdiet.data.db.EntrySource
import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.data.db.effectiveCalories
import com.noxproject.noxdiet.data.db.effectiveCarbs
import com.noxproject.noxdiet.data.db.effectiveFat
import com.noxproject.noxdiet.data.db.effectiveFiber
import com.noxproject.noxdiet.data.db.effectiveProtein
import com.noxproject.noxdiet.ui.common.Formatting
import com.noxproject.noxdiet.ui.theme.NoxColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Calories eaten against the target as a 270 degree arc. Turns a soft coral if the target is passed. */
@Composable
fun CalorieRing(consumed: Int, target: Int, modifier: Modifier = Modifier, size: Dp = 168.dp) {
    val fraction = if (target <= 0) 0f else (consumed.toFloat() / target).coerceIn(0f, 1f)
    val animated by animateFloatAsState(fraction, animationSpec = tween(600), label = "ring")
    val over = target > 0 && consumed > target
    val arcColor = if (over) NoxColors.Fat else NoxColors.Energy
    val left = target - consumed
    val description = if (over) "${Formatting.kcal(consumed - target)} calories over the target of ${Formatting.kcal(target)}"
    else "${Formatting.kcal(consumed)} of ${Formatting.kcal(target)} calories eaten, ${Formatting.kcal(left)} left"

    Box(modifier = modifier.size(size).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = 14.dp.toPx()
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(
                color = NoxColors.SurfaceRaised, startAngle = 135f, sweepAngle = 270f, useCenter = false,
                topLeft = topLeft, size = arcSize, style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (animated > 0f) {
                drawArc(
                    color = arcColor, startAngle = 135f, sweepAngle = 270f * animated, useCenter = false,
                    topLeft = topLeft, size = arcSize, style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Formatting.kcal(consumed), color = NoxColors.TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Light)
            Text("of ${Formatting.kcal(target)} kcal", color = NoxColors.TextSecondary, fontSize = 12.sp)
            Text(
                if (over) "${Formatting.kcal(-left)} over" else "${Formatting.kcal(left)} left",
                color = if (over) NoxColors.Fat else NoxColors.TextSecondary, fontSize = 12.sp
            )
        }
    }
}

/** One macro as a label, "86 / 120 g" and a slim progress bar. */
@Composable
fun MacroPill(label: String, value: Float, target: Int, color: Color, modifier: Modifier = Modifier) {
    val fraction = if (target <= 0) 0f else (value / target).coerceIn(0f, 1f)
    Column(
        modifier = modifier.semantics { contentDescription = "$label ${Formatting.grams(value)} of $target grams" },
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = NoxColors.TextSecondary, fontSize = 12.sp)
            Text("${Formatting.grams(value)} / $target g", color = NoxColors.TextPrimary, fontSize = 12.sp)
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(5.dp),
            color = color,
            trackColor = NoxColors.SurfaceRaised,
            strokeCap = StrokeCap.Round
        )
    }
}

private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

/** One logged food in the timeline. Tapping it opens its macros and actions. */
@Composable
fun EntryCard(
    entry: FoodEntry,
    expanded: Boolean,
    onToggle: () -> Unit,
    onMultiplier: (Float) -> Unit,
    onFavorite: () -> Unit,
    onEdit: (() -> Unit)?,
    onCopy: () -> Unit,
    onSaveMeal: () -> Unit,
    onDelete: () -> Unit
) {
    val time = remember(entry.timestamp) {
        timeFormat.format(Instant.ofEpochMilli(entry.timestamp).atZone(ZoneId.systemDefault()))
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = NoxColors.SurfaceRaised),
        border = BorderStroke(1.dp, NoxColors.Border),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = if (expanded) "Collapse" else "Show details", onClick = onToggle)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.name, color = NoxColors.TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                    Text(
                        "${entry.portion} ${Formatting.multiplier(entry.multiplier)}  \u00B7  $time",
                        color = NoxColors.TextSecondary, fontSize = 12.sp
                    )
                }
                if (entry.isFavorite) {
                    Icon(Icons.Filled.Star, contentDescription = "Pinned", tint = NoxColors.Energy, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text("${Formatting.kcal(entry.effectiveCalories())} kcal", color = NoxColors.Energy, style = MaterialTheme.typography.titleMedium)
            }
            val badge = badgeFor(entry)
            if (badge != null) Text(badge, color = NoxColors.Fiber, fontSize = 11.sp)

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("P ${Formatting.grams(entry.effectiveProtein())}", color = NoxColors.Protein, fontSize = 13.sp)
                        Text("C ${Formatting.grams(entry.effectiveCarbs())}", color = NoxColors.Carbs, fontSize = 13.sp)
                        Text("F ${Formatting.grams(entry.effectiveFat())}", color = NoxColors.Fat, fontSize = 13.sp)
                        Text("Fiber ${Formatting.grams(entry.effectiveFiber())}", color = NoxColors.Fiber, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.5f, 1f, 2f).forEach { m ->
                            FilterChip(
                                selected = entry.multiplier == m,
                                onClick = { onMultiplier(m) },
                                label = { Text("${if (m == 0.5f) "0.5" else m.toInt().toString()}x") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NoxColors.EnergyDeep,
                                    selectedLabelColor = NoxColors.Background,
                                    containerColor = NoxColors.Surface,
                                    labelColor = NoxColors.TextPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true, selected = entry.multiplier == m,
                                    borderColor = NoxColors.Border, selectedBorderColor = NoxColors.EnergyDeep
                                )
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                        ActionIcon(if (entry.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder, if (entry.isFavorite) "Unpin" else "Pin as favorite", onFavorite)
                        if (onEdit != null) ActionIcon(Icons.Filled.Edit, "Change with words", onEdit)
                        ActionIcon(Icons.Filled.ContentCopy, "Add again today", onCopy)
                        ActionIcon(Icons.Filled.BookmarkAdd, "Save as meal", onSaveMeal)
                        ActionIcon(Icons.Filled.Delete, "Delete", onDelete)
                    }
                }
            }
        }
    }
}

private fun badgeFor(entry: FoodEntry): String? = when {
    entry.confidence == Confidence.LOW -> "Low confidence estimate"
    entry.source == EntrySource.SEED -> "Approximate, from bundled foods"
    else -> null
}

@Composable
private fun ActionIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(icon, contentDescription = label, tint = NoxColors.TextSecondary)
    }
}

/** A small tappable chip used for favorites, recent foods and saved meals. */
@Composable
fun QuickChip(text: String, onClick: () -> Unit) {
    FilterChip(
        selected = false,
        onClick = onClick,
        label = { Text(text, maxLines = 1, modifier = Modifier.widthIn(max = 180.dp)) },
        colors = FilterChipDefaults.filterChipColors(containerColor = NoxColors.SurfaceRaised, labelColor = NoxColors.TextPrimary),
        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = false, borderColor = NoxColors.Border)
    )
}
