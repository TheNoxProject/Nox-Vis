package com.noxproject.noxdiet.ui.settings

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noxproject.noxdiet.core.NutritionCalculator
import com.noxproject.noxdiet.data.backup.ImportMode
import com.noxproject.noxdiet.data.prefs.ActivityLevel
import com.noxproject.noxdiet.data.prefs.AppSettings
import com.noxproject.noxdiet.data.prefs.CookingStyle
import com.noxproject.noxdiet.data.prefs.Goal
import com.noxproject.noxdiet.data.prefs.ProviderType
import com.noxproject.noxdiet.data.prefs.Sex
import com.noxproject.noxdiet.data.prefs.TargetOverrides
import com.noxproject.noxdiet.noxContainer
import com.noxproject.noxdiet.security.AppLock
import com.noxproject.noxdiet.security.LocalLockState
import com.noxproject.noxdiet.ui.NoxViewModelFactory
import com.noxproject.noxdiet.ui.common.Formatting
import com.noxproject.noxdiet.ui.components.DeveloperCreditFooter
import com.noxproject.noxdiet.ui.onboarding.ChipRow
import com.noxproject.noxdiet.ui.onboarding.LabeledField
import com.noxproject.noxdiet.ui.onboarding.OnboardingForm
import com.noxproject.noxdiet.ui.onboarding.TestStatus
import com.noxproject.noxdiet.ui.onboarding.noxFieldColors
import com.noxproject.noxdiet.ui.theme.NoxColors
import com.noxproject.noxdiet.ui.theme.NoxThemes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The folders on the Settings home page. Each opens its own page of related settings. */
private enum class SettingsPage(val title: String, val subtitle: String) {
    PROFILE("Profile and targets", "Body details, daily targets, day start"),
    APPEARANCE("Appearance", "Home layout, color theme"),
    AI("AI providers", "Keys, models and fallback order"),
    REMINDERS("Reminders and security", "Meal reminders, app lock"),
    DATA("Data and backup", "Export, import, saved meals"),
    CREDITS("Data sources and credits", "Food databases and their licences"),
    ABOUT("About", "Version and notes")
}

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val container = context.noxContainer()
    val vm = viewModel<SettingsViewModel>(factory = remember { NoxViewModelFactory { SettingsViewModel(container, context.applicationContext) } })
    val settings by vm.settings.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var foodCount by remember { mutableStateOf("Thousands of") }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val n = runCatching { container.database.foodSeedDao().count() }.getOrDefault(0)
        val floor = n / 500 * 500
        if (floor > 0) foodCount = String.format(java.util.Locale.US, "%,d+", floor)
    }
    var pageName by rememberSaveable { mutableStateOf<String?>(null) }
    val page = pageName?.let { n -> SettingsPage.entries.firstOrNull { it.name == n } }

    BackHandler(enabled = page != null) { pageName = null }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(it, duration = SnackbarDuration.Short)
            vm.clearMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(NoxColors.Background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val s = settings
            if (page == null) {
                item { Text("Settings", color = NoxColors.TextPrimary, style = MaterialTheme.typography.headlineMedium) }
                SettingsPage.entries.forEach { p ->
                    item(key = p.name) { FolderRow(p.title, p.subtitle) { pageName = p.name } }
                }
            } else {
                item(key = "header") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { pageName = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = NoxColors.TextPrimary)
                        }
                        Text(page.title, color = NoxColors.TextPrimary, style = MaterialTheme.typography.titleLarge)
                    }
                }
                if (s == null) {
                    item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = NoxColors.Energy) } }
                } else when (page) {
                    SettingsPage.PROFILE -> {
                        item { ProfileSection(vm, s) }
                        item { TargetsSection(vm, s) }
                        item { DaySection(vm, s) }
                    }
                    SettingsPage.APPEARANCE -> {
                        item { HomeLayoutSection(vm, s) }
                        item { ThemeSection(vm, s) }
                    }
                    SettingsPage.AI -> item { ProvidersSection(vm, s) }
                    SettingsPage.REMINDERS -> {
                        item { RemindersSection(vm, s) }
                        item { SecuritySection(vm, s) }
                    }
                    SettingsPage.DATA -> {
                        item { BackupSection(vm) }
                        item { MealsSection(vm) }
                    }
                    SettingsPage.CREDITS -> item { CreditsSection(foodCount) }
                    SettingsPage.ABOUT -> item { AboutSection(foodCount) }
                }
            }
            item { DeveloperCreditFooter() }
        }
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)) { data ->
            Snackbar(data, containerColor = NoxColors.SurfaceRaised, contentColor = NoxColors.TextPrimary, actionColor = NoxColors.Energy)
        }
        if (vm.working) CircularProgressIndicator(color = NoxColors.Energy, modifier = Modifier.align(Alignment.Center))
    }
    vm.importPreview?.let { ImportDialog(vm, it) }
}

