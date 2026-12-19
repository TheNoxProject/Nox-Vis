package com.noxproject.noxdiet.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noxproject.noxdiet.AppContainer
import com.noxproject.noxdiet.ai.FailureReason
import com.noxproject.noxdiet.ai.InsightResult
import com.noxproject.noxdiet.ai.WeeklyStats
import com.noxproject.noxdiet.data.db.DaySummary
import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.data.repo.DayState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class HistoryUi(
    val loading: Boolean = true,
    /** Newest first. Only days with food or a note. */
    val days: List<DaySummary> = emptyList(),
    val weights: List<TrendPoint> = emptyList(),
    val ma7: List<TrendPoint> = emptyList(),
    val ma30: List<TrendPoint> = emptyList(),
    val weekStats: WeeklyStats? = null,
    val waterAverageMl: Int = 0,
    val waterGoalMl: Int = 2500,
    val insightText: String? = null,
    val insightWeek: String? = null,
    val currentWeek: String = "",
    val refreshing: Boolean = false,
    val message: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.dietRepository

    private val refreshing = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    private val selectedDate = MutableStateFlow<String?>(null)

    private val daysFlow = repo.logicalDateFlow().flatMapLatest { today ->
        val end = LocalDate.parse(today)
        combine(
            repo.observeSummaries(end.minusDays(89).toString(), today),
            repo.observeWeights(180),
            container.preferences.insight,
            container.preferences.settings
        ) { days, weights, insight, settings ->
            val points = HistoryMath.points(weights)
            val last7 = HistoryMath.lastDays(days, end, 7)
            HistoryUi(
                loading = false,
                days = days.filter { it.kcal > 0 || it.note.isNotBlank() }.sortedByDescending { it.dateString },
                weights = points,
                ma7 = HistoryMath.movingAverage(points, 7),
                ma30 = HistoryMath.movingAverage(points, 30),
                weekStats = WeeklyStats.compute(last7, points.takeLast(7).map { it.date.toString() to it.kg }),
                waterAverageMl = HistoryMath.waterAverageMl(last7),
                waterGoalMl = settings.waterGoalMl,
                insightText = insight?.second,
                insightWeek = insight?.first,
                currentWeek = HistoryMath.weekKey(end)
            )
        }
    }

    val ui: StateFlow<HistoryUi> = combine(daysFlow, refreshing, message) { base, r, m ->
        base.copy(refreshing = r, message = m)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUi())

    val selected: StateFlow<String?> = selectedDate

    /** The day opened for viewing and editing, or null on the list. */
    val detail: StateFlow<DayState?> = selectedDate.flatMapLatest { date ->
        if (date == null) flowOf(null) else repo.observeDay(date)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun open(date: String) { selectedDate.value = date }
    fun close() { selectedDate.value = null }
    fun clearMessage() { message.value = null }

    fun setNote(date: String, note: String) { viewModelScope.launch { repo.setNote(date, note) } }

    fun logWeight(kg: Float) {
        viewModelScope.launch {
            repo.logWeight(repo.currentDateString(), kg)
        }
    }

    fun setMultiplier(entry: FoodEntry, value: Float) { viewModelScope.launch { repo.setMultiplier(entry.id, value) } }
    fun toggleFavorite(entry: FoodEntry) { viewModelScope.launch { repo.setFavorite(entry, !entry.isFavorite) } }
    fun copyToToday(entry: FoodEntry) {
        viewModelScope.launch {
            repo.copyEntryToToday(entry.id)
            message.value = "${entry.name} added to today"
        }
    }
    fun saveAsMeal(entry: FoodEntry) {
        viewModelScope.launch {
            repo.saveMeal(entry.name, listOf(entry))
            message.value = "Saved \"${entry.name}\" as a meal"
        }
    }

    /** Deletes an entry and hands it back so the screen can offer Undo. */
    fun delete(entry: FoodEntry, onDeleted: (FoodEntry) -> Unit) {
        viewModelScope.launch { onDeleted(repo.deleteEntry(entry)) }
    }
    fun restore(entry: FoodEntry) { viewModelScope.launch { repo.restoreEntry(entry) } }

    /** Asks the AI about the last 7 days. Only averages and counts leave the phone. */
    fun refreshInsight(question: String? = null) {
        val state = ui.value
        val stats = state.weekStats ?: return
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                when (val result = container.weeklyInsight.generate(stats, question)) {
                    is InsightResult.Ready -> container.preferences.setInsight(state.currentWeek, result.text)
                    is InsightResult.TooLittleData -> message.value = "Log at least ${com.noxproject.noxdiet.ai.WeeklyInsight.MIN_DAYS} days to get a summary."
                    is InsightResult.Failed -> message.value = when (result.reason) {
                        FailureReason.NO_PROVIDER -> "The weekly summary needs an AI key. Add one in Settings. Your numbers below work without it."
                        FailureReason.TEMPORARY -> "Couldn't reach the AI right now. Your numbers below still work offline."
                        FailureReason.REJECTED -> "The AI couldn't write a summary this time. Try again later."
                    }
                }
            } finally {
                refreshing.value = false
            }
        }
    }
}
