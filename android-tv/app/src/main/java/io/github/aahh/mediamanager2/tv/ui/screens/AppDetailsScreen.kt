package io.github.aahh.mediamanager2.tv.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.api.deviceName
import io.github.aahh.mediamanager2.tv.ui.Tokens
import io.github.aahh.mediamanager2.tv.ui.components.SettingsRow
import io.github.aahh.mediamanager2.tv.ui.components.TvText
import io.github.aahh.mediamanager2.tv.update.UpdateState
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * App details: a Settings sub-page of plain facts and one row, Check for updates. FINAL frames: T03d B4.
 */
@Composable
fun AppDetailsScreen(
    versionName: String,
    versionCode: Int,
    serverAddress: String,
    signedInAt: Long?,
    update: UpdateState,
    onCheckForUpdates: suspend () -> UpdateState,
) {
    val context = LocalContext.current
    val name = remember { deviceName(context) }
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var checkedThisVisit by remember { mutableStateOf(false) }
    val checkRow = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { checkRow.requestFocus() } }

    val signedIn = signedInAt?.let {
        ", signed in " + DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(it))
    }.orEmpty()
    val value = when {
        checking -> "Checking…"
        update is UpdateState.UpToDate -> if (checkedThisVisit) "Up to date · checked just now" else "Up to date"
        update is UpdateState.Available -> "Version 1.0.${update.update.versionCode} is ready"
        update is UpdateState.Failed && checkedThisVisit -> "Couldn’t check. Try again."
        else -> ""
    }

    Column(Modifier.fillMaxSize().padding(start = 120.dp, top = 27.dp)) {
        Text("App details", modifier = Modifier.height(35.dp), style = TvText.settingsTitle, color = Tokens.foreground, maxLines = 1)
        Spacer(Modifier.height(29.dp))
        Fact("Version", "$versionName (build $versionCode)")
        Fact("Server", serverAddress)
        Fact("This TV", name + signedIn)
        Fact("Plex", "Signed in as the server owner")
        Spacer(Modifier.height(17.dp))
        SettingsRow(
            "Check for updates", value,
            onClick = {
                if (!checking) {
                    checking = true
                    scope.launch {
                        onCheckForUpdates()
                        checking = false
                        checkedThisVisit = true
                    }
                }
            },
            modifier = Modifier.focusRequester(checkRow),
        )
    }
}

// One fact line in a 36-high slot: the label at x 136, 1 lower than the value at x 280.
@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.height(36.dp)) {
        Text(label, modifier = Modifier.padding(start = 16.dp, top = 1.dp).width(144.dp), style = TvText.settingsFactLabel, color = Tokens.mutedForeground, maxLines = 1)
        Text(value, style = TvText.settingsFact, color = Tokens.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
