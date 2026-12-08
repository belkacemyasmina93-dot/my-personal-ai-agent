package com.yass.agent

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.delay

enum class Screen {
    HOME, APPRENDRE, VOCAL, AUTONOME, TACHES, HISTORIQUE, REPETITION, PARAMETRES
}

data class Section(
    val screen: Screen,
    val title: String,
    val description: String,
    val phase: String
)

val sections = listOf(
    Section(Screen.APPRENDRE, "APPRENDRE", "Observer tes manipulations et enregistrer une procédure.", "Phases 5 et 6"),
    Section(Screen.VOCAL, "ASSISTANT VOCAL", "Commander l'agent à la voix, sans Internet.", "Phase 10"),
    Section(Screen.AUTONOME, "MODE AUTONOME", "Donner un objectif et laisser l'agent planifier.", "Phases 11 et 12"),
    Section(Screen.TACHES, "MES TÂCHES", "Bibliothèque de tes procédures mémorisées.", "Phase 8"),
    Section(Screen.HISTORIQUE, "HISTORIQUE", "Journal des exécutions passées.", "Phase 8"),
    Section(Screen.REPETITION, "RÉPÉTITION", "Rejouer une tâche 1, 5, 10, 50, 100 fois ou jusqu'à l'arrêt.", "Phase 9"),
    Section(Screen.PARAMETRES, "PARAMÈTRES", "Permissions, modèle IA, suppression des données.", "Phase 4")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AgentTheme {
                AgentApp()
            }
        }
    }
}

@Composable
fun AgentTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF9C7BFF),
            onPrimary = Color(0xFF1A1033),
            background = Color(0xFF0E0E14),
            onBackground = Color.White,
            surface = Color(0xFF1B1B26),
            onSurface = Color.White
        ),
        content = content
    )
}

@Composable
fun AgentApp() {
    var screen by remember { mutableStateOf(Screen.HOME) }
    BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.statusBarsPadding().navigationBarsPadding()) {
            if (screen == Screen.HOME) {
                HomeScreen(onOpen = { screen = it })
            } else {
                SectionScreen(
                    section = sections.first { it.screen == screen },
                    onBack = { screen = Screen.HOME }
                )
            }
        }
    }
}

