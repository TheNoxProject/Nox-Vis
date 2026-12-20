package com.noxproject.noxdiet.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noxproject.noxdiet.data.prefs.ActivityLevel
import com.noxproject.noxdiet.data.prefs.CookingStyle
import com.noxproject.noxdiet.data.prefs.Goal
import com.noxproject.noxdiet.data.prefs.ProviderType
import com.noxproject.noxdiet.data.prefs.Sex
import com.noxproject.noxdiet.noxContainer
import com.noxproject.noxdiet.ui.NoxViewModelFactory
import com.noxproject.noxdiet.ui.components.DeveloperCreditFooter
import com.noxproject.noxdiet.ui.theme.NoxColors

private val stepTitles = listOf("About you", "Activity and cooking", "Your daily targets", "AI helper (optional)", "All set")

@Composable
fun OnboardingScreen() {
    val container = LocalContext.current.noxContainer()
    val vm = viewModel<OnboardingViewModel>(factory = remember { NoxViewModelFactory { OnboardingViewModel(container) } })

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NoxColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Step ${vm.step + 1} of ${OnboardingViewModel.LAST_STEP + 1}", color = NoxColors.TextSecondary, style = MaterialTheme.typography.labelLarge)
            Text(stepTitles[vm.step], color = NoxColors.TextPrimary, style = MaterialTheme.typography.headlineMedium)

            when (vm.step) {
                0 -> ProfileStep(vm)
                1 -> ActivityStep(vm)
                2 -> TargetsStep(vm)
                3 -> AiStep(vm)
                else -> FinishStep()
            }
            vm.error?.let { Text(it, color = NoxColors.Fat, style = MaterialTheme.typography.bodyMedium) }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (vm.step > 0) {
                OutlinedButton(onClick = vm::back, border = BorderStroke(1.dp, NoxColors.Border)) {
                    Text("Back", color = NoxColors.TextSecondary)
                }
            }
            Spacer(Modifier.weight(1f))
            if (vm.step in 1..3) {
                TextButton(onClick = vm::skip) { Text("Skip", color = NoxColors.TextSecondary) }
            }
            if (vm.step < OnboardingViewModel.LAST_STEP) {
                Button(onClick = vm::next, colors = primaryButtonColors()) { Text("Next") }
            } else {
                Button(onClick = vm::finish, enabled = !vm.saving, colors = primaryButtonColors()) { Text("Start tracking") }
            }
        }
        if (vm.step == OnboardingViewModel.LAST_STEP) DeveloperCreditFooter()
    }
}

@Composable
private fun primaryButtonColors() = ButtonDefaults.buttonColors(
    containerColor = NoxColors.Energy,
    contentColor = NoxColors.Background,
    disabledContainerColor = NoxColors.SurfaceRaised,
    disabledContentColor = NoxColors.TextSecondary
)

@Composable
internal fun noxFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = NoxColors.TextPrimary,
    unfocusedTextColor = NoxColors.TextPrimary,
    focusedBorderColor = NoxColors.Energy,
    unfocusedBorderColor = NoxColors.Border,
    focusedLabelColor = NoxColors.Energy,
    unfocusedLabelColor = NoxColors.TextSecondary,
    cursorColor = NoxColors.Energy,
    focusedContainerColor = NoxColors.Surface,
    unfocusedContainerColor = NoxColors.Surface
)