@Composable
private fun FolderRow(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = NoxColors.Surface),
        border = BorderStroke(1.dp, NoxColors.Border),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = NoxColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, color = NoxColors.TextSecondary, fontSize = 13.sp)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NoxColors.TextSecondary)
        }
    }
}

/** Lets the person pick a color theme. Each row previews the theme's own colors. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun HomeLayoutSection(vm: SettingsViewModel, s: AppSettings) {
    val selected = com.noxproject.noxdiet.data.prefs.HeroMetric.from(s.heroMetric)
    Section("Home screen") {
        Text("HERO METRIC", color = NoxColors.TextSecondary, fontSize = 10.sp, letterSpacing = 1.6.sp)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            com.noxproject.noxdiet.data.prefs.HeroMetric.entries.forEach { m ->
                val on = m == selected
                Text(
                    m.label,
                    color = if (on) NoxColors.Energy else NoxColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(BorderStroke(1.dp, if (on) NoxColors.Energy else NoxColors.Border), RoundedCornerShape(50))
                        .clickable { vm.setHeroMetric(m.name) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
        Note("The big ring on Home. You can also long-press any card on Home to make it the hero.")
        ToggleRow("Desi portions (katori, piece)", s.desiPortions) { vm.setDesiPortions(it) }
        Note("Off shows foods in plain grams instead.")
        ToggleRow("Water card on Home", s.showWaterCard) { vm.setShowWaterCard(it) }
    }
}

@Composable
private fun ThemeSection(vm: SettingsViewModel, s: AppSettings) {
    Section("Theme") {
        NoxThemes.all.forEach { p ->
            val selected = p.id == s.themeId
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.background)
                    .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) NoxColors.Energy else NoxColors.Border), RoundedCornerShape(12.dp))
                    .clickable { vm.setTheme(p.id) }
                    .padding(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(p.name, color = p.textPrimary, style = MaterialTheme.typography.titleSmall)
                    Text(if (p.isLight) "Light" else "Dark", color = p.textSecondary, fontSize = 12.sp)
                }
                listOf(p.energy, p.protein, p.carbs, p.fat).forEach { c ->
                    Box(Modifier.padding(start = 6.dp).size(14.dp).clip(CircleShape).background(c))
                }
                if (selected) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = p.energy, modifier = Modifier.padding(start = 10.dp))
            }
        }
        Note("The theme applies to the whole app and the home screen widget.")
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NoxColors.Surface),
        border = BorderStroke(1.dp, NoxColors.Border),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = NoxColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, color = NoxColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
}

@Composable
private fun SaveButton(text: String = "Save", enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, border = BorderStroke(1.dp, NoxColors.Border)) {
        Text(text, color = if (enabled) NoxColors.Energy else NoxColors.TextSecondary)
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = NoxColors.TextPrimary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = NoxColors.Background, checkedTrackColor = NoxColors.Energy,
                uncheckedThumbColor = NoxColors.TextSecondary, uncheckedTrackColor = NoxColors.Surface,
                uncheckedBorderColor = NoxColors.Border
            )
        )
    }
}

// region Profile and targets

@Composable
private fun ProfileSection(vm: SettingsViewModel, s: AppSettings) {
    val p = s.profile
    var form by remember(p) {
        mutableStateOf(
            OnboardingForm(
                name = p.name, age = p.age.toString(), sex = p.sex, heightCm = trimNumber(p.heightCm),
                weightKg = trimNumber(p.weightKg), goal = p.goal, activity = p.activity, cooking = p.cookingStyle
            )
        )
    }
    val error = form.profileError()
    Section("Profile") {
        Note("Stays on this phone. Used only to calculate your targets.")
        LabeledField("Name", form.name, KeyboardType.Text) { form = form.copy(name = it) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledField("Age", form.age, KeyboardType.Number, Modifier.weight(1f)) { form = form.copy(age = it.filter(Char::isDigit).take(3)) }
            LabeledField("Height (cm)", form.heightCm, KeyboardType.Decimal, Modifier.weight(1f)) { form = form.copy(heightCm = it.take(5)) }
            LabeledField("Weight (kg)", form.weightKg, KeyboardType.Decimal, Modifier.weight(1f)) { form = form.copy(weightKg = it.take(5)) }
        }
        ChipRow(listOf(Sex.MALE to "Male", Sex.FEMALE to "Female", Sex.OTHER to "Other"), form.sex) { form = form.copy(sex = it) }
        ChipRow(listOf(Goal.LOSS to "Lose weight", Goal.MAINTAIN to "Maintain", Goal.GAIN to "Gain weight"), form.goal) { form = form.copy(goal = it) }
        ChipRow(
            listOf(
                ActivityLevel.SEDENTARY to "Mostly sitting", ActivityLevel.LIGHT to "Light",
                ActivityLevel.MODERATE to "Moderate", ActivityLevel.ACTIVE to "Very active"
            ),
            form.activity
        ) { form = form.copy(activity = it) }
        Text("Cooking style", color = NoxColors.TextSecondary, fontSize = 12.sp)
        ChipRow(
            listOf(CookingStyle.LOW_OIL to "Very little oil", CookingStyle.NORMAL to "Normal", CookingStyle.RESTAURANT to "Restaurant style"),
            form.cooking
        ) { form = form.copy(cooking = it) }
        if (error != null) Text(error, color = NoxColors.Fat, fontSize = 12.sp)
        SaveButton(enabled = error == null) { form.toProfile()?.let(vm::saveProfile) }
    }
}

@Composable
private fun TargetsSection(vm: SettingsViewModel, s: AppSettings) {
    val calc = NutritionCalculator.targets(s.profile)
    val o = s.overrides
    var kcal by remember(o, calc) { mutableStateOf(o.kcal?.toString().orEmpty()) }
    var protein by remember(o, calc) { mutableStateOf(o.protein?.toString().orEmpty()) }
    var carbs by remember(o, calc) { mutableStateOf(o.carbs?.toString().orEmpty()) }
    var fat by remember(o, calc) { mutableStateOf(o.fat?.toString().orEmpty()) }
    var fiber by remember(o, calc) { mutableStateOf(o.fiber?.toString().orEmpty()) }
    val effectiveKcal = kcal.toIntOrNull() ?: calc.kcal

    Section("Daily targets") {
        Note(
            "Calculated for you: ${Formatting.kcal(calc.kcal)} kcal, protein ${calc.protein} g, carbs ${calc.carbs} g, " +
                "fat ${calc.fat} g, fiber ${calc.fiber} g. Leave a box empty to use the calculated value."
        )
        LabeledField("Calories (kcal)", kcal, KeyboardType.Number) { kcal = it.filter(Char::isDigit).take(5) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledField("Protein g", protein, KeyboardType.Number, Modifier.weight(1f)) { protein = it.filter(Char::isDigit).take(4) }
            LabeledField("Carbs g", carbs, KeyboardType.Number, Modifier.weight(1f)) { carbs = it.filter(Char::isDigit).take(4) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledField("Fat g", fat, KeyboardType.Number, Modifier.weight(1f)) { fat = it.filter(Char::isDigit).take(4) }
            LabeledField("Fiber g", fiber, KeyboardType.Number, Modifier.weight(1f)) { fiber = it.filter(Char::isDigit).take(4) }
        }
        if (NutritionCalculator.isBelowFloor(effectiveKcal)) {
            Text(
                "${Formatting.kcal(effectiveKcal)} kcal is below ${Formatting.kcal(NutritionCalculator.MIN_KCAL)}, which is lower than usually advised without a doctor's guidance.",
                color = NoxColors.Fat, fontSize = 12.sp
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SaveButton {
                vm.saveOverrides(
                    TargetOverrides(
                        kcal = kcal.toIntOrNull()?.takeIf { it in 500..10000 },
                        protein = protein.toIntOrNull()?.takeIf { it in 0..500 },
                        carbs = carbs.toIntOrNull()?.takeIf { it in 0..1500 },
                        fat = fat.toIntOrNull()?.takeIf { it in 0..500 },
                        fiber = fiber.toIntOrNull()?.takeIf { it in 0..200 }
                    )
                )
            }
            SaveButton("Reset to calculated") { vm.saveOverrides(TargetOverrides()) }
        }
    }
}

@Composable
private fun DaySection(vm: SettingsViewModel, s: AppSettings) {
    var water by remember(s.waterGoalMl) { mutableStateOf(s.waterGoalMl.toString()) }
    Section("Day and water") {
        Text("A new day starts at ${hourLabel(s.dayStartHour)}", color = NoxColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
        Note("Food logged after midnight but before this time still counts for the previous day.")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.setDayStartHour(s.dayStartHour - 1) }, enabled = s.dayStartHour > 0, border = BorderStroke(1.dp, NoxColors.Border)) { Text("Earlier", color = NoxColors.TextPrimary) }
            OutlinedButton(onClick = { vm.setDayStartHour(s.dayStartHour + 1) }, enabled = s.dayStartHour < 11, border = BorderStroke(1.dp, NoxColors.Border)) { Text("Later", color = NoxColors.TextPrimary) }
        }
        ToggleRow("Meal categories (breakfast, lunch, dinner)", s.mealCategoriesEnabled, vm::setMealCategories)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledField("Daily water goal (ml)", water, KeyboardType.Number, Modifier.weight(1f)) { water = it.filter(Char::isDigit).take(5) }
            SaveButton(enabled = water.toIntOrNull() != null) { vm.setWaterGoal(water.toInt()) }
        }
    }
}

private fun hourLabel(hour: Int): String = when (hour) {
    0 -> "12:00 AM (midnight)"
    in 1..11 -> "$hour:00 AM"
    else -> "$hour:00"
}

private fun trimNumber(value: Float): String =
    if (value == value.toLong().toFloat()) value.toLong().toString() else String.format(Locale.US, "%.1f", value)

// endregion

// region AI providers

@Composable
private fun ProvidersSection(vm: SettingsViewModel, s: AppSettings) {
    val revision by vm.keyRevision.collectAsStateWithLifecycle()
    Section("AI helpers and fallback order") {
        Note(
            "Nox Vis tries these from top to bottom. If one fails or is busy, it moves to the next. " +
                "Only the food text you type or say (and photos, if you use photo logging) is sent. Profile details are never sent. " +
                "Keys are stored encrypted on this phone."
        )
        s.fallbackOrder.forEachIndexed { index, type ->
            ProviderCard(vm, s, type, index, s.fallbackOrder.size, revision)
        }
    }
}

@Composable
private fun ProviderCard(vm: SettingsViewModel, s: AppSettings, type: ProviderType, index: Int, count: Int, revision: Int) {
    val isLocal = type == ProviderType.LOCAL
    var typedKey by remember(type, revision) { mutableStateOf("") }
    var model by remember(type, s.models[type]) { mutableStateOf(s.models[type].orEmpty()) }
    var url by remember(s.localUrl) { mutableStateOf(s.localUrl) }
    val status = vm.tests[type] ?: TestStatus.Idle
    val hasKey = vm.hasKey(type)

    Card(
        colors = CardDefaults.cardColors(containerColor = NoxColors.Surface),
        border = BorderStroke(1.dp, NoxColors.Border),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${index + 1}. ${type.displayName}", color = NoxColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                    val line = when {
                        isLocal -> if (s.localUrl.isBlank()) "No address set" else "Address saved"
                        vm.isInvalid(type) -> "Key was rejected. Paste a new one."
                        hasKey -> "Key saved ${vm.maskedKey(type)}"
                        else -> "No key"
                    }
                    Text(line, color = if (!isLocal && vm.isInvalid(type)) NoxColors.Fat else NoxColors.TextSecondary, fontSize = 12.sp)
                }
                IconButton(onClick = { vm.move(type, -1) }, enabled = index > 0, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move ${type.displayName} up", tint = if (index > 0) NoxColors.TextPrimary else NoxColors.Border)
                }
                IconButton(onClick = { vm.move(type, 1) }, enabled = index < count - 1, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move ${type.displayName} down", tint = if (index < count - 1) NoxColors.TextPrimary else NoxColors.Border)
                }
            }
            if (isLocal) {
                OutlinedTextField(
                    value = url, onValueChange = { url = it }, singleLine = true, colors = noxFieldColors(),
                    label = { Text("Server address, like http://192.168.1.5:1234") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = typedKey, onValueChange = { typedKey = it }, singleLine = true, colors = noxFieldColors(),
                    label = { Text(if (hasKey) "Replace key" else "API key") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth()
                )
            }
            var advanced by remember { mutableStateOf(false) }
            val inUse = s.models[type].orEmpty().ifBlank { type.defaultModel }
            if (isLocal) {
                OutlinedTextField(
                    value = model, onValueChange = { model = it }, singleLine = true, colors = noxFieldColors(),
                    label = { Text("Model name (optional)") }, modifier = Modifier.fillMaxWidth()
                )
            } else if (hasKey) {
                Text("Model: $inUse (chosen automatically)", color = NoxColors.TextSecondary, fontSize = 12.sp)
                TextButton(onClick = { advanced = !advanced }) {
                    Text(if (advanced) "Hide advanced" else "Advanced: choose the model yourself", color = NoxColors.TextSecondary, fontSize = 12.sp)
                }
                if (advanced) {
                    OutlinedTextField(
                        value = model, onValueChange = { model = it }, singleLine = true, colors = noxFieldColors(),
                        label = { Text("Model") }, modifier = Modifier.fillMaxWidth()
                    )
                    val choices = vm.available[type].orEmpty()
                    if (choices.isNotEmpty()) {
                        var open by remember { mutableStateOf(false) }
                        Box {
                            TextButton(onClick = { open = true }) {
                                Text("Pick from ${choices.size} available models", color = NoxColors.Energy, fontSize = 13.sp)
                            }
                            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                choices.forEach { id ->
                                    DropdownMenuItem(
                                        text = { Text(id, color = NoxColors.TextPrimary) },
                                        onClick = { model = id; vm.saveModel(type, id); open = false }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { vm.test(type, typedKey, if (advanced || isLocal) model else "") },
                    enabled = status !is TestStatus.Testing,
                    border = BorderStroke(1.dp, NoxColors.Energy)
                ) { Text(if (isLocal) "Save and check" else if (hasKey && typedKey.isBlank()) "Check again" else "Save and check", color = NoxColors.Energy) }
                if (isLocal) SaveButton { vm.saveLocalUrl(url); vm.saveModel(type, model) }
                if (!isLocal && hasKey) {
                    TextButton(onClick = { vm.saveKey(type, "") }) { Text("Remove", color = NoxColors.Fat) }
                }
            }
            when (status) {
                is TestStatus.Idle -> {
                    val last = vm.lastUse(type)
                    if (last != null && !isLocal) {
                        val (text, good) = when (last.first) {
                            "OK" -> "Last request worked, ${agoText(last.second)}." to true
                            "RATE_LIMIT" -> "Out of free tokens or rate limited (${agoText(last.second)}). Your next provider is used meanwhile." to false
                            else -> "" to true
                        }
                        if (text.isNotEmpty()) Text(text, color = if (good) NoxColors.Protein else NoxColors.Fat, fontSize = 12.sp)
                    }
                }
                is TestStatus.Testing -> Text("Testing...", color = NoxColors.TextSecondary, fontSize = 12.sp)
                is TestStatus.Done -> Text(status.message, color = if (status.ok) NoxColors.Protein else NoxColors.Fat, fontSize = 12.sp)
            }
        }
    }
}

// endregion

// region Reminders, security

@Composable
private fun RemindersSection(vm: SettingsViewModel, s: AppSettings) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Section("Reminders") {
        ToggleRow("Remind me to log meals", s.remindersEnabled) { on ->
            if (on) ensureNotificationPermission()
            vm.setReminders(on, s.reminderTimes)
        }
        if (s.remindersEnabled) {
            s.reminderTimes.forEach { time ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(time, color = NoxColors.TextPrimary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.setReminders(true, s.reminderTimes - time) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove reminder at $time", tint = NoxColors.TextSecondary)
                    }
                }
            }
            SaveButton("Add a time") {
                TimePickerDialog(context, { _, hour, minute ->
                    vm.setReminders(true, s.reminderTimes + String.format(Locale.US, "%02d:%02d", hour, minute))
                }, 12, 0, true).show()
            }
        }
        Note("Reminders are local notifications. Nothing is sent to a server.")
    }
}

@Composable
private fun SecuritySection(vm: SettingsViewModel, s: AppSettings) {
    val context = LocalContext.current
    val lock = LocalLockState.current
    Section("Privacy and security") {
        ToggleRow("Lock the app with fingerprint, face or PIN", s.appLockEnabled) { on ->
            when {
                lock == null -> {}
                !AppLock.isAvailable(context) ->
                    android.widget.Toast.makeText(context, "Set up a screen lock or fingerprint in your phone's settings first.", android.widget.Toast.LENGTH_LONG).show()
                else -> lock.request(if (on) "Confirm to turn on app lock" else "Confirm to turn off app lock") { ok ->
                    if (ok) vm.setAppLock(on)
                }
            }
        }
        Note(
            "What leaves your phone: only the food text you type or say, and photos if you use photo logging, " +
                "sent to the AI provider you chose. The weekly summary sends only averages and counts. " +
                "Your profile, notes, weight and API keys never leave this phone, and backups are only saved where you choose."
        )
    }
}

// endregion

// region Backup and meals

@Composable
private fun BackupSection(vm: SettingsViewModel) {
    val context = LocalContext.current
    var includeKeys by rememberSaveable { mutableStateOf(false) }
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportJson(context.contentResolver, uri, includeKeys)
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(context.contentResolver, uri)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.readBackup(context.contentResolver, uri)
    }
    val today = LocalDate.now().toString()

    Section("Backup") {
        Note("Save a copy of everything to a file you control, or load one back. API keys are left out unless you tick the box.")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = includeKeys, onCheckedChange = { includeKeys = it },
                colors = CheckboxDefaults.colors(checkedColor = NoxColors.Energy, uncheckedColor = NoxColors.TextSecondary, checkmarkColor = NoxColors.Background)
            )
            Text("Include my API keys in the backup file", color = NoxColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
        }
        if (includeKeys) Text("Anyone who gets that file can use your keys. Keep it private.", color = NoxColors.Fat, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SaveButton("Export backup") { exportJson.launch("nox-vis-backup-$today.json") }
            SaveButton("Export CSV") { exportCsv.launch("nox-vis-food-log-$today.csv") }
        }
        SaveButton("Import backup") { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
    }
}

@Composable
private fun ImportDialog(vm: SettingsViewModel, preview: ImportPreview) {
    val p = preview.summary
    var restoreKeys by remember { mutableStateOf(false) }
    val whenText = remember(p.exportedAt) {
        DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.getDefault()).format(Instant.ofEpochMilli(p.exportedAt).atZone(ZoneId.systemDefault()))
    }
    AlertDialog(
        onDismissRequest = vm::cancelImport,
        containerColor = NoxColors.SurfaceRaised,
        title = { Text("Import this backup?", color = NoxColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Made on $whenText", color = NoxColors.TextSecondary, fontSize = 13.sp)
                Text("${p.days} days, ${p.entries} foods, ${p.weights} weights, ${p.savedMeals} saved meals", color = NoxColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                Text("Merge adds what is missing and keeps what you have. Replace wipes this phone's data first.", color = NoxColors.TextSecondary, fontSize = 12.sp)
                if (p.includesApiKeys) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = restoreKeys, onCheckedChange = { restoreKeys = it })
                        Text("Also restore the API keys in this file", color = NoxColors.TextPrimary, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { vm.confirmImport(ImportMode.MERGE, restoreKeys) }) { Text("Merge", color = NoxColors.Energy) }
                TextButton(onClick = { vm.confirmImport(ImportMode.REPLACE, restoreKeys) }) { Text("Replace", color = NoxColors.Fat) }
            }
        },
        dismissButton = { TextButton(onClick = vm::cancelImport) { Text("Cancel", color = NoxColors.TextSecondary) } }
    )
}

@Composable
private fun MealsSection(vm: SettingsViewModel) {
    val meals by vm.savedMeals.collectAsStateWithLifecycle()
    Section("Saved meals") {
        if (meals.isEmpty()) {
            Note("Open a food on Home and tap the bookmark to save it as a meal. Saved meals appear as quick chips on Home.")
        } else {
            meals.forEach { meal ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(meal.name, color = NoxColors.TextPrimary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.deleteMeal(meal) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete saved meal ${meal.name}", tint = NoxColors.TextSecondary)
                    }
                }
            }
        }
    }
}

/** One food database the bundled foods come from. */
private data class DataSource(
    val name: String,
    val by: String,
    val used: String,
    val licence: String,
    val url: String,
    val urlLabel: String
)

