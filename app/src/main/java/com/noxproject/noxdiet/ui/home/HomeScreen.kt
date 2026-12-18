package com.noxproject.noxdiet.ui.home

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noxproject.noxdiet.noxContainer
import com.noxproject.noxdiet.ui.NoxViewModelFactory
import com.noxproject.noxdiet.ui.common.Formatting
import com.noxproject.noxdiet.ui.onboarding.noxFieldColors
import com.noxproject.noxdiet.ui.theme.NoxColors
import kotlinx.coroutines.launch

private val examplePhrases = listOf("2 roti with dal tadka", "ek katori rice", "chai with 1 biscuit")

/**
 * The main screen: calorie ring, macros, quick-log bar, water, pins and the day's timeline.
 * [voiceTrigger] goes up each time the widget or deep link asks to start listening.
 */
@Composable
fun HomeScreen(voiceTrigger: Int) {
    val context = LocalContext.current
    val container = context.noxContainer()
    val vm = viewModel<HomeViewModel>(factory = remember { NoxViewModelFactory { HomeViewModel(container) } })
    val ui by vm.ui.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var input by rememberSaveable { mutableStateOf("") }
    var expandedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var hindi by rememberSaveable { mutableStateOf(false) }
    var showRationale by rememberSaveable { mutableStateOf(false) }
    var manualPhrase by rememberSaveable { mutableStateOf<String?>(null) }
    var photoChooser by rememberSaveable { mutableStateOf(false) }
    var dialOpen by rememberSaveable { mutableStateOf(false) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }

    fun toast(text: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text, duration = SnackbarDuration.Short)
        }
    }

    val speech = remember { SpeechController(context) }
    speech.onText = { input = it }
    speech.onMessage = { toast(it) }
    DisposableEffect(Unit) { onDispose { speech.destroy() } }

    val scopeForPhoto = rememberCoroutineScope()
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scopeForPhoto.launch { vm.parsePhoto(PhotoEncoder.encode(context, uri)) }
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = PhotoEncoder.cameraFile(context)
        if (ok) {
            scopeForPhoto.launch {
                val image = PhotoEncoder.encode(context, android.net.Uri.fromFile(file))
                file.delete()
                vm.parsePhoto(image)
            }
        } else {
            file.delete()
        }
    }

    fun startListening() = speech.start(if (hindi) "hi-IN" else "en-IN")

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else toast("Microphone permission denied. You can still type.")
    }

    fun onMic() {
        if (speech.listening) { speech.stop(); return }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) startListening() else showRationale = true
    }

    LaunchedEffect(voiceTrigger) { if (voiceTrigger > 0) { sheetOpen = true; onMic() } }

    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is HomeEvent.Message -> toast(event.text)
                is HomeEvent.NeedsManual -> manualPhrase = event.phrase
                is HomeEvent.UndoDelete -> {
                    snackbar.currentSnackbarData?.dismiss()
                    val result = snackbar.showSnackbar(event.text, actionLabel = "Undo", duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) vm.restore(event.entry)
                }
                is HomeEvent.UndoEdit -> {
                    snackbar.currentSnackbarData?.dismiss()
                    val result = snackbar.showSnackbar(event.text, actionLabel = "Undo", duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) vm.undoEdit(event.undo)
                }
            }
        }
    }

    fun send() {
        val text = input
        if (text.isBlank()) return
        vm.submit(text)
        input = ""
        sheetOpen = false
    }

    Box(modifier = Modifier.fillMaxSize().background(NoxColors.Background).imePadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            val day = ui.day
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (day == null) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = NoxColors.Energy, modifier = Modifier.semantics { contentDescription = "Loading today" })
                        }
                    }
                } else {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            CalorieRing(consumed = day.totals.kcal.toInt(), target = day.dayLog.targetKcal)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                MacroPill("Protein", day.totals.protein.toFloat(), day.dayLog.targetProtein, NoxColors.Protein)
                                MacroPill("Carbs", day.totals.carbs.toFloat(), day.dayLog.targetCarbs, NoxColors.Carbs)
                                MacroPill("Fat", day.totals.fat.toFloat(), day.dayLog.targetFat, NoxColors.Fat)
                                MacroPill("Fiber", day.totals.fiber.toFloat(), day.dayLog.targetFiber, NoxColors.Fiber)
                            }
                        }
                    }
                    item { WaterRow(day.dayLog.waterMl, ui.waterGoalMl) { vm.addWater(250) } }
                    if (ui.pending > 0) {
                        item {
                            Text(
                                "${ui.pending} waiting for internet. They will be added automatically.",
                                color = NoxColors.Fiber, fontSize = 12.sp
                            )
                        }
                    }
                    if (ui.favorites.isNotEmpty()) {
                        item { ChipSection("Pinned", ui.favorites.map { it.name }) { index -> vm.copyToToday(ui.favorites[index]) } }
                    }
                    if (ui.savedMeals.isNotEmpty()) {
                        item { ChipSection("Saved meals", ui.savedMeals.map { it.name }) { index -> vm.logSavedMeal(ui.savedMeals[index]) } }
                    }
                    if (day.entries.isEmpty()) {
                        item { EmptyState(ui.recent.map { it.name }, onExample = { input = it }, onRecent = { name -> vm.submit(name) }) }
                    } else {
                        items(day.entries.asReversed(), key = { it.id }) { entry ->
                            EntryCard(
                                entry = entry,
                                expanded = expandedId == entry.id,
                                onToggle = { expandedId = if (expandedId == entry.id) null else entry.id },
                                onMultiplier = { vm.setMultiplier(entry, it) },
                                onFavorite = { vm.toggleFavorite(entry) },
                                onEdit = { vm.startEdit(entry); sheetOpen = true },
                                onCopy = { vm.copyToToday(entry) },
                                onSaveMeal = { vm.saveAsMeal(entry) },
                                onDelete = { expandedId = null; vm.delete(entry) }
                            )
                        }
                    }
                }
            }
        }
        InputDial(
            open = dialOpen,
            busy = ui.busy,
            hindi = hindi,
            onToggle = { dialOpen = !dialOpen },
            onType = { dialOpen = false; sheetOpen = true },
            onSpeak = { dialOpen = false; sheetOpen = true; if (!speech.listening) onMic() },
            onPhoto = { dialOpen = false; photoChooser = true },
            onLanguage = { hindi = !hindi }
        )
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 16.dp, start = 12.dp, end = 88.dp)
        ) { data ->
            Snackbar(snackbarData = data, containerColor = NoxColors.SurfaceRaised, contentColor = NoxColors.TextPrimary, actionColor = NoxColors.Energy)
        }
    }

    if (sheetOpen) {
        InputSheet(
            input = input,
            onInput = { input = it },
            onSend = ::send,
            onMic = ::onMic,
            listening = speech.listening,
            busy = ui.busy,
            editingName = ui.editTargetId?.let { id -> ui.day?.entries?.firstOrNull { it.id == id }?.name },
            onDismiss = {
                if (speech.listening) speech.stop()
                sheetOpen = false
                vm.cancelEdit()
            }
        )
    }

    if (photoChooser) {
        AlertDialog(
            onDismissRequest = { photoChooser = false },
            containerColor = NoxColors.SurfaceRaised,
            title = { Text("Log from a photo", color = NoxColors.TextPrimary) },
            text = {
                Text(
                    "The photo is shrunk and sent to your AI provider to identify the food. It is not saved anywhere on your phone.",
                    color = NoxColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    photoChooser = false
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        context, "${context.packageName}.files", PhotoEncoder.cameraFile(context)
                    )
                    takePhoto.launch(uri)
                }) { Text("Take photo", color = NoxColors.Energy) }
            },
            dismissButton = {
                TextButton(onClick = {
                    photoChooser = false
                    pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Choose from gallery", color = NoxColors.TextPrimary) }
            }
        )
    }

    ui.photoReview?.let { foods ->
        AlertDialog(
            onDismissRequest = vm::dismissPhoto,
            containerColor = NoxColors.SurfaceRaised,
            title = { Text("Found in your photo", color = NoxColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    foods.forEach { f ->
                        Text("${f.name} (${f.portion}): ${Formatting.kcal(f.calories)} kcal", color = NoxColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text("Photo estimates are rough. You can change amounts after adding.", color = NoxColors.TextSecondary, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = vm::confirmPhoto) { Text("Add all", color = NoxColors.Energy) } },
            dismissButton = { TextButton(onClick = vm::dismissPhoto) { Text("Cancel", color = NoxColors.TextSecondary) } }
        )
    }

    if (showRationale) {
        AlertDialog(
            onDismissRequest = { showRationale = false },
            containerColor = NoxColors.SurfaceRaised,
            title = { Text("Use the microphone?", color = NoxColors.TextPrimary) },
            text = {
                Text(
                    "Nox Vis listens only while you are speaking a meal, and turns your voice into text on the phone's speech service. Typing always works too.",
                    color = NoxColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showRationale = false; permission.launch(Manifest.permission.RECORD_AUDIO) }) {
                    Text("Continue", color = NoxColors.Energy)
                }
            },
            dismissButton = { TextButton(onClick = { showRationale = false }) { Text("Not now", color = NoxColors.TextSecondary) } }
        )
    }

    ui.preview?.let { preview ->
        AlertDialog(
            onDismissRequest = vm::dismissPreview,
            containerColor = NoxColors.SurfaceRaised,
            title = { Text("Apply this change?", color = NoxColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    preview.lines.forEach { Text(it, color = NoxColors.TextPrimary, style = MaterialTheme.typography.bodyMedium) }
                }
            },
            confirmButton = { TextButton(onClick = vm::applyPreview) { Text("Apply", color = NoxColors.Energy) } },
            dismissButton = { TextButton(onClick = vm::dismissPreview) { Text("Cancel", color = NoxColors.TextSecondary) } }
        )
    }

    manualPhrase?.let { phrase ->
        ManualEntryDialog(
            initialName = phrase,
            onDismiss = { manualPhrase = null },
            onSave = { name, kcal, p, c, f, fiber ->
                vm.addManual(name, kcal, p, c, f, fiber)
                manualPhrase = null
            }
        )
    }
}

@Composable
private fun WaterRow(ml: Int, goal: Int, onAdd: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.WaterDrop, contentDescription = null, tint = NoxColors.Carbs, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text("Water  ${Formatting.kcal(ml)} / ${Formatting.kcal(goal)} ml", color = NoxColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = onAdd, modifier = Modifier.semantics { contentDescription = "Add one glass of water, 250 millilitres" }) {
            Text("+1 glass", color = NoxColors.Carbs)
        }
    }
}

