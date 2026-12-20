package com.noxproject.noxdiet.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.noxproject.noxdiet.ui.theme.NoxColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** "< Sunday • 20 Dec >". The arrows step one day; tapping the text opens the calendar. */
@Composable
fun DateNavHeader(
    selectedDate: String,
    todayDate: String,
    onShift: (Int) -> Unit,
    onOpenCalendar: () -> Unit
) {
    val text = remember(selectedDate) {
        runCatching { DateTimeFormatter.ofPattern("EEEE \u2022 d MMM", Locale.ENGLISH).format(LocalDate.parse(selectedDate)) }.getOrDefault(selectedDate)
    }
    val isToday = selectedDate == todayDate
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = { onShift(-1) }, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous day", tint = NoxColors.TextSecondary)
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClickLabel = "Pick a date", onClick = onOpenCalendar)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text, color = NoxColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        }
        IconButton(onClick = { onShift(1) }, enabled = !isToday, modifier = Modifier.size(40.dp)) {
            Icon(
                Icons.Filled.ChevronRight, contentDescription = "Next day",
                tint = if (isToday) NoxColors.TextSecondary.copy(alpha = 0.25f) else NoxColors.TextSecondary
            )
        }
        if (!isToday) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(
                    "Today",
                    color = NoxColors.Energy, fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, NoxColors.Border, RoundedCornerShape(50))
                        .clickable(onClickLabel = "Jump to today") { onShift(Int.MAX_VALUE) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/** A month grid with a month dropdown and a scrollable year dropdown. Days after today are off. */
@Composable
fun CalendarDialog(selectedDate: String, todayDate: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val today = remember(todayDate) { LocalDate.parse(todayDate) }
    val selected = remember(selectedDate) { LocalDate.parse(selectedDate) }
    var shown by remember { mutableStateOf(YearMonth.from(selected)) }
    var monthMenu by remember { mutableStateOf(false) }
    var yearMenu by remember { mutableStateOf(false) }
    val lastMonth = YearMonth.from(today)

    fun clamp(ym: YearMonth) = if (ym.isAfter(lastMonth)) lastMonth else ym

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(NoxColors.SurfaceRaised)
                .border(BorderStroke(1.dp, NoxColors.Border), RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { shown = shown.minusMonths(1) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous month", tint = NoxColors.TextSecondary)
                }
                Box {
                    Row(
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { monthMenu = true }.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(shown.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH), color = NoxColors.TextPrimary, fontWeight = FontWeight.Medium)
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose month", tint = NoxColors.TextSecondary)
                    }
                    DropdownMenu(
                        expanded = monthMenu, onDismissRequest = { monthMenu = false },
                        modifier = Modifier.heightIn(max = 320.dp).background(NoxColors.SurfaceRaised)
                    ) {
                        (1..12).forEach { m ->
                            val ym = YearMonth.of(shown.year, m)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        ym.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
                                        color = if (ym.isAfter(lastMonth)) NoxColors.TextSecondary.copy(alpha = 0.4f)
                                        else if (m == shown.monthValue) NoxColors.Energy else NoxColors.TextPrimary
                                    )
                                },
                                enabled = !ym.isAfter(lastMonth),
                                onClick = { shown = ym; monthMenu = false }
                            )
                        }
                    }
                }
                Box {
                    Row(
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { yearMenu = true }.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(shown.year.toString(), color = NoxColors.TextPrimary, fontWeight = FontWeight.Medium)
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose year", tint = NoxColors.TextSecondary)
                    }
                    DropdownMenu(
                        expanded = yearMenu, onDismissRequest = { yearMenu = false },
                        modifier = Modifier.heightIn(max = 260.dp).background(NoxColors.SurfaceRaised)
                    ) {
                        (today.year downTo 2015).forEach { y ->
                            DropdownMenuItem(
                                text = { Text(y.toString(), color = if (y == shown.year) NoxColors.Energy else NoxColors.TextPrimary) },
                                onClick = { shown = clamp(YearMonth.of(y, shown.monthValue)); yearMenu = false }
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    IconButton(onClick = { shown = shown.plusMonths(1) }, enabled = shown.isBefore(lastMonth), modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Filled.ChevronRight, contentDescription = "Next month",
                            tint = if (shown.isBefore(lastMonth)) NoxColors.TextSecondary else NoxColors.TextSecondary.copy(alpha = 0.25f)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                    Text(it, color = NoxColors.TextSecondary, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            val lead = shown.atDay(1).dayOfWeek.value - 1
            val cells = lead + shown.lengthOfMonth()
            val rows = (cells + 6) / 7
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (r in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (c in 0..6) {
                            val dayNum = r * 7 + c - lead + 1
                            if (dayNum < 1 || dayNum > shown.lengthOfMonth()) {
                                Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                            } else {
                                val d = shown.atDay(dayNum)
                                val future = d.isAfter(today)
                                val isSel = d == selected
                                val isToday = d == today
                                Box(
                                    modifier = Modifier
                                        .weight(1f).aspectRatio(1f).padding(2.dp)
                                        .clip(CircleShape)
                                        .background(if (isSel) NoxColors.Energy else NoxColors.SurfaceRaised)
                                        .then(if (isToday && !isSel) Modifier.border(1.dp, NoxColors.Energy, CircleShape) else Modifier)
                                        .then(if (future) Modifier else Modifier.clickable { onPick(d.toString()) }),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        dayNum.toString(), fontSize = 13.sp,
                                        color = when {
                                            isSel -> NoxColors.Background
                                            future -> NoxColors.TextSecondary.copy(alpha = 0.3f)
                                            else -> NoxColors.TextPrimary
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onPick(todayDate) }) { Text("Today", color = NoxColors.Energy) }
                TextButton(onClick = onDismiss) { Text("Close", color = NoxColors.TextSecondary) }
            }
        }
    }
}
