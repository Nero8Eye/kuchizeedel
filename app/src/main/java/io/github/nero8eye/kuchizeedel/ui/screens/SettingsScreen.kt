package io.github.nero8eye.kuchizeedel.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.nero8eye.kuchizeedel.BuildConfigInfo
import io.github.nero8eye.kuchizeedel.data.settings.AppSettings
import io.github.nero8eye.kuchizeedel.data.settings.ThemeMode
import io.github.nero8eye.kuchizeedel.ui.Nav
import io.github.nero8eye.kuchizeedel.ui.Routes
import io.github.nero8eye.kuchizeedel.ui.components.AppTopBar
import io.github.nero8eye.kuchizeedel.ui.components.ChoiceButton
import io.github.nero8eye.kuchizeedel.ui.components.ConfirmDialog
import io.github.nero8eye.kuchizeedel.ui.components.rememberApp
import io.github.nero8eye.kuchizeedel.ui.components.rememberImportAction
import io.github.nero8eye.kuchizeedel.ui.components.toast
import io.github.nero8eye.kuchizeedel.ui.components.write
import io.github.nero8eye.kuchizeedel.ui.components.writeThen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun themeLabel(mode: ThemeMode) = when (mode) {
    ThemeMode.SYSTEM -> "Wie System"
    ThemeMode.LIGHT -> "Hell"
    ThemeMode.DARK -> "Dunkel"
}

@Composable
fun SettingsScreen(nav: Nav, settings: AppSettings) {
    val app = rememberApp()
    val context = LocalContext.current
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    val importAction = rememberImportAction()

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        app.writeThen({
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { app.transfer.writeBackup(it) }
                    ?: error("Datei konnte nicht geöffnet werden")
            }
        }) { result ->
            result.onSuccess { toast(context, "Sicherung erstellt.") }
            result.onFailure { toast(context, "Sicherung fehlgeschlagen: ${it.message}") }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        restoreUri = uri
    }

    Scaffold(topBar = { AppTopBar("Einstellungen", onBack = nav::back) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            ListItem(
                headlineContent = { Text("Vorrat führen") },
                supportingContent = { Text("Beim Abhaken einbuchen, «Habe ich» im Rechner vorausfüllen") },
                trailingContent = {
                    Switch(
                        checked = settings.stockEnabled,
                        onCheckedChange = { enabled -> app.write { app.settings.setStockEnabled(enabled) } }
                    )
                }
            )
            ListItem(
                headlineContent = { Text("Mengen runden") },
                supportingContent = { Text("Gewicht und Volumen auf 5 bzw. 10 aufrunden, Löffel auf halbe. Stück wird immer aufgerundet.") },
                trailingContent = {
                    Switch(
                        checked = settings.roundingEnabled,
                        onCheckedChange = { enabled -> app.write { app.settings.setRoundingEnabled(enabled) } }
                    )
                }
            )
            ListItem(
                headlineContent = { Text("Design") },
                trailingContent = {
                    ChoiceButton(
                        label = themeLabel(settings.themeMode),
                        options = ThemeMode.entries.toList(),
                        optionLabel = ::themeLabel,
                        onSelect = { mode -> app.write { app.settings.setThemeMode(mode) } },
                        modifier = Modifier.width(170.dp)
                    )
                }
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Artikel verwalten") },
                modifier = Modifier.clickable { nav.to(Routes.ARTICLES) }
            )
            ListItem(
                headlineContent = { Text("Kategorien verwalten") },
                modifier = Modifier.clickable { nav.to(Routes.CATEGORIES) }
            )
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Liste oder Rezept importieren") },
                supportingContent = { Text("Dateien .kuchizeedel oder .kuchirezept") },
                modifier = Modifier.clickable { importAction() }
            )
            ListItem(
                headlineContent = { Text("Sicherung erstellen") },
                supportingContent = { Text("Alle Listen, Artikel, Rezepte mit Fotos, Wochenplan und Vorrat als ZIP-Datei") },
                modifier = Modifier.clickable {
                    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
                    backupLauncher.launch("kuchizeedel-sicherung-$stamp.zip")
                }
            )
            ListItem(
                headlineContent = { Text("Sicherung wiederherstellen") },
                supportingContent = { Text("Ersetzt alle aktuellen Daten") },
                modifier = Modifier.clickable { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
            )
            HorizontalDivider()
            Column(Modifier.padding(16.dp)) {
                Text("Kuchizeedel ${BuildConfigInfo.versionName(context)}", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Diese App hat keine Netzwerkberechtigung. Alle Daten bleiben auf diesem Gerät und " +
                        "verlassen es nur, wenn du selbst eine Datei teilst oder eine Sicherung erstellst.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    restoreUri?.let { uri ->
        ConfirmDialog(
            title = "Sicherung wiederherstellen?",
            text = "Alle aktuellen Daten werden durch den Inhalt der Sicherung ersetzt. Das lässt sich nicht rückgängig machen.",
            confirmLabel = "Wiederherstellen",
            onConfirm = {
                app.writeThen({
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { app.transfer.restoreBackup(it) }
                            ?: error("Datei konnte nicht geöffnet werden")
                    }
                }) { result ->
                    result.onSuccess { toast(context, "Sicherung wiederhergestellt.") }
                    result.onFailure { toast(context, "Wiederherstellen fehlgeschlagen: ${it.message}") }
                }
            },
            onDismiss = { restoreUri = null }
        )
    }
}