@Composable
private fun ChipSection(title: String, names: List<String>, onClick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = NoxColors.TextSecondary, fontSize = 12.sp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(names.size) { index -> QuickChip(names[index]) { onClick(index) } }
        }
    }
}

@Composable
private fun EmptyState(recent: List<String>, onExample: (String) -> Unit, onRecent: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Nothing logged yet today", color = NoxColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
        Text("Type or say what you ate. For example:", color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
        examplePhrases.forEach { phrase ->
            Text(
                "\u201C$phrase\u201D",
                color = NoxColors.Energy,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.clickable { onExample(phrase) }.padding(vertical = 6.dp)
            )
        }
        if (recent.isNotEmpty()) {
            Text("Recent", color = NoxColors.TextSecondary, fontSize = 12.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(recent.size) { i -> QuickChip(recent[i]) { onRecent(recent[i]) } }
            }
        }
    }
}

/** The one floating "+" button. Tapping it fans out Type, Speak, Photo and Language. */
@Composable
private fun BoxScope.InputDial(
    open: Boolean,
    busy: Boolean,
    hindi: Boolean,
    onToggle: () -> Unit,
    onType: () -> Unit,
    onSpeak: () -> Unit,
    onPhoto: () -> Unit,
    onLanguage: () -> Unit
) {
    if (open) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NoxColors.Background.copy(alpha = 0.7f))
                .clickable(onClickLabel = "Close menu", onClick = onToggle)
        )
    }
    Column(
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AnimatedVisibility(visible = open) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DialItem("Language: ${if (hindi) "Hindi" else "English"}", if (hindi) "\u0939\u093F" else "EN", null, onLanguage)
                DialItem("Photo", null, Icons.Filled.CameraAlt, onPhoto)
                DialItem("Speak", null, Icons.Filled.Mic, onSpeak)
                DialItem("Type", null, Icons.Filled.Edit, onType)
            }
        }
        FloatingActionButton(
            onClick = onToggle,
            containerColor = NoxColors.Energy,
            contentColor = NoxColors.Background,
            shape = CircleShape
        ) {
            if (busy) {
                CircularProgressIndicator(color = NoxColors.Background, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            } else {
                Icon(
                    if (open) Icons.Filled.Close else Icons.Filled.Add,
                    contentDescription = if (open) "Close menu" else "Log food"
                )
            }
        }
    }
}

