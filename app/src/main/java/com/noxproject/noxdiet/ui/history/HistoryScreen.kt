package com.noxproject.noxdiet.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noxproject.noxdiet.data.db.DaySummary
import com.noxproject.noxdiet.noxContainer
import com.noxproject.noxdiet.ui.NoxViewModelFactory
import com.noxproject.noxdiet.ui.common.Formatting
import com.noxproject.noxdiet.ui.components.DeveloperCreditFooter
import com.noxproject.noxdiet.ui.home.EntryCard
import com.noxproject.noxdiet.ui.onboarding.noxFieldColors
import com.noxproject.noxdiet.ui.theme.NoxColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())

private fun prettyDate(dateString: String): String =
    runCatching { LocalDate.parse(dateString).format(dayFormat) }.getOrDefault(dateString)

@Composable
fun HistoryScreen() {
    val container = LocalContext.current.noxContainer()
    val vm = viewModel<HistoryViewModel>(factory = remember { NoxViewModelFactory { HistoryViewModel(container) } })
    val ui by vm.ui.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(ui.message) {
        ui.message?.let {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(it, duration = SnackbarDuration.Long)
            vm.clearMessage()
        }
    }

    BackHandler(enabled = selected != null) { vm.close() }

    Box(modifier = Modifier.fillMaxSize().background(NoxColors.Background)) {
        if (selected == null) {
            HistoryList(vm, ui)
        } else {
            DayDetail(vm, selected.orEmpty(), onUndo = { entry ->
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar("${entry.name} removed", actionLabel = "Undo", duration = SnackbarDuration.Long)
                    if (r == SnackbarResult.ActionPerformed) vm.restore(entry)
                }
            })
        }
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)) { data ->
            Snackbar(data, containerColor = NoxColors.SurfaceRaised, contentColor = NoxColors.TextPrimary, actionColor = NoxColors.Energy)
        }
    }
}

