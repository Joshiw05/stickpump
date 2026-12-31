@file:OptIn(ExperimentalComposeUiApi::class)

package de.gymtracker.ui.onboarding

import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.nav.NavMotion
import de.gymtracker.core.i18n.tr
import de.gymtracker.LocalAppGraph
import de.gymtracker.ui.PlatformUi
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Folder
import de.gymtracker.ui.common.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import de.gymtracker.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.core.generator.Experience
import de.gymtracker.core.glossary.GlossaryTerm
import de.gymtracker.core.machines.MotionLibrary
import de.gymtracker.core.machines.Prop
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.ui.common.LabelWithInfo
import de.gymtracker.ui.common.MotionAnimation
import de.gymtracker.ui.nutrition.AppPart
import de.gymtracker.ui.nutrition.NutritionSetupPage
import de.gymtracker.ui.nutrition.NutritionSetupViewModel
import de.gymtracker.ui.plans.label
import kotlinx.datetime.format

/**
 * Erststart: Begrüßung, Sicherung wiederherstellen, App-Teile, Mann/Frau, Trainingsplan, Gesundheitsdienst, Ernährung, Sicherung, fertig.
 * "Überspringen" springt über den aktuellen Schritt; Mann/Frau und die Angaben zur gewählten Ernährung sind Pflicht (siehe [OnboardingFlow]).
 */
