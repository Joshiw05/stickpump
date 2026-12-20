package de.gymtracker.ui.onboarding

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import de.gymtracker.core.generator.Experience
import de.gymtracker.core.glossary.GlossaryTerm
import de.gymtracker.core.machines.MotionLibrary
import de.gymtracker.core.machines.Prop
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.ui.common.LabelWithInfo
import de.gymtracker.ui.common.MotionAnimation
import de.gymtracker.ui.plans.label
import de.gymtracker.ui.settings.AutoBackupViewModel
import de.gymtracker.ui.settings.HealthSetupResult
import de.gymtracker.ui.settings.rememberHealthConnectSetup

private const val PAGES = 6

/** Erststart: Begrüßung, Mann/Frau, Trainingsplan, Health Connect, Sicherung, fertig. Jeder Schritt lässt sich überspringen. */
@Composable
fun OnboardingScreen(onFinished: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var forward by remember { mutableStateOf(true) }
    fun go(to: Int) {
        forward = to > page
        page = to.coerceIn(0, PAGES - 1)
    }
    fun finish() {
        viewModel.finish()
        onFinished()
    }
    BackHandler(enabled = page > 0) { go(page - 1) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PageDots(page, Modifier.weight(1f))
                if (page < PAGES - 1) TextButton(onClick = { finish() }) { Text("Überspringen") }
            }
            AnimatedContent(
                targetState = page,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally { it * dir / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir / 3 } + fadeOut())
                },
                label = "onboarding-page",
            ) { p ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (p) {
                        0 -> WelcomePage()
                        1 -> AboutPage(viewModel)
                        2 -> PlanPage(viewModel)
                        3 -> HealthPage(viewModel)
                        4 -> BackupPage()
                        else -> DonePage(viewModel)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (page > 0) OutlinedButton(onClick = { go(page - 1) }, modifier = Modifier.weight(1f)) { Text("Zurück") }
                Button(
                    onClick = { if (page == PAGES - 1) finish() else go(page + 1) },
                    modifier = Modifier.weight(1f),
                ) { Text(if (page == PAGES - 1) "Los geht's" else "Weiter") }
            }
        }
    }
}

