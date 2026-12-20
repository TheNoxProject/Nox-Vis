package com.noxproject.noxdiet.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.noxproject.noxdiet.AppContainer
import com.noxproject.noxdiet.ai.AiOutcome
import com.noxproject.noxdiet.ai.EditAction
import com.noxproject.noxdiet.ai.EditTarget
import com.noxproject.noxdiet.ai.FailureReason
import com.noxproject.noxdiet.ai.SegmentResult
import com.noxproject.noxdiet.data.db.Confidence
import com.noxproject.noxdiet.data.db.EntrySource
import com.noxproject.noxdiet.data.db.FoodEntry
import com.noxproject.noxdiet.data.db.SavedMeal
import com.noxproject.noxdiet.data.db.effectiveCalories
import com.noxproject.noxdiet.data.repo.DayState
import com.noxproject.noxdiet.ui.common.Formatting
import com.noxproject.noxdiet.ui.common.LogSummarizer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.noxproject.noxdiet.data.prefs.HeroMetric
import kotlinx.coroutines.launch

data class HomeUi(
    val loading: Boolean = true,
    val day: DayState? = null,
    val waterGoalMl: Int = 2500,
    val favorites: List<FoodEntry> = emptyList(),
    val recent: List<FoodEntry> = emptyList(),
    val savedMeals: List<SavedMeal> = emptyList(),
    val pending: Int = 0,
    val busy: Boolean = false,
    /** The entry the next typed sentence will edit, or null when the bar logs new food. */
    val editTargetId: Long? = null,
    val preview: EditPreview? = null,
    /** Foods found in a photo, waiting for the user to confirm. */
    val photoReview: List<FoodEntry>? = null,
    val heroMetric: HeroMetric = HeroMetric.CALORIES,
    val desiPortions: Boolean = true,
    val showWater: Boolean = true,
    /** Monday to Sunday of the current week. */
    val week: List<WeekDot> = emptyList(),
    /** The day being shown, yyyy-MM-dd. */
    val selectedDate: String = "",
    val todayDate: String = ""
) {
    val isToday: Boolean get() = selectedDate == todayDate
}

/** One circle of the 7-day strip. */
data class WeekDot(val letter: String, val date: String, val isToday: Boolean, val logged: Boolean, val isSelected: Boolean = false, val isFuture: Boolean = false)

private data class BarState(val busy: Boolean, val editTargetId: Long?, val preview: EditPreview?, val photoReview: List<FoodEntry>?)

/** A proposed voice edit waiting for Apply or Cancel. */
data class EditPreview(val lines: List<String>, val actions: List<EditAction>)

/** What it takes to put the diary back after an applied voice edit. */
data class EditUndo(
    val oldMultipliers: Map<Long, Float>,
    val deleted: List<FoodEntry>,
    val added: List<FoodEntry>
)

sealed interface HomeEvent {
    data class Message(val text: String) : HomeEvent
    data class UndoDelete(val text: String, val entry: FoodEntry) : HomeEvent
    data class UndoEdit(val text: String, val undo: EditUndo) : HomeEvent
    data class NeedsManual(val phrase: String) : HomeEvent
}

class HomeViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.dietRepository
    private val resolver = container.foodResolver

    private val busy = MutableStateFlow(false)
    private val editTarget = MutableStateFlow<Long?>(null)
    private val preview = MutableStateFlow<EditPreview?>(null)
    private val photoReview = MutableStateFlow<List<FoodEntry>?>(null)
    private val eventChannel = Channel<HomeEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    /** The day the user picked, or null to follow today. */
    private val picked = MutableStateFlow<String?>(null)

    private val today = repo.logicalDateFlow()
    private val selected = combine(today, picked) { t, p -> p ?: t }.distinctUntilChanged()
    private val dates = combine(today, selected) { t, s -> t to s }

    /** Latest values, for actions that need them right now. */
    @Volatile private var currentToday = ""
    @Volatile private var currentSelected = ""

    init {
        viewModelScope.launch { dates.collect { (t, s) -> currentToday = t; currentSelected = s } }
    }

    /** Shows another day. Days after today are not allowed. */
    fun selectDate(date: String) {
        val t = currentToday
        val d = runCatching { java.time.LocalDate.parse(date) }.getOrNull() ?: return
        if (t.isNotEmpty() && d.isAfter(java.time.LocalDate.parse(t))) return
        picked.value = if (date == t) null else date
    }

    fun shiftDay(delta: Int) {
        val s = currentSelected.ifEmpty { return }
        selectDate(java.time.LocalDate.parse(s).plusDays(delta.toLong()).toString())
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val core = combine(selected.flatMapLatest { repo.observeDay(it) }, container.preferences.settings, repo.observeFavorites()) { d, s, f ->
        Triple(d, s, f)
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val week: kotlinx.coroutines.flow.Flow<List<WeekDot>> = dates.flatMapLatest { (todayStr, selStr) ->
        val t = java.time.LocalDate.parse(todayStr)
        val sel = java.time.LocalDate.parse(selStr)
        val monday = sel.minusDays((sel.dayOfWeek.value - 1).toLong())
        val days = (0..6).map { monday.plusDays(it.toLong()) }
        repo.observeSummaries(days.first().toString(), days.last().toString()).map { rows ->
            val logged = rows.filter { it.kcal > 0.0 }.map { it.dateString }.toSet()
            days.map { d ->
                WeekDot(
                    letter = d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.ENGLISH),
                    date = d.toString(), isToday = d == t, logged = d.toString() in logged,
                    isSelected = d == sel, isFuture = d.isAfter(t)
                )
            }
        }
    }
    private val extras = combine(repo.observeRecent(10), repo.observeSavedMeals(), repo.observePendingCount()) { r, m, p ->
        Triple(r, m, p)
    }
    private val bar = combine(busy, editTarget, preview, photoReview) { b, e, p, ph -> BarState(b, e, p, ph) }

    val ui: StateFlow<HomeUi> = combine(core, extras, bar, week, dates) { c, x, b, w, dt ->
        HomeUi(
            loading = false, day = c.first, waterGoalMl = c.second.waterGoalMl, favorites = c.third,
            heroMetric = HeroMetric.from(c.second.heroMetric), desiPortions = c.second.desiPortions,
            showWater = c.second.showWaterCard, week = w, selectedDate = dt.second, todayDate = dt.first,
            recent = x.first, savedMeals = x.second, pending = x.third,
            busy = b.busy, editTargetId = b.editTargetId, preview = b.preview, photoReview = b.photoReview
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUi())

    private fun say(text: String) { eventChannel.trySend(HomeEvent.Message(text)) }

    // region Logging

    /** Logs a typed or spoken sentence, or sends it to the voice editor when an entry is being edited. */
    fun submit(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || busy.value) return
        val focus = editTarget.value
        viewModelScope.launch {
            busy.value = true
            try {
                if (focus != null) planEdit(text, focus) else logText(text)
            } finally {
                busy.value = false
            }
        }
    }

    private suspend fun logText(text: String) {
        val results = resolver.resolve(text)
        results.forEach { r -> if (r is SegmentResult.Found) r.drafts.forEach { repo.addEntryOnDate(it, currentSelected) } }
        val summary = LogSummarizer.summarize(results)
        summary.message?.let { say(it) }
        summary.needsManual.firstOrNull()?.let { eventChannel.trySend(HomeEvent.NeedsManual(it)) }
    }

    fun addManual(name: String, kcal: Int, protein: Float, carbs: Float, fat: Float, fiber: Float) {
        viewModelScope.launch {
            repo.addEntryOnDate(
                FoodEntry(
                    timestamp = 0L, dayLogId = 0L, rawInput = name, name = name.trim().ifEmpty { "Food" },
                    portion = "1 serving", calories = kcal, protein = protein, carbs = carbs, fat = fat, fiber = fiber,
                    source = EntrySource.MANUAL, confidence = Confidence.HIGH
                ),
                currentSelected
            )
        }
    }

    // endregion

    // region Entry actions

    fun setMultiplier(entry: FoodEntry, value: Float) { viewModelScope.launch { repo.setMultiplier(entry.id, value) } }

    fun setHeroMetric(m: HeroMetric) { viewModelScope.launch { container.preferences.setHeroMetric(m.name) } }

    fun toggleFavorite(entry: FoodEntry) { viewModelScope.launch { repo.setFavorite(entry, !entry.isFavorite) } }

    fun delete(entry: FoodEntry) {
        viewModelScope.launch {
            repo.deleteEntry(entry)
            eventChannel.trySend(HomeEvent.UndoDelete("${entry.name} removed", entry))
        }
    }

    fun restore(entry: FoodEntry) { viewModelScope.launch { repo.restoreEntry(entry) } }

    fun copyToToday(entry: FoodEntry) {
        viewModelScope.launch {
            repo.addEntryOnDate(entry, currentSelected)
            say(if (currentSelected == currentToday) "${entry.name} added to today" else "${entry.name} added")
        }
    }

    fun saveAsMeal(entry: FoodEntry) {
        viewModelScope.launch {
            repo.saveMeal(entry.name, listOf(entry))
            say("Saved \"${entry.name}\" as a meal")
        }
    }

    fun logSavedMeal(meal: SavedMeal) {
        viewModelScope.launch {
            val count = repo.logSavedMeal(meal, currentSelected)
            say(if (count == 0) "That saved meal is empty" else "${meal.name} added")
        }
    }

    fun addWater(ml: Int) {
        viewModelScope.launch { repo.addWater(currentSelected.ifEmpty { repo.currentDateString() }, ml) }
    }

    // endregion

    // region Photo

    /** Sends a prepared photo to a vision-capable AI and shows what it found for review. */
    fun parsePhoto(image: com.noxproject.noxdiet.ai.AiImage?) {
        if (busy.value) return
        if (image == null) { say("Couldn't read that photo. Try another one."); return }
        viewModelScope.launch {
            busy.value = true
            try {
                when (val result = container.photoParser.parse(image)) {
                    is com.noxproject.noxdiet.ai.PhotoResult.Found -> photoReview.value = result.drafts
                    is com.noxproject.noxdiet.ai.PhotoResult.Failed -> say(
                        when (result.reason) {
                            FailureReason.NO_PROVIDER -> "Photo logging needs a Gemini, OpenAI or Claude key. Add one in Settings."
                            FailureReason.TEMPORARY -> "Couldn't reach the AI. Check your connection and try again."
                            FailureReason.REJECTED -> "The AI couldn't read that photo. Try a clearer, closer one."
                        }
                    )
                }
            } finally {
                busy.value = false
            }
        }
    }

    fun confirmPhoto() {
        val drafts = photoReview.value ?: return
        photoReview.value = null
        viewModelScope.launch { drafts.forEach { repo.addEntryOnDate(it, currentSelected) } }
    }

    fun dismissPhoto() { photoReview.value = null }

    // endregion

    // region Voice edit

    fun startEdit(entry: FoodEntry) { editTarget.value = entry.id }

    fun cancelEdit() { editTarget.value = null }

    private suspend fun planEdit(instruction: String, focusId: Long) {
        val entries = ui.value.day?.entries.orEmpty()
        if (entries.isEmpty()) { say("Nothing logged yet to edit."); editTarget.value = null; return }
        val targets = entries.map { EditTarget(it.id, it.name, it.portion, it.multiplier, it.effectiveCalories()) }
        val hint = "(\"it\" and \"that\" mean id=$focusId) $instruction"
        when (val out = container.editPlanner.plan(hint, targets)) {
            is AiOutcome.Success -> {
                if (out.value.isEmpty()) {
                    say("I didn't understand that edit. Try \"make it half\" or \"remove the chai\".")
                } else {
                    preview.value = EditPreview(out.value.map { Formatting.beforeAfter(it, entries) }, out.value)
                }
            }
            is AiOutcome.Failure -> say(
                when (out.reason) {
                    FailureReason.NO_PROVIDER -> "Editing by words needs an AI key. Add one in Settings."
                    FailureReason.TEMPORARY -> "Couldn't reach the AI. Check your connection and try again."
                    FailureReason.REJECTED -> "The AI couldn't make sense of that. Try different words."
                }
            )
        }
    }

    fun dismissPreview() { preview.value = null; editTarget.value = null }

    fun applyPreview() {
        val p = preview.value ?: return
        val entries = ui.value.day?.entries.orEmpty().associateBy { it.id }
        preview.value = null
        editTarget.value = null
        viewModelScope.launch {
            val oldMultipliers = mutableMapOf<Long, Float>()
            val deleted = mutableListOf<FoodEntry>()
            val added = mutableListOf<FoodEntry>()
            for (action in p.actions) {
                when (action) {
                    is EditAction.SetMultiplier -> entries[action.entryId]?.let {
                        oldMultipliers[it.id] = it.multiplier
                        repo.setMultiplier(it.id, action.multiplier)
                    }
                    is EditAction.Delete -> entries[action.entryId]?.let {
                        deleted += repo.deleteEntry(it)
                    }
                    is EditAction.Add -> {
                        val r = resolver.resolveSegment(action.phrase)
                        if (r is SegmentResult.Found) {
                            r.drafts.forEach { d -> added += d.copy(id = repo.addEntryOnDate(d, currentSelected)) }
                        } else {
                            say("Couldn't add ${action.phrase}")
                        }
                    }
                }
            }
            eventChannel.trySend(HomeEvent.UndoEdit("Edit applied", EditUndo(oldMultipliers, deleted, added)))
        }
    }

    fun undoEdit(undo: EditUndo) {
        viewModelScope.launch {
            undo.oldMultipliers.forEach { (id, m) -> repo.setMultiplier(id, m) }
            undo.deleted.forEach { repo.restoreEntry(it) }
            undo.added.forEach { repo.deleteEntry(it) }
        }
    }

    // endregion
}