@Composable
fun OnboardingScreen(onFinished: () -> Unit, viewModel: OnboardingViewModel = appViewModel(), nutrition: NutritionSetupViewModel = appViewModel()) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var forward by remember { mutableStateOf(true) }
    val sex by viewModel.sex.collectAsState()
    val parts by viewModel.parts.collectAsState()
    val setup by nutrition.form.collectAsState()
    val preview by nutrition.preview.collectAsState()
    val platform = LocalAppGraph.current.platform
    val planForm by viewModel.form.collectAsState()
    val plan by viewModel.plan.collectAsState()
    val pages = OnboardingFlow.pages(parts, platform.hasHealth)
    val current = pages[page.coerceIn(pages.indices)]
    fun go(to: Int) {
        forward = to > page
        page = to.coerceIn(pages.indices)
    }
    fun finish() {
        val done = { viewModel.finish(); onFinished() }
        if (AppPart.NUTRITION in parts) nutrition.finish(done) else done()
    }
    androidx.compose.runtime.LaunchedEffect(current) {
        // Erst hier laden: Der Gesundheitsdienst kann das Gewicht auf der Seite davor geliefert haben.
        if (current == OnboardingPage.NUTRITION_GOAL) nutrition.load()
        if (current == OnboardingPage.NUTRITION_TARGET) nutrition.loadPreview()
    }
    BackHandler(enabled = page > 0) { go(page - 1) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PageDots(page, pages.size, Modifier.weight(1f))
                if (OnboardingFlow.showSkip(current)) TextButton(onClick = { go(page + 1) }) { Text(tr("Überspringen", "Skip")) }
            }
            AnimatedContent(
                targetState = page,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = { NavMotion.step(forward = forward) },
                label = "onboarding-page",
            ) { p ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    val shown = pages[p.coerceIn(pages.indices)]
                    when (shown) {
                        OnboardingPage.LANGUAGE -> LanguagePage()
                        OnboardingPage.WELCOME -> WelcomePage(platform)
                        OnboardingPage.RESTORE -> if (platform.hasBackupFolder) RestorePage() else RestoreFilePage()
                        OnboardingPage.HEALTH -> HealthPage(viewModel)
                        OnboardingPage.BACKUP -> if (platform.hasBackupFolder) BackupPage() else BackupByHandPage()
                        OnboardingPage.PARTS -> PartsPage(parts, viewModel::togglePart)
                        OnboardingPage.ABOUT -> AboutPage(viewModel, onSex = { viewModel.setSex(it); nutrition.setSex(it) })
                        OnboardingPage.PLAN -> PlanPage(viewModel)
                        OnboardingPage.DONE -> DonePage(viewModel, parts)
                        OnboardingPage.NUTRITION_GOAL, OnboardingPage.NUTRITION_BODY, OnboardingPage.NUTRITION_ACTIVITY, OnboardingPage.NUTRITION_TARGET ->
                            setup?.let { NutritionSetupPage(shown.nutrition!!, it, preview, nutrition::update) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (page > 0) OutlinedButton(onClick = { go(page - 1) }, modifier = Modifier.weight(1f)) { Text(tr("Zurück", "Back")) }
                // Auf der Plan-Seite legt derselbe Knopf erst den Plan an und führt danach weiter.
                val create = current == OnboardingPage.PLAN && plan !is PlanState.Created
                Button(
                    onClick = { if (create) viewModel.createPlan() else if (current.isLast) finish() else go(page + 1) },
                    enabled = if (create) planForm.ready && plan != PlanState.Busy
                    else current.nutrition?.canAdvance(setup, preview) ?: OnboardingFlow.canAdvance(current, sexChosen = sex != null),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        when {
                            create && plan is PlanState.Failed -> tr("Nochmal versuchen", "Try again")
                            create -> when (planForm.mode) {
                                PlanMode.TEMPLATE -> if (planForm.ready) tr("Vorlage übernehmen", "Use template") else tr("Vorlage wählen", "Choose template")
                                PlanMode.CUSTOM -> tr("Leeren Plan anlegen", "Create empty plan")
                                PlanMode.GENERATE -> tr("Plan erstellen", "Create plan")
                            }
                            current.isLast -> tr("Los geht's", "Let's go")
                            else -> tr("Weiter", "Continue")
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun PageDots(page: Int, count: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val active = i == page
            val width by animateDpAsState(if (active) 22.dp else 8.dp, spring(dampingRatio = 0.7f), label = "dot-width")
            val color by animateColorAsState(
                if (i <= page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                label = "dot-color",
            )
            Box(Modifier.height(8.dp).width(width).background(color, CircleShape))
        }
    }
}

@Composable
private fun LanguagePage() {
    Text(tr("Sprache / Language", "Sprache / Language"), style = MaterialTheme.typography.headlineMedium)
    Text(
        tr("Vorausgewählt nach der Sprache deines Geräts. Du kannst sie später in den Einstellungen ändern.", "Preselected from your device language. You can change it later in Settings."),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    de.gymtracker.ui.settings.LanguageChoice()
}

@Composable
private fun WelcomePage(platform: PlatformUi) {
    val spec = remember { MotionLibrary.all.getValue("squat").copy(prop = Prop.BARBELL) }
    Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
        MotionAnimation(spec, Modifier.size(220.dp), animate = true, boxed = false, contentDescription = tr("Strichmännchen bei der Kniebeuge", "Stick figure doing a squat"))
    }
    Text(tr("Willkommen bei Stickpump", "Welcome to Stickpump"), style = MaterialTheme.typography.headlineMedium)
    Text(
        tr("Dein privates Tagebuch für Krafttraining und Ernährung. Alles bleibt auf deinem Gerät, ohne Konto und ohne Cloud-Zwang.", "Your private log for strength training and nutrition. Everything stays on your device, with no account and no cloud required."),
        style = MaterialTheme.typography.bodyLarge,
    )
    Text(
        tr("In wenigen kurzen Schritten richten wir ein: Training und Ernährung, wie du magst, ", "In a few short steps we set up: training and nutrition as you like, ") +
            (if (platform.hasHealth) tr("die Verbindung zu ${platform.healthService} ", "the connection to ${platform.healthService} ") else "") +
            tr("und eine Sicherung deiner Daten. Hast du Stickpump schon benutzt, holst du im nächsten Schritt deine letzte Sicherung zurück.", "and a backup of your data. If you have used Stickpump before, you can bring back your last backup in the next step."),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun PartsPage(parts: Set<AppPart>, onToggle: (AppPart) -> Unit) {
    Text(tr("Was möchtest du einrichten?", "What do you want to set up?"), style = MaterialTheme.typography.headlineSmall)
    Text(
        tr("Was du jetzt weglässt, richtest du beim ersten Wechsel dorthin ein.", "Whatever you skip now, you set up the first time you switch there."),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ChoiceCard("Workout", tr("Pläne, Training und Kraft-Levels", "Plans, workouts and strength levels"), AppPart.WORKOUT in parts, { onToggle(AppPart.WORKOUT) }, icon = AppPart.WORKOUT.icon)
    ChoiceCard(tr("Ernährung", "Nutrition"), tr("Kalorien, Makros und Coach Floribär", "Calories, macros and Coach Floribär"), AppPart.NUTRITION in parts, { onToggle(AppPart.NUTRITION) }, icon = AppPart.NUTRITION.icon)
}

@Composable
private fun AboutPage(viewModel: OnboardingViewModel, onSex: (de.gymtracker.core.stats.Sex) -> Unit) {
    val sex by viewModel.sex.collectAsState()
    Text(tr("Über dich", "About you"), style = MaterialTheme.typography.headlineSmall)
    Text(
        tr("Damit die Kraft-Levels passend eingeordnet werden und die Körperkarte die richtige Figur zeigt.", "So your strength levels are rated correctly and the body map shows the right figure."),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(de.gymtracker.core.stats.Sex.MALE to tr("Mann", "Male"), de.gymtracker.core.stats.Sex.FEMALE to tr("Frau", "Female")).forEach { (value, label) ->
            ChoiceCard(
                title = label,
                text = null,
                selected = sex == value,
                onClick = { onSex(value) },
                modifier = Modifier.weight(1f),
            )
        }
    }
    Text(
        if (sex == null) tr("Bitte wähle eins aus, damit es weitergeht. Lässt sich später im Tab Levels unter „Referenz“ ändern.", "Please choose one to continue. You can change it later in the Levels tab under “Reference”.")
        else tr("Lässt sich später im Tab Levels unter „Referenz“ ändern.", "You can change it later in the Levels tab under “Reference”."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanPage(viewModel: OnboardingViewModel) {
    val form by viewModel.form.collectAsState()
    val plan by viewModel.plan.collectAsState()
    Text(tr("Dein Trainingsplan", "Your training plan"), style = MaterialTheme.typography.headlineSmall)
    Text(
        tr("Du kannst ihn danach jederzeit frei bearbeiten.", "You can edit it freely afterwards."),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    de.gymtracker.ui.common.SegmentedRow(PlanMode.entries.map { it.label }, form.mode.ordinal, { i -> viewModel.update { it.copy(mode = PlanMode.entries[i]) } })
    Text(form.mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    when (form.mode) {
        PlanMode.TEMPLATE -> {
            de.gymtracker.core.program.ProgramTemplates.SORTED.forEach { t ->
                ChoiceCard(
                    title = t.name,
                    text = tr("${t.level.label} · ${t.daysPerWeek} Tage pro Woche\n${t.description}", "${t.level.label} · ${t.daysPerWeek} days per week\n${t.description}"),
                    selected = form.templateId == t.id,
                    onClick = { viewModel.update { it.copy(templateId = t.id) } },
                )
            }
        }
        PlanMode.CUSTOM -> {
            Text(
                tr("Es wird ein leerer Plan „${OnboardingViewModel.CUSTOM_NAME}“ angelegt. Nach der Einrichtung öffnet sich der Plan-Editor, dort fügst du Tage und Übungen hinzu.", "An empty plan “${OnboardingViewModel.CUSTOM_NAME}” is created. After setup the plan editor opens, where you add days and exercises."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppCard(Modifier.fillMaxWidth()) { GoalChoice(form.goal) { g -> viewModel.update { it.copy(goal = g) } } }
        }
        PlanMode.GENERATE -> {
            AppCard(Modifier.fillMaxWidth()) {
                LabelWithInfo(tr("Erfahrung", "Experience"), GlossaryTerm.EXPERIENCE)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Experience.entries.forEach { e ->
                        de.gymtracker.ui.common.StickFilterChip(selected = form.experience == e, onClick = { viewModel.update { it.copy(experience = e) } }, label = { Text(e.label) })
                    }
                }
                Text(form.experience.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AppCard(Modifier.fillMaxWidth()) { GoalChoice(form.goal) { g -> viewModel.update { it.copy(goal = g) } } }
            AppCard(Modifier.fillMaxWidth()) {
                LabelWithInfo(tr("Trainingstage pro Woche", "Training days per week"), GlossaryTerm.SPLIT)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (2..6).forEach { d -> de.gymtracker.ui.common.StickFilterChip(selected = form.days == d, onClick = { viewModel.update { it.copy(days = d) } }, label = { Text("$d") }) }
                }
                Text(tr("Dauer pro Training", "Duration per workout"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(45, 60, 75, 90).forEach { m ->
                        de.gymtracker.ui.common.StickFilterChip(selected = form.minutes == m, onClick = { viewModel.update { it.copy(minutes = m) } }, label = { Text(tr("$m min", "$m min")) })
                    }
                }
            }
            var focusOpen by rememberSaveable { mutableStateOf(false) }
            AppCard(Modifier.fillMaxWidth(), onClick = { focusOpen = !focusOpen }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        LabelWithInfo(tr("Fokus-Muskeln", "Focus muscles"), GlossaryTerm.FOCUS)
                        Text(
                            form.focus.joinToString { it.label }.ifEmpty { tr("Keine · optional, bis zu ${OnboardingPlanForm.MAX_FOCUS}", "None · optional, up to ${OnboardingPlanForm.MAX_FOCUS}") },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    de.gymtracker.ui.common.RevealArrow(focusOpen, null)
                }
                de.gymtracker.ui.common.Reveal(focusOpen) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        de.gymtracker.core.model.Muscle.entries.filter { it != de.gymtracker.core.model.Muscle.NECK }.forEach { m ->
                            de.gymtracker.ui.common.StickFilterChip(
                                selected = m in form.focus,
                                enabled = m in form.focus || form.focus.size < OnboardingPlanForm.MAX_FOCUS,
                                onClick = { viewModel.update { it.copy(focus = if (m in it.focus) it.focus - m else it.focus + m) } },
                                label = { Text(m.label) },
                            )
                        }
                    }
                }
            }
        }
    }
    when (val p = plan) {
        PlanState.Idle -> {}
        PlanState.Busy -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is PlanState.Created -> Done(
            if (p.openBuilder) tr("Plan „${p.name}“ angelegt. Der Editor öffnet sich nach der Einrichtung.", "Plan “${p.name}” created. The editor opens after setup.") else tr("Plan „${p.name}“ erstellt und aktiviert.", "Plan “${p.name}” created and activated."),
        )
        is PlanState.Failed -> Text(p.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalChoice(goal: ProgramGoal, onSelect: (ProgramGoal) -> Unit) {
    LabelWithInfo(tr("Ziel", "Goal"), goalTerm(goal))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ProgramGoal.entries.forEach { g ->
            de.gymtracker.ui.common.StickFilterChip(selected = goal == g, onClick = { onSelect(g) }, label = { Text(g.label()) })
        }
    }
}

/** Gefüllte Auswahlkarte, mit Rahmen in der Akzentfarbe, wenn gewählt. */
@Composable
internal fun ChoiceCard(title: String, text: String?, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), icon: ImageVector? = null) {
    val border by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
        label = "choice-border",
    )
    androidx.compose.material3.Card(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = androidx.compose.foundation.BorderStroke(2.dp, border),
    ) {
        de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (text != null) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (selected) Icon(Icons.Filled.CheckCircle, contentDescription = tr("gewählt", "selected"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

private fun goalTerm(goal: ProgramGoal) = when (goal) {
    ProgramGoal.STRENGTH -> GlossaryTerm.STRENGTH
    ProgramGoal.HYPERTROPHY -> GlossaryTerm.HYPERTROPHY
    ProgramGoal.POWERBUILDING -> GlossaryTerm.POWERBUILDING
}

@Composable
private fun DonePage(viewModel: OnboardingViewModel, parts: Set<AppPart>) {
    val plan by viewModel.plan.collectAsState()
    var shown by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown = true }
    Spacer(Modifier.height(24.dp))
    AnimatedVisibility(shown, enter = fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.6f, animationSpec = spring(dampingRatio = 0.5f))) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(96.dp))
        }
    }
    Text(tr("Alles bereit", "All set"), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(
        if (AppPart.WORKOUT !in parts) tr("Dein Tagesziel steht. Tippe auf das Plus unten, um dein erstes Essen einzutragen.", "Your daily target is set. Tap the plus below to log your first meal.")
        else if ((plan as? PlanState.Created)?.openBuilder == true) tr("Gleich öffnet sich dein leerer Plan im Editor. Füge dort Tage und Übungen hinzu.", "Your empty plan opens in the editor next. Add days and exercises there.")
        else if (plan is PlanState.Created) tr("Dein Plan wartet auf der Startseite. Tippe auf das Plus unten, um dein erstes Training zu starten.", "Your plan is waiting on the home screen. Tap the plus below to start your first workout.")
        else tr("Einen Plan kannst du jederzeit unter „Pläne“ erstellen oder aus einer Vorlage wählen.", "You can create a plan any time under “Plans” or pick one from a template."),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun IconHeader(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
fun OptionCard(icon: ImageVector, title: String, text: String, action: String, onAction: () -> Unit, done: String? = null) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        de.gymtracker.ui.common.Nested(22.dp, 16.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (done != null) Done(done)
                OutlinedButton(onClick = onAction) { Text(action) }
            }
        }
    }
}

@Composable
fun Done(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