@Composable
private fun PageDots(page: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(PAGES) { i ->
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
private fun WelcomePage() {
    val spec = remember { MotionLibrary.all.getValue("squat").copy(prop = Prop.BARBELL) }
    Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
        MotionAnimation(spec, Modifier.size(220.dp), animate = true, contentDescription = "Strichmännchen bei der Kniebeuge")
    }
    Text("Willkommen bei Stickpump", style = MaterialTheme.typography.headlineMedium)
    Text(
        "Dein privates Trainingstagebuch für Kraft und Muskelaufbau. Alles bleibt auf deinem Gerät, ohne Konto und ohne Cloud-Zwang.",
        style = MaterialTheme.typography.bodyLarge,
    )
    Text(
        "In wenigen kurzen Schritten richten wir ein: ein paar Angaben zu dir, einen Trainingsplan, die Verbindung zu Health Connect und eine Sicherung deiner Daten. " +
            "Alles lässt sich überspringen und später in den Einstellungen ändern.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun AboutPage(viewModel: OnboardingViewModel) {
    val sex by viewModel.sex.collectAsState()
    Text("Über dich", style = MaterialTheme.typography.headlineSmall)
    Text(
        "Damit die Kraft-Levels passend eingeordnet werden und die Körperkarte die richtige Figur zeigt.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(de.gymtracker.core.stats.Sex.MALE to "Mann", de.gymtracker.core.stats.Sex.FEMALE to "Frau").forEach { (value, label) ->
            ChoiceCard(
                title = label,
                text = null,
                selected = sex == value,
                onClick = { viewModel.setSex(value) },
                modifier = Modifier.weight(1f),
            )
        }
    }
    Text(
        "Lässt sich später im Tab Levels unter „Referenz“ ändern.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanPage(viewModel: OnboardingViewModel) {
    val form by viewModel.form.collectAsState()
    val plan by viewModel.plan.collectAsState()
    Text("Dein Trainingsplan", style = MaterialTheme.typography.headlineSmall)
    Text(
        "Wie soll dein erster Plan entstehen? Du kannst ihn danach jederzeit frei bearbeiten.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    PlanMode.entries.forEach { m ->
        ChoiceCard(m.label, m.description, selected = form.mode == m, onClick = { viewModel.update { it.copy(mode = m) } })
    }
    when (form.mode) {
        PlanMode.TEMPLATE -> {
            Text("Vorlage", style = MaterialTheme.typography.titleSmall)
            de.gymtracker.core.program.ProgramTemplates.ALL.forEach { t ->
                ChoiceCard(
                    title = t.name,
                    text = "${t.level.label} · ${t.daysPerWeek} Tage pro Woche\n${t.description}",
                    selected = form.templateId == t.id,
                    onClick = { viewModel.update { it.copy(templateId = t.id) } },
                )
            }
        }
        PlanMode.CUSTOM -> {
            Text(
                "Es wird ein leerer Plan „${OnboardingViewModel.CUSTOM_NAME}“ angelegt. Nach der Einrichtung öffnet sich der Plan-Editor, dort fügst du Tage und Übungen hinzu.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LabelWithInfo("Ziel", goalTerm(form.goal))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgramGoal.entries.forEach { g ->
                    FilterChip(selected = form.goal == g, onClick = { viewModel.update { it.copy(goal = g) } }, label = { Text(g.label()) })
                }
            }
        }
        PlanMode.GENERATE -> {
            LabelWithInfo("Erfahrung", GlossaryTerm.EXPERIENCE)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Experience.entries.forEach { e ->
                    FilterChip(selected = form.experience == e, onClick = { viewModel.update { it.copy(experience = e) } }, label = { Text(e.label) })
                }
            }
            Text(form.experience.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LabelWithInfo("Ziel", goalTerm(form.goal))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgramGoal.entries.forEach { g ->
                    FilterChip(selected = form.goal == g, onClick = { viewModel.update { it.copy(goal = g) } }, label = { Text(g.label()) })
                }
            }
            LabelWithInfo("Trainingstage pro Woche", GlossaryTerm.SPLIT)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (2..6).forEach { d -> FilterChip(selected = form.days == d, onClick = { viewModel.update { it.copy(days = d) } }, label = { Text("$d") }) }
            }
            Text("Dauer pro Training", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(45, 60, 75, 90).forEach { m ->
                    FilterChip(selected = form.minutes == m, onClick = { viewModel.update { it.copy(minutes = m) } }, label = { Text("$m min") })
                }
            }
            LabelWithInfo("Fokus-Muskeln (optional, bis zu ${OnboardingPlanForm.MAX_FOCUS})", GlossaryTerm.FOCUS)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                de.gymtracker.core.model.Muscle.entries.filter { it != de.gymtracker.core.model.Muscle.NECK }.forEach { m ->
                    FilterChip(
                        selected = m in form.focus,
                        enabled = m in form.focus || form.focus.size < OnboardingPlanForm.MAX_FOCUS,
                        onClick = { viewModel.update { it.copy(focus = if (m in it.focus) it.focus - m else it.focus + m) } },
                        label = { Text(m.label) },
                    )
                }
            }
        }
    }
    when (val p = plan) {
        PlanState.Idle -> Button(onClick = { viewModel.createPlan() }, enabled = form.ready, modifier = Modifier.fillMaxWidth()) {
            Text(
                when (form.mode) {
                    PlanMode.TEMPLATE -> if (form.ready) "Vorlage übernehmen" else "Vorlage wählen"
                    PlanMode.CUSTOM -> "Leeren Plan anlegen"
                    PlanMode.GENERATE -> "Plan erstellen"
                },
            )
        }
        PlanState.Busy -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is PlanState.Created -> Done(
            if (p.openBuilder) "Plan „${p.name}“ angelegt. Der Editor öffnet sich nach der Einrichtung." else "Plan „${p.name}“ erstellt und aktiviert.",
        )
        is PlanState.Failed -> {
            Text(p.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Button(onClick = { viewModel.createPlan() }) { Text("Nochmal versuchen") }
        }
    }
}

/** Auswahlkarte mit Rahmen in der Akzentfarbe, wenn gewählt. */
@Composable
private fun ChoiceCard(title: String, text: String?, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    val border by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        label = "choice-border",
    )
    androidx.compose.material3.OutlinedCard(
        onClick = onClick,
        modifier = modifier,
        border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, border),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (text != null) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected) Icon(Icons.Filled.CheckCircle, contentDescription = "gewählt", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
    }
}

private fun goalTerm(goal: ProgramGoal) = when (goal) {
    ProgramGoal.STRENGTH -> GlossaryTerm.STRENGTH
    ProgramGoal.HYPERTROPHY -> GlossaryTerm.HYPERTROPHY
    ProgramGoal.POWERBUILDING -> GlossaryTerm.POWERBUILDING
}