private val dataSources = listOf(
    DataSource(
        "Nox Vis starter list",
        "Priyam Rai",
        "About 150 everyday desi foods (roti, dal, rice, chai and more) with household portions such as katori and piece. These are checked by hand and come first, so they win whenever another source lists the same food.",
        "Part of Nox Vis",
        "", ""
    ),
    DataSource(
        "Indian Food Composition Tables 2017 (IFCT 2017)",
        "ICMR-National Institute of Nutrition, Hyderabad (Longvah T, Ananthan R, Bhaskarachary K, Venkaiah K)",
        "About 470 raw Indian foods: calories, protein, carbohydrate, fat and fibre per 100 g of edible portion. Hindi names were added as search words. Read from the ifct2017 data package by Subhajit Sahu.",
        "ifct2017 package: AGPL-3.0-or-later. Original tables: ICMR-NIN.",
        "https://ifct2017.github.io", "ifct2017.github.io"
    ),
    DataSource(
        "Indian Nutrient Databank (INDB), 2024.11 release",
        "Anuvaad Solutions, New Delhi (Vijayakumar A, Dubasi HB, Awasthi A, Jaacks LM)",
        "About 950 cooked Indian dishes and recipes with per 100 g values and typical serving sizes. Reference: Curr Dev Nutr 2024;8(7):103790.",
        "Open access. See the source for its terms.",
        "https://doi.org/10.1016/j.cdnut.2024.103790", "doi.org/10.1016/j.cdnut.2024.103790"
    ),
    DataSource(
        "USDA FoodData Central",
        "U.S. Department of Agriculture, Agricultural Research Service",
        "About 13,000 foods and ingredients: Foundation Foods (three releases, newest used first), SR Legacy (April 2018) and the Survey foods (FNDDS, October 2024). Calories, protein, carbohydrate, fat and fibre per 100 g, plus iron, calcium, sodium, sugar, vitamin B12 and vitamin D where listed.",
        "Public domain (CC0 1.0)",
        "https://fdc.nal.usda.gov", "fdc.nal.usda.gov"
    ),
    DataSource(
        "Indian foods 5000 list",
        "Compiled list supplied as indian_foods_5000.json; the file does not name its author",
        "About 2,500 more foods, the ones not already covered by the sources above, with calories, protein, carbohydrate and fat per 100 g and common serving sizes. This list has no fibre values, so fibre shows as 0 for these foods.",
        "Not stated in the file",
        "", ""
    )
)