@Composable
fun HomeScreen(onOpen: (Screen) -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5000)
            tick++
        }
    }
    val battery = remember(tick) { batteryLevel(context) }
    val online = remember(tick) { isOnline(context) }
    val storage = remember(tick) { storageText() }
    val accessibilityOn = rememberAccessibilityEnabled()
    var playing by remember { mutableStateOf(Player.isPlaying) }
    var status by remember { mutableStateOf(Player.status) }
    LaunchedEffect(Unit) {
        while (true) {
            playing = Player.isPlaying
            status = Player.status
            delay(500)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("My Personal AI Agent", style = MaterialTheme.typography.headlineMedium)
        Text("Ton assistant personnel, 100 % local.", style = MaterialTheme.typography.bodyMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusCard("État", "Prêt (phase 7)", Modifier.weight(1f))
            StatusCard("Batterie", "$battery %", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusCard("Connexion", if (online) "En ligne" else "Hors ligne", Modifier.weight(1f))
            StatusCard("Modèle IA", "Aucun (phase 11)", Modifier.weight(1f))
        }
        StatusCard(
            "Accessibilité",
            if (accessibilityOn) "Activée" else "Désactivée (voir PARAMÈTRES)",
            Modifier.fillMaxWidth()
        )
        StatusCard("Espace du téléphone", storage, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatusCard(
                "Tâche en cours",
                if (playing) status else "Aucune",
                Modifier.weight(1f)
            )
            StatusCard("Erreurs", "Aucune", Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(4.dp))

        sections.forEach { section ->
            Button(
                onClick = { onOpen(section.screen) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(section.title)
            }
        }
    }
}

@Composable
fun StatusCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B26))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun SectionScreen(section: Section, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OutlinedButton(onClick = onBack) {
            Text("← Retour")
        }
        Text(section.title, style = MaterialTheme.typography.headlineMedium)
        Text(section.description, style = MaterialTheme.typography.bodyLarge)

        when (section.screen) {
            Screen.PARAMETRES -> PermissionsPanel()
            Screen.APPRENDRE -> LearnPanel()
            else -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B26))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Pas encore développé", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Prévu : ${section.phase}.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun LearnPanel() {
    val enabled = rememberAccessibilityEnabled()
    var recording by remember { mutableStateOf(Recorder.isRecording) }
    var steps by remember { mutableStateOf(Recorder.steps()) }
    var playing by remember { mutableStateOf(Player.isPlaying) }
    var status by remember { mutableStateOf(Player.status) }
    var log by remember { mutableStateOf(Player.log()) }
    var startError by remember { mutableStateOf<String?>(null) }
    var showScreen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            recording = Recorder.isRecording
            steps = Recorder.steps()
            playing = Player.isPlaying
            status = Player.status
            log = Player.log()
            delay(500)
        }
    }

    val clickCount = steps.count { it.type == "CLIC" }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B26))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Enregistrer puis rejouer", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "1. Touche Démarrer.\n" +
                    "2. Ouvre une autre application et fais ta tâche.\n" +
                    "3. Reviens ici et touche Arrêter.\n" +
                    "4. Touche Rejouer : l'agent refait les clics, un bouton STOP rouge reste affiché.\n\n" +
                    "Seuls les clics et les changements d'écran sont notés. " +
                    "Le texte que tu tapes n'est jamais lu, les mots de passe sont ignorés, " +
                    "et rien ne quitte ton téléphone.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    if (!enabled) {
        Text(
            "L'accessibilité est désactivée : va dans PARAMÈTRES pour l'activer.",
            style = MaterialTheme.typography.bodyMedium
        )
    } else {
        Text(
            if (recording) "● Enregistrement en cours (${steps.size} étapes)"
            else "Arrêté (${steps.size} étapes, $clickCount clics)",
            style = MaterialTheme.typography.titleMedium
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { Recorder.start() },
                enabled = !recording && !playing,
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.weight(1f)
            ) { Text("Démarrer", maxLines = 1, softWrap = false) }
            Button(
                onClick = { Recorder.stop() },
                enabled = recording,
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.weight(1f)
            ) { Text("Arrêter", maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = { Recorder.clear() },
                enabled = !playing,
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.weight(1f)
            ) { Text("Effacer", maxLines = 1, softWrap = false) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { startError = Player.start(Recorder.steps()) },
                enabled = !recording && !playing && clickCount > 0,
                modifier = Modifier.weight(1f)
            ) { Text("▶ Rejouer", maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = { Player.stop() },
                enabled = playing,
                modifier = Modifier.weight(1f)
            ) { Text("■ STOP", maxLines = 1, softWrap = false) }
        }

        startError?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }

        if (playing || log.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B26))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Rejeu", style = MaterialTheme.typography.labelMedium)
                    Text(status, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    log.forEach {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        steps.forEach { s ->
            val name = s.label.ifBlank { s.viewId.substringAfterLast('/') }.ifBlank { s.className }
            Text(
                "${s.index}. ${s.type} · $name · ${s.packageName.substringAfterLast('.')}",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    OutlinedButton(
        onClick = { showScreen = !showScreen },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(if (showScreen) "Masquer ce que l'agent voit" else "Afficher ce que l'agent voit")
    }
    if (showScreen) {
        PerceptionPanel()
    }
}

@Composable
fun PerceptionPanel() {
    val enabled = rememberAccessibilityEnabled()
    var snapshot by remember { mutableStateOf(ScreenReader.latest) }
    LaunchedEffect(Unit) {
        while (true) {
            snapshot = ScreenReader.latest
            delay(1000)
        }
    }

    val snap = snapshot
    if (!enabled) {
        Text(
            "L'accessibilité est désactivée : va dans PARAMÈTRES pour l'activer.",
            style = MaterialTheme.typography.bodyMedium
        )
    } else if (snap == null) {
        Text(
            "Aucune capture pour l'instant. Ouvre une autre application, puis reviens.",
            style = MaterialTheme.typography.bodyMedium
        )
    } else {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B26))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Dernière application vue", style = MaterialTheme.typography.labelMedium)
                Text(snap.packageName, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text("${snap.elements.size} éléments reconnus", style = MaterialTheme.typography.bodyMedium)
            }
        }

        snap.elements.forEach { el ->
            val label = listOf(el.text, el.description).firstOrNull { it.isNotBlank() }
                ?: el.viewId.substringAfterLast('/').ifBlank { "(sans nom)" }
            val kind = when {
                el.editable -> "CHAMP"
                el.clickable -> "BOUTON"
                else -> "TEXTE"
            }
            Text("$kind · $label", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun PermissionsPanel() {
    val context = LocalContext.current
    val enabled = rememberAccessibilityEnabled()

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B26))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Service d'accessibilité", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                if (enabled) "Activé ✓" else "Désactivé",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Il permet à l'agent de lire l'écran et d'effectuer les actions apprises. " +
                    "Rien ne quitte ton téléphone. Tu peux le désactiver à tout moment.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    Button(
        onClick = {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Ouvrir les réglages d'accessibilité")
    }

    OutlinedButton(
        onClick = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.packageName)
                )
            )
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Infos de l'app (paramètres restreints)")
    }
}

@Composable
fun rememberAccessibilityEnabled(): Boolean {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(isAccessibilityEnabled(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            enabled = isAccessibilityEnabled(context)
            delay(1000)
        }
    }
    return enabled
}

fun isAccessibilityEnabled(context: Context): Boolean {
    val list = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    return list.contains(context.packageName + "/")
}

fun batteryLevel(context: Context): Int {
    val manager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    return manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
}

fun isOnline(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = manager.activeNetwork ?: return false
    val caps = manager.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

fun storageText(): String {
    val stat = StatFs(Environment.getDataDirectory().path)
    val total = stat.totalBytes
    val used = total - stat.availableBytes
    val go = 1024.0 * 1024.0 * 1024.0
    return String.format(Locale.FRANCE, "%.0f Go utilisés sur %.0f Go", used / go, total / go)
}