@Composable
private fun HistoryList(vm: HistoryViewModel, ui: HistoryUi) {
    var weightDialog by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("History", color = NoxColors.TextPrimary, style = MaterialTheme.typography.headlineMedium) }
        if (ui.loading) {
            item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = NoxColors.Energy) } }
        } else {
            item { InsightCard(ui, onRefresh = vm::refreshInsight) }
            item { WeightCard(ui, onLog = { weightDialog = true }) }
            item { Text("Days", color = NoxColors.TextSecondary, style = MaterialTheme.typography.labelLarge) }
            if (ui.days.isEmpty()) {
                item { Text("Days you log will show up here.", color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium) }
            } else {
                items(ui.days, key = { it.dateString }) { day -> DayRow(day, onClick = { vm.open(day.dateString) }) }
            }
        }
        item { DeveloperCreditFooter() }
    }

    if (weightDialog) {
        var text by remember { mutableStateOf("") }
        val kg = text.toFloatOrNull()
        AlertDialog(
            onDismissRequest = { weightDialog = false },
            containerColor = NoxColors.SurfaceRaised,
            title = { Text("Today's weight", color = NoxColors.TextPrimary) },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(6) }, label = { Text("Weight (kg)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = noxFieldColors()
                )
            },
            confirmButton = {
                TextButton(enabled = kg != null && kg in 25f..300f, onClick = { vm.logWeight(kg!!); weightDialog = false }) {
                    Text("Save", color = NoxColors.Energy)
                }
            },
            dismissButton = { TextButton(onClick = { weightDialog = false }) { Text("Cancel", color = NoxColors.TextSecondary) } }
        )
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NoxColors.SurfaceRaised),
        border = BorderStroke(1.dp, NoxColors.Border),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun InsightCard(ui: HistoryUi, onRefresh: () -> Unit) {
    val stats = ui.weekStats
    SectionCard {
        Text("This week", color = NoxColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
        if (stats == null || stats.daysLogged == 0) {
            Text("Log some meals to see your week.", color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
        } else {
            Text(
                "${stats.daysLogged} of 7 days logged  \u00B7  average ${Formatting.kcal(stats.avgKcal)} kcal (target ${Formatting.kcal(stats.avgTargetKcal)})",
                color = NoxColors.TextPrimary, style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "Protein ${stats.avgProtein} g a day  \u00B7  fiber ${stats.avgFiber} g  \u00B7  water ${Formatting.kcal(ui.waterAverageMl)} of ${Formatting.kcal(ui.waterGoalMl)} ml",
                color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "${stats.daysOnCalorieTarget} days near your calorie target, ${stats.daysProteinHit} days with enough protein",
                color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium
            )
        }
        if (ui.insightText != null) {
            val older = ui.insightWeek != null && ui.insightWeek != ui.currentWeek
            Text(ui.insightText, color = NoxColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
            if (older) Text("From an earlier week. Refresh for this week.", color = NoxColors.TextSecondary, fontSize = 12.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onRefresh, enabled = !ui.refreshing, border = BorderStroke(1.dp, NoxColors.Border)) {
                Text(if (ui.insightText == null) "Ask AI about my week" else "Refresh", color = NoxColors.Energy)
            }
            if (ui.refreshing) CircularProgressIndicator(color = NoxColors.Energy, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        }
        Text("Only averages and counts are sent. No food names, keys or notes.", color = NoxColors.TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun WeightCard(ui: HistoryUi, onLog: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Weight", color = NoxColors.TextPrimary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onLog) { Text("Log today", color = NoxColors.Energy) }
        }
        WeightChart(ui.weights, ui.ma7, ui.ma30, Modifier.fillMaxWidth())
    }
}

@Composable
private fun DayRow(day: DaySummary, onClick: () -> Unit) {
    val fraction = if (day.targetKcal <= 0) 0f else (day.kcal / day.targetKcal).toFloat().coerceIn(0f, 1f)
    val over = day.targetKcal > 0 && day.kcal > day.targetKcal
    Card(
        colors = CardDefaults.cardColors(containerColor = NoxColors.SurfaceRaised),
        border = BorderStroke(1.dp, NoxColors.Border),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open day", onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Text(prettyDate(day.dateString), color = NoxColors.TextPrimary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    "${Formatting.kcal(day.kcal.toInt())} / ${Formatting.kcal(day.targetKcal)} kcal",
                    color = if (over) NoxColors.Fat else NoxColors.Energy, style = MaterialTheme.typography.bodyMedium
                )
            }
            LinearProgressIndicator(
                progress = { fraction }, modifier = Modifier.fillMaxWidth().height(4.dp),
                color = if (over) NoxColors.Fat else NoxColors.Energy, trackColor = NoxColors.Surface
            )
            Text(
                "P ${Formatting.grams(day.protein.toFloat())}  \u00B7  C ${Formatting.grams(day.carbs.toFloat())}  \u00B7  F ${Formatting.grams(day.fat.toFloat())}  \u00B7  Fiber ${Formatting.grams(day.fiber.toFloat())} g",
                color = NoxColors.TextSecondary, fontSize = 12.sp
            )
            if (day.note.isNotBlank()) Text(day.note, color = NoxColors.TextSecondary, fontSize = 12.sp, maxLines = 2)
        }
    }
}

@Composable
private fun DayDetail(vm: HistoryViewModel, date: String, onUndo: (com.noxproject.noxdiet.data.db.FoodEntry) -> Unit) {
    val detail by vm.detail.collectAsStateWithLifecycle()
    var expandedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val day = detail

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = vm::close) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to history", tint = NoxColors.TextPrimary)
                }
                Text(prettyDate(date), color = NoxColors.TextPrimary, style = MaterialTheme.typography.headlineMedium)
            }
        }
        if (day == null) {
            item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = NoxColors.Energy) } }
        } else {
            item {
                Text(
                    "${Formatting.kcal(day.totals.kcal.toInt())} of ${Formatting.kcal(day.dayLog.targetKcal)} kcal  \u00B7  water ${Formatting.kcal(day.dayLog.waterMl)} ml",
                    color = NoxColors.Energy, style = MaterialTheme.typography.bodyMedium
                )
            }
            item { NoteField(date, day.dayLog.note, onChange = { vm.setNote(date, it) }) }
            if (day.entries.isEmpty()) {
                item { Text("Nothing was logged on this day.", color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium) }
            }
            items(day.entries, key = { it.id }) { entry ->
                EntryCard(
                    entry = entry,
                    expanded = expandedId == entry.id,
                    onToggle = { expandedId = if (expandedId == entry.id) null else entry.id },
                    onMultiplier = { vm.setMultiplier(entry, it) },
                    onFavorite = { vm.toggleFavorite(entry) },
                    onEdit = null,
                    onCopy = { vm.copyToToday(entry) },
                    onSaveMeal = { vm.saveAsMeal(entry) },
                    onDelete = { expandedId = null; vm.delete(entry, onUndo) }
                )
            }
        }
        item { DeveloperCreditFooter() }
    }
}

/** A day note that saves itself half a second after you stop typing. */
@Composable
private fun NoteField(date: String, saved: String, onChange: (String) -> Unit) {
    var text by remember(date) { mutableStateOf(saved) }
    LaunchedEffect(text) {
        if (text != saved) {
            delay(500)
            onChange(text)
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it.take(300) },
        label = { Text("Note for this day") },
        colors = noxFieldColors(),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Note for this day" }
    )
}