@Composable
private fun HealthPage(viewModel: OnboardingViewModel) {
    val result by viewModel.health.collectAsState()
    val setup = rememberHealthConnectSetup(onResult = viewModel::onHealthResult)
    IconHeader(Icons.Outlined.Favorite, "Health Connect")
    Text(
        "Mit Health Connect übernimmt Stickpump dein Körpergewicht und deinen Körperfettanteil aus anderen Apps (z. B. Waage) " +
            "und trägt deine Trainings als Krafttraining ein.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        "Du entscheidest im nächsten Dialog, was erlaubt ist. Die Daten bleiben auf deinem Gerät.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    when {
        result == null -> Button(onClick = setup, modifier = Modifier.fillMaxWidth()) { Text("Mit Health Connect verbinden") }
        result?.available == false -> Text(
            "Health Connect ist auf diesem Gerät nicht verfügbar. Du kannst es später aus dem Play Store installieren und in den Einstellungen verbinden.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        else -> {
            val r = result!!
            if (!r.readGranted && !r.writeGranted) {
                Text("Keine Berechtigung erteilt. Du kannst das später in den Einstellungen nachholen.", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = setup) { Text("Erneut fragen") }
            } else {
                if (r.readGranted) Done("Körperdaten werden übernommen.")
                if (r.writeGranted) Done("Trainings werden in Health Connect eingetragen.")
            }
        }
    }
}

@Composable
private fun BackupPage(backup: AutoBackupViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val config by backup.config.collectAsState()
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) backup.setFolder(uri)
    }
    IconHeader(Icons.Outlined.CloudUpload, "Sicherung")
    Text(
        "Damit beim Handywechsel oder Verlust nichts verloren geht, kannst du deine Daten sichern. Beide Wege lassen sich kombinieren.",
        style = MaterialTheme.typography.bodyMedium,
    )
    OptionCard(
        icon = Icons.Outlined.CloudUpload,
        title = "Google-Konto (Android-Sicherung)",
        text = "Android sichert Pläne, Trainings und Einstellungen automatisch in deinem Google-Konto, wenn die Gerätesicherung eingeschaltet ist " +
            "(etwa einmal täglich, wenn das Handy lädt und im WLAN ist). Nach einer Neuinstallation oder auf einem neuen Handy fragt Stickpump beim Start, " +
            "ob die gefundenen Daten übernommen werden sollen. Prüfe in den Einstellungen unter Google › Sicherung, ob sie aktiv ist.",
        action = "Sicherungs-Einstellungen öffnen",
        onAction = { openBackupSettings(context) },
    )
    OptionCard(
        icon = Icons.Outlined.Folder,
        title = "Eigener Speicherort",
        text = "Regelmäßige Sicherungsdatei in einem Ordner deiner Wahl, z. B. Google Drive, Nextcloud, OneDrive oder ein USB-Speicher. " +
            "Welche Anbieter erscheinen, hängt von den installierten Apps ab.",
        action = if (config.folderUri == null) "Ordner wählen" else "Anderen Ordner wählen",
        onAction = { pickFolder.launch(null) },
        done = config.folderLabel?.let { "Sicherung täglich nach „$it“." },
    )
}

/** Öffnet die Android-Sicherungseinstellungen; je nach Hersteller heißen sie anders, daher mit Rückfallebenen. */
private fun openBackupSettings(context: Context) {
    val intents = listOf(
        Intent("android.settings.BACKUP_AND_RESET_SETTINGS"),
        Intent(Settings.ACTION_PRIVACY_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    for (i in intents) {
        try {
            context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
            // nächste Variante
        } catch (_: SecurityException) {
            // nächste Variante
        }
    }
}

@Composable
private fun DonePage(viewModel: OnboardingViewModel) {
    val plan by viewModel.plan.collectAsState()
    var shown by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown = true }
    Spacer(Modifier.height(24.dp))
    AnimatedVisibility(shown, enter = fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.6f, animationSpec = spring(dampingRatio = 0.5f))) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(96.dp))
        }
    }
    Text("Alles bereit", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(
        if ((plan as? PlanState.Created)?.openBuilder == true) "Gleich öffnet sich dein leerer Plan im Editor. Füge dort Tage und Übungen hinzu."
        else if (plan is PlanState.Created) "Dein Plan wartet auf der Startseite. Tippe auf das Plus unten, um dein erstes Training zu starten."
        else "Einen Plan kannst du jederzeit unter „Pläne“ erstellen oder aus einer Vorlage wählen.",
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun IconHeader(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun OptionCard(icon: ImageVector, title: String, text: String, action: String, onAction: () -> Unit, done: String? = null) {
    ElevatedCard(Modifier.fillMaxWidth()) {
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

@Composable
private fun Done(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Suppress("unused")
private fun HealthSetupResult.summary() = "available=$available read=$readGranted write=$writeGranted"