/** Thanks and licences for the food data bundled in the app. */
@Composable
private fun CreditsSection(foodCount: String) {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Section("Food data") {
        Note("Nox Vis ships with $foodCount foods that work without internet. They come from the open sources below. When two sources list the same food, the one higher in this list is used. Values are averages and estimates, so your own plate can differ.")
    }
    dataSources.forEach { src ->
        Section(src.name) {
            Text(src.by, color = NoxColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
            Note(src.used)
            Text("Licence: ${src.licence}", color = NoxColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            if (src.url.isNotEmpty()) {
                TextButton(onClick = { runCatching { uriHandler.openUri(src.url) } }) {
                    Text(src.urlLabel, color = NoxColors.Energy, fontSize = 13.sp)
                }
            }
        }
    }
    Section("Thank you") {
        Note("Thank you to everyone who measured, compiled and shared this data openly. Nox Vis is not affiliated with any of these projects. Any mistakes in how the data appears here are ours.")
    }
    }
}

@Composable
private fun AboutSection(foodCount: String) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    Section("About") {
        Text("Nox Vis $version", color = NoxColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
        Note("$foodCount foods built in, available offline.")
        Note("Calorie and nutrient values are estimates and can be off. Nox Vis is not medical advice. Weights are in kilograms and heights in centimetres.")
    }
}

// endregion

/** "just now", "5 min ago", "3 h ago", "2 days ago". */
private fun agoText(at: Long): String {
    val mins = ((System.currentTimeMillis() - at) / 60_000L).coerceAtLeast(0)
    return when {
        mins < 1 -> "just now"
        mins < 60 -> "$mins min ago"
        mins < 60 * 24 -> "${mins / 60} h ago"
        else -> "${mins / (60 * 24)} days ago"
    }
}