@Composable
private fun ProfileStep(vm: OnboardingViewModel) {
    val f = vm.form
    Text("Used only on this phone to calculate your targets. It is never sent to an AI.", color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
    LabeledField("Name (optional)", f.name, KeyboardType.Text) { vm.updateForm(f.copy(name = it)) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledField("Age", f.age, KeyboardType.Number, Modifier.weight(1f)) { vm.updateForm(f.copy(age = it.filter(Char::isDigit).take(3))) }
        LabeledField("Height (cm)", f.heightCm, KeyboardType.Decimal, Modifier.weight(1f)) { vm.updateForm(f.copy(heightCm = it.take(5))) }
        LabeledField("Weight (kg)", f.weightKg, KeyboardType.Decimal, Modifier.weight(1f)) { vm.updateForm(f.copy(weightKg = it.take(5))) }
    }
    Label("Sex (for the calorie formula)")
    ChipRow(listOf(Sex.MALE to "Male", Sex.FEMALE to "Female", Sex.OTHER to "Other"), f.sex) { vm.updateForm(f.copy(sex = it)) }
    Label("Goal")
    ChipRow(listOf(Goal.LOSS to "Lose weight", Goal.MAINTAIN to "Maintain", Goal.GAIN to "Gain weight"), f.goal) { vm.updateForm(f.copy(goal = it)) }
}

@Composable
private fun ActivityStep(vm: OnboardingViewModel) {
    val f = vm.form
    Label("How active are you on a normal week?")
    ChipRow(
        listOf(
            ActivityLevel.SEDENTARY to "Mostly sitting",
            ActivityLevel.LIGHT to "Light (1 to 3 workouts)",
            ActivityLevel.MODERATE to "Moderate (3 to 5)",
            ActivityLevel.ACTIVE to "Very active (6 to 7)"
        ),
        f.activity
    ) { vm.updateForm(f.copy(activity = it)) }
    Label("How is your food usually cooked?")
    ChipRow(
        listOf(CookingStyle.LOW_OIL to "Very little oil", CookingStyle.NORMAL to "Normal home cooking", CookingStyle.RESTAURANT to "Restaurant style, rich"),
        f.cooking
    ) { vm.updateForm(f.copy(cooking = it)) }
    Text("This helps the AI guess oil and ghee in your dishes.", color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun TargetsStep(vm: OnboardingViewModel) {
    val t = vm.targets
    Text("Calculated from your details. Change any number you like.", color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
    LabeledField("Calories (kcal)", t.kcal, KeyboardType.Number) { vm.updateTargets(t.copy(kcal = it.filter(Char::isDigit).take(5))) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledField("Protein (g)", t.protein, KeyboardType.Number, Modifier.weight(1f)) { vm.updateTargets(t.copy(protein = it.filter(Char::isDigit).take(4))) }
        LabeledField("Carbs (g)", t.carbs, KeyboardType.Number, Modifier.weight(1f)) { vm.updateTargets(t.copy(carbs = it.filter(Char::isDigit).take(4))) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledField("Fat (g)", t.fat, KeyboardType.Number, Modifier.weight(1f)) { vm.updateTargets(t.copy(fat = it.filter(Char::isDigit).take(4))) }
        LabeledField("Fiber (g)", t.fiber, KeyboardType.Number, Modifier.weight(1f)) { vm.updateTargets(t.copy(fiber = it.filter(Char::isDigit).take(4))) }
    }
    Text("Estimates are approximate and this is not medical advice.", color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun AiStep(vm: OnboardingViewModel) {
    Text(
        "The app works without any key for common foods. Add one to log anything by typing or speaking. " +
            "Only the food text you type or say (and photos, if you use photo logging) is sent to the provider you choose.",
        color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium
    )
    listOf(ProviderType.GEMINI, ProviderType.OPENAI, ProviderType.CLAUDE, ProviderType.GROQ, ProviderType.MISTRAL, ProviderType.OPENROUTER).forEach { type ->
        ProviderField(vm, type, secret = true, label = "${type.displayName} API key")
    }
    ProviderField(vm, ProviderType.LOCAL, secret = false, label = "Local LLM address (optional), e.g. http://192.168.1.5:1234")
    Text("You can change the order and models later in Settings.", color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun ProviderField(vm: OnboardingViewModel, type: ProviderType, secret: Boolean, label: String) {
    val value = if (type == ProviderType.LOCAL) vm.localUrl else vm.keys[type].orEmpty()
    val status = vm.tests[type] ?: TestStatus.Idle
    OutlinedTextField(
        value = value,
        onValueChange = { if (type == ProviderType.LOCAL) vm.updateLocalUrl(it) else vm.setKey(type, it) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else KeyboardType.Uri),
        colors = noxFieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        OutlinedButton(
            onClick = { vm.test(type) },
            enabled = value.isNotBlank() && status !is TestStatus.Testing,
            border = BorderStroke(1.dp, NoxColors.Border)
        ) { Text("Test", color = NoxColors.TextPrimary) }
        when (status) {
            is TestStatus.Idle -> {}
            is TestStatus.Testing -> Text("Testing...", color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            is TestStatus.Done -> Text(status.message, color = if (status.ok) NoxColors.Protein else NoxColors.Fat, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun FinishStep() {
    Text("You are ready.", color = NoxColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
    Text(
        "Type or say what you ate, like \"2 roti with dal tadka\" or \"ek katori rice\". " +
            "Common foods are found offline. Everything else goes to the AI helper you chose.",
        color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium
    )
    Text("Nox Vis gives estimates, not medical advice.", color = NoxColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Label(text: String) {
    Text(text, color = NoxColors.TextSecondary, style = MaterialTheme.typography.labelLarge)
}

@Composable
internal fun LabeledField(
    label: String,
    value: String,
    type: KeyboardType,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        colors = noxFieldColors(),
        modifier = modifier.fillMaxWidth()
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun <T> ChipRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (value, text) ->
            FilterChip(
                selected = value == selected,
                onClick = { onSelect(value) },
                label = { Text(text) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NoxColors.EnergyDeep,
                    selectedLabelColor = NoxColors.Background,
                    containerColor = NoxColors.Surface,
                    labelColor = NoxColors.TextPrimary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = value == selected,
                    borderColor = NoxColors.Border,
                    selectedBorderColor = NoxColors.EnergyDeep
                )
            )
        }
    }
}