@Composable
private fun DialItem(label: String, text: String?, icon: ImageVector?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.clickable(onClickLabel = label, onClick = onClick)
    ) {
        Text(label, color = NoxColors.TextPrimary, style = MaterialTheme.typography.labelLarge)
        Box(
            modifier = Modifier.size(48.dp).background(NoxColors.SurfaceRaised, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = NoxColors.Energy)
            else Text(text.orEmpty(), color = NoxColors.Energy, fontWeight = FontWeight.Medium)
        }
    }
}

/** Opens from Type or Speak: a text field with live speech text, a mic and a send button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InputSheet(
    input: String,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
    onMic: () -> Unit,
    listening: Boolean,
    busy: Boolean,
    editingName: String?,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = NoxColors.Surface,
        contentColor = NoxColors.TextPrimary
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().imePadding().padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                if (editingName != null) "Changing: $editingName" else "What did you eat?",
                color = if (editingName != null) NoxColors.Energy else NoxColors.TextPrimary,
                style = MaterialTheme.typography.titleMedium
            )
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { if (!listening) focus.requestFocus() }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = onInput,
                    placeholder = {
                        Text(
                            when {
                                listening -> "Listening..."
                                editingName != null -> "Like \"make it half\""
                                else -> "Like \"2 roti with dal tadka\""
                            },
                            color = NoxColors.TextSecondary
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    colors = noxFieldColors(),
                    modifier = Modifier.weight(1f).focusRequester(focus)
                )
                IconButton(
                    onClick = onMic,
                    modifier = Modifier.size(48.dp).background(if (listening) NoxColors.EnergyDeep else NoxColors.SurfaceRaised, CircleShape)
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = if (listening) "Stop listening" else "Speak", tint = if (listening) NoxColors.Background else NoxColors.Energy)
                }
                IconButton(onClick = onSend, enabled = input.isNotBlank() && !busy, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Log", tint = if (input.isNotBlank()) NoxColors.Energy else NoxColors.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun ManualEntryDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String, Int, Float, Float, Float, Float) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var kcal by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var carbs by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var fiber by remember { mutableStateOf("") }
    val numeric = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NoxColors.SurfaceRaised,
        title = { Text("Enter it by hand", color = NoxColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Food") }, singleLine = true, colors = noxFieldColors())
                OutlinedTextField(kcal, { kcal = it.filter(Char::isDigit).take(5) }, label = { Text("Calories (kcal)") }, singleLine = true, keyboardOptions = numeric, colors = noxFieldColors())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(protein, { protein = it.take(5) }, label = { Text("Protein g") }, singleLine = true, keyboardOptions = numeric, colors = noxFieldColors(), modifier = Modifier.weight(1f))
                    OutlinedTextField(carbs, { carbs = it.take(5) }, label = { Text("Carbs g") }, singleLine = true, keyboardOptions = numeric, colors = noxFieldColors(), modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(fat, { fat = it.take(5) }, label = { Text("Fat g") }, singleLine = true, keyboardOptions = numeric, colors = noxFieldColors(), modifier = Modifier.weight(1f))
                    OutlinedTextField(fiber, { fiber = it.take(5) }, label = { Text("Fiber g") }, singleLine = true, keyboardOptions = numeric, colors = noxFieldColors(), modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = kcal.toIntOrNull() != null && name.isNotBlank(),
                onClick = {
                    onSave(
                        name, kcal.toInt(), protein.toFloatOrNull() ?: 0f, carbs.toFloatOrNull() ?: 0f,
                        fat.toFloatOrNull() ?: 0f, fiber.toFloatOrNull() ?: 0f
                    )
                }
            ) { Text("Save", color = NoxColors.Energy) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = NoxColors.TextSecondary) } }
    )
}
