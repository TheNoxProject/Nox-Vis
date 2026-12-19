package com.noxproject.noxdiet.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noxproject.noxdiet.data.db.EntrySource
import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.data.db.effectiveCalories
import com.noxproject.noxdiet.data.db.effectiveCarbs
import com.noxproject.noxdiet.data.db.effectiveFat
import com.noxproject.noxdiet.data.db.effectiveFiber
import com.noxproject.noxdiet.data.db.effectiveProtein
import com.noxproject.noxdiet.ui.common.Formatting
import com.noxproject.noxdiet.ui.theme.NoxColors

private fun sourceLabel(entry: FoodEntry): String = when (entry.source) {
    EntrySource.SEED -> "Offline DB"
    EntrySource.AI -> "AI Estimate"
    EntrySource.CACHE -> "Saved estimate"
    EntrySource.MANUAL -> "Entered by hand"
    else -> "Pending"
}

/** "—" when the source had no value for this nutrient. */
private fun micro(value: Float, multiplier: Float, unit: String): String =
    if (value <= 0f) "\u2014" else "${Formatting.grams(value * multiplier)} $unit"

/** The detail sheet for one logged food. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntrySheet(
    entry: FoodEntry,
    desi: Boolean,
    onDismiss: () -> Unit,
    onMultiplier: (Float) -> Unit,
    onFavorite: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onSaveMeal: () -> Unit,
    onDelete: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val m = entry.multiplier
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = NoxColors.Surface,
        contentColor = NoxColors.TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = NoxColors.Border) }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(entry.name, color = NoxColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                    Text("${portionText(entry, desi)} \u00B7 ${entryTime(entry)}", color = NoxColors.TextSecondary, fontSize = 13.sp, style = Tnum)
                }
                Spacer(Modifier.width(10.dp))
                KcalPill(entry.effectiveCalories())
            }

            // Segmented macro bar
            val p = entry.effectiveProtein(); val c = entry.effectiveCarbs(); val f = entry.effectiveFat()
            val total = (p + c + f).coerceAtLeast(0.001f)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(NoxColors.SurfaceRaised)) {
                    if (p > 0f) Box(Modifier.weight(p / total).height(8.dp).background(NoxColors.Protein))
                    if (c > 0f) Box(Modifier.weight(c / total).height(8.dp).background(NoxColors.Carbs))
                    if (f > 0f) Box(Modifier.weight(f / total).height(8.dp).background(NoxColors.Fat))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    LegendItem("Protein", p, NoxColors.Protein)
                    LegendItem("Carbs", c, NoxColors.Carbs)
                    LegendItem("Fat", f, NoxColors.Fat)
                    LegendItem("Fiber", entry.effectiveFiber(), NoxColors.Fiber)
                }
            }

            // Micronutrient grid with hairlines
            val cells = listOf(
                "Iron" to micro(entry.iron, m, "mg"),
                "Calcium" to micro(entry.calcium, m, "mg"),
                "Sodium" to micro(entry.sodium, m, "mg"),
                "Sugar" to micro(entry.sugar, m, "g"),
                "Vitamin B12" to micro(entry.vitB12, m, "\u00B5g"),
                "Vitamin D" to micro(entry.vitD, m, "\u00B5g")
            )
            val gridShape = RoundedCornerShape(14.dp)
            Column(modifier = Modifier.fillMaxWidth().clip(gridShape).border(BorderStroke(1.dp, NoxColors.Border), gridShape)) {
                cells.chunked(2).forEachIndexed { rowIndex, pair ->
                    if (rowIndex > 0) HairLine()
                    Row(modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                        pair.forEachIndexed { i, (label, value) ->
                            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(NoxColors.Border))
                            Column(modifier = Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                MicroLabel(label)
                                Text(value, color = if (value == "\u2014") NoxColors.TextSecondary else NoxColors.TextPrimary, fontSize = 15.sp, style = Tnum)
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    sourceLabel(entry), color = NoxColors.TextSecondary, fontSize = 12.sp,
                    modifier = Modifier.border(BorderStroke(1.dp, NoxColors.Border), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 5.dp)
                )
                Spacer(Modifier.weight(1f))
                listOf(0.5f, 1f, 2f).forEach { x ->
                    val on = entry.multiplier == x
                    Text(
                        "${if (x == 0.5f) "0.5" else x.toInt().toString()}x",
                        color = if (on) NoxColors.Energy else NoxColors.TextPrimary, fontSize = 13.sp, style = Tnum,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .border(BorderStroke(1.dp, if (on) NoxColors.Energy else NoxColors.Border), RoundedCornerShape(50))
                            .clickable { haptic.tick(); onMultiplier(x) }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Voice-to-edit
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .border(BorderStroke(1.dp, NoxColors.Border), RoundedCornerShape(50))
                    .clickable { haptic.tick(); onEdit() }
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
            ) {
                Text("Say or type a change, like \"make it half\"", color = NoxColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Icon(Icons.Filled.Mic, contentDescription = "Change with voice", tint = NoxColors.Energy, modifier = Modifier.padding(8.dp).size(20.dp))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                SheetAction(if (entry.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder, if (entry.isFavorite) "Unpin" else "Pin as favorite", if (entry.isFavorite) NoxColors.Energy else NoxColors.TextSecondary) { haptic.tick(); onFavorite() }
                SheetAction(Icons.Filled.ContentCopy, "Add again today", NoxColors.TextSecondary) { haptic.tick(); onCopy() }
                SheetAction(Icons.Filled.BookmarkAdd, "Save as meal", NoxColors.TextSecondary) { haptic.tick(); onSaveMeal() }
                SheetAction(Icons.Filled.Delete, "Delete", NoxColors.Fat) { haptic.tick(); onDelete() }
            }
        }
    }
}

@Composable
private fun HairLine() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(NoxColors.Border))
}

@Composable
private fun LegendItem(label: String, grams: Float, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(7.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color))
        Text("$label ${Formatting.grams(grams)}g", color = NoxColors.TextSecondary, fontSize = 11.sp, style = Tnum, maxLines = 1)
    }
}

@Composable
private fun SheetAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(icon, contentDescription = label, tint = tint)
    }
}
