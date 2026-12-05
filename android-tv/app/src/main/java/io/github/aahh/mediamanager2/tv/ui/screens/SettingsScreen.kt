package io.github.aahh.mediamanager2.tv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import io.github.aahh.mediamanager2.tv.api.ApiResult
import io.github.aahh.mediamanager2.tv.api.AuthApi
import io.github.aahh.mediamanager2.tv.log.LogBuffer
import io.github.aahh.mediamanager2.tv.settings.PLAYBACK_LANGUAGES
import io.github.aahh.mediamanager2.tv.settings.PlaybackPreferences
import io.github.aahh.mediamanager2.tv.settings.QUALITY_STEPS
import io.github.aahh.mediamanager2.tv.settings.SUBTITLE_SIZES
import io.github.aahh.mediamanager2.tv.settings.qualityLabel
import io.github.aahh.mediamanager2.tv.ui.Tokens
import io.github.aahh.mediamanager2.tv.ui.components.ButtonKind
import io.github.aahh.mediamanager2.tv.ui.components.DialogDim
import io.github.aahh.mediamanager2.tv.ui.components.MenuPanel
import io.github.aahh.mediamanager2.tv.ui.components.MenuRow
import io.github.aahh.mediamanager2.tv.ui.components.SettingsGroupHeader
import io.github.aahh.mediamanager2.tv.ui.components.SettingsRow
import io.github.aahh.mediamanager2.tv.ui.components.TvButton
import io.github.aahh.mediamanager2.tv.ui.components.TvDialog
import io.github.aahh.mediamanager2.tv.ui.components.TvText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings: Playback (subtitle size, audio and subtitle language, default quality), Account (Log out), App (App details),
 * Help (Get logs).
 * FINAL frames: T03d B1, B2 (subtitle size window), B3 (Log out dialog), B5 (Get logs). B4 is [AppDetailsScreen].
 * [onLoggedOut] runs once the session is gone; the app then opens the Address screen with the old address filled in.
 */
@Composable
fun SettingsScreen(
    auth: AuthApi,
    preferences: PlaybackPreferences,
    versionName: String,
    log: LogBuffer,
    onOpenAppDetails: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val captionScale = remember { preferences.captionSubtitleScale }
    var subtitleScale by remember { mutableStateOf(preferences.subtitleScale) }
    var audioLanguage by remember { mutableStateOf(preferences.audioLanguage) }
    var subtitleLanguage by remember { mutableStateOf(preferences.subtitleLanguage) }
    var maxVideoKbps by remember { mutableStateOf(preferences.maxVideoKbps) }
    var choosing by remember { mutableStateOf<PlaybackRow?>(null) }
    var confirming by remember { mutableStateOf(false) }
    var logs by remember { mutableStateOf<LogsState>(LogsState.Idle) }

    val subtitleSize = remember { FocusRequester() }
    val appDetails = remember { FocusRequester() }
    var returningFromAppDetails by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching { if (returningFromAppDetails) appDetails.requestFocus() else subtitleSize.requestFocus() }
        returningFromAppDetails = false
    }

    fun sendLogs() {
        logs = LogsState.Sending
        scope.launch {
            // Reading the log waits on the file lock a network thread may hold, so it stays off the main thread.
            val result = auth.sendLog(versionName, withContext(Dispatchers.IO) { log.snapshot() })
            val reference = (result as? ApiResult.Ok)?.value?.reference
            logs = if (reference != null) LogsState.Sent(reference) else LogsState.NotSent(cantReach = result is ApiResult.Failed)
        }
    }

    val languageLabel = { code: String? -> PLAYBACK_LANGUAGES.firstOrNull { it.code == code }?.label ?: "Off" }
    val sizeLabel = SUBTITLE_SIZES.first { it.scale == subtitleScale }.label + if (subtitleScale == captionScale) " (from Android TV)" else ""

    Column(Modifier.fillMaxSize().padding(start = 120.dp, top = 27.dp)) {
        Text("Settings", modifier = Modifier.height(35.dp), style = TvText.settingsTitle, color = Tokens.foreground, maxLines = 1)
        Spacer(Modifier.height(24.dp))
        Group("PLAYBACK") {
            SettingsRow(
                "Subtitle size", sizeLabel, onClick = { choosing = PlaybackRow.SubtitleSize },
                modifier = Modifier.focusRequester(subtitleSize), open = choosing == PlaybackRow.SubtitleSize,
            )
            SettingsRow("Audio language", languageLabel(audioLanguage), onClick = { choosing = PlaybackRow.AudioLanguage }, open = choosing == PlaybackRow.AudioLanguage)
            SettingsRow("Subtitle language", languageLabel(subtitleLanguage), onClick = { choosing = PlaybackRow.SubtitleLanguage }, open = choosing == PlaybackRow.SubtitleLanguage)
            SettingsRow("Default quality", qualityLabel(maxVideoKbps), onClick = { choosing = PlaybackRow.Quality }, open = choosing == PlaybackRow.Quality)
        }
        Spacer(Modifier.height(10.dp))
        Group("ACCOUNT") {
            SettingsRow("Log out", "Signs this TV out", onClick = { confirming = true }, open = confirming, destructive = true)
        }
        Spacer(Modifier.height(10.dp))
        Group("APP") {
            SettingsRow(
                "App details", "Version $versionName",
                onClick = {
                    returningFromAppDetails = true
                    onOpenAppDetails()
                },
                modifier = Modifier.focusRequester(appDetails),
            )
        }
        Spacer(Modifier.height(10.dp))
        Group("HELP") {
            SettingsRow(
                "Get logs", if (logs == LogsState.Sending) "Sending…" else "Sends recent logs to your server",
                onClick = { if (logs == LogsState.Idle) sendLogs() },
                open = logs is LogsState.Sent || logs is LogsState.NotSent,
            )
        }
    }

    when (choosing) {
        PlaybackRow.SubtitleSize -> ChoiceWindow(
            "Subtitle size",
            SUBTITLE_SIZES.map { size ->
                Choice(size.label, size.scale == subtitleScale, if (size.scale == captionScale) "From Android TV" else null) {
                    preferences.subtitleScale = size.scale
                    subtitleScale = size.scale
                }
            },
            onClose = { choosing = null },
        )
        PlaybackRow.AudioLanguage -> ChoiceWindow(
            "Audio language",
            PLAYBACK_LANGUAGES.map { language ->
                Choice(language.label, language.code == audioLanguage) {
                    preferences.audioLanguage = language.code
                    audioLanguage = language.code
                }
            },
            onClose = { choosing = null },
        )
        PlaybackRow.SubtitleLanguage -> ChoiceWindow(
            "Subtitle language",
            (listOf<String?>(null) + PLAYBACK_LANGUAGES.map { it.code }).map { code ->
                Choice(languageLabel(code), code == subtitleLanguage) {
                    preferences.subtitleLanguage = code
                    subtitleLanguage = code
                }
            },
            onClose = { choosing = null },
        )
        PlaybackRow.Quality -> ChoiceWindow(
            "Default quality",
            (listOf<Int?>(null) + QUALITY_STEPS.reversed().map { it.kbps }).map { kbps ->
                Choice(qualityLabel(kbps), kbps == maxVideoKbps) {
                    preferences.maxVideoKbps = kbps
                    maxVideoKbps = kbps
                }
            },
            onClose = { choosing = null },
        )
        null -> Unit
    }

    if (confirming) LogOutDialog(auth, onCancel = { confirming = false }, onLoggedOut = onLoggedOut)

    when (val state = logs) {
        is LogsState.Sent -> LogsWindow("Logs sent", "Reference ${state.reference}. Quote it when you report a problem.", onClose = { logs = LogsState.Idle }) { focus ->
            TvButton("Done", onClick = { logs = LogsState.Idle }, modifier = Modifier.focusRequester(focus))
        }
        is LogsState.NotSent -> LogsWindow(
            "Logs not sent",
            if (state.cantReach) "Can’t reach Media Manager." else "Media Manager didn’t take the logs.",
            onClose = { logs = LogsState.Idle },
        ) { focus ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton("Try again", onClick = ::sendLogs, modifier = Modifier.focusRequester(focus))
                TvButton("Close", onClick = { logs = LogsState.Idle }, kind = ButtonKind.Outline)
            }
        }
        else -> Unit
    }
}

private enum class PlaybackRow { SubtitleSize, AudioLanguage, SubtitleLanguage, Quality }

private sealed interface LogsState {
    data object Idle : LogsState
    data object Sending : LogsState
    data class Sent(val reference: String) : LogsState
    data class NotSent(val cantReach: Boolean) : LogsState
}

private class Choice(val label: String, val checked: Boolean, val detail: String? = null, val pick: () -> Unit)

// A group label, 7 above its first row, then rows 4 apart.
@Composable
private fun Group(header: String, rows: @Composable ColumnScope.() -> Unit) {
    SettingsGroupHeader(header)
    Spacer(Modifier.height(7.dp))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), content = rows)
}

// T03d B2: the player's menu panel at the bottom right over an undimmed page, focus on the current choice. OK saves the
// choice and closes it; Back closes it unchanged. A long list scrolls inside the window, five and a half rows showing.
@Composable
private fun ChoiceWindow(heading: String, choices: List<Choice>, onClose: () -> Unit) {
    val current = remember { FocusRequester() }
    CornerWindow(heading, end = 48.dp, width = 280.dp, onClose = onClose, focus = current) {
        Column(Modifier.heightIn(max = 230.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            choices.forEach { choice ->
                MenuRow(
                    choice.label,
                    onClick = {
                        choice.pick()
                        onClose()
                    },
                    modifier = if (choice.checked) Modifier.focusRequester(current) else Modifier,
                    checked = choice.checked,
                    detail = choice.detail,
                )
            }
        }
    }
}

// T03d B5: the Get logs answer, built like the choice window, with its buttons 32 under the sentence.
@Composable
private fun LogsWindow(heading: String, text: String, onClose: () -> Unit, buttons: @Composable (FocusRequester) -> Unit) {
    val focus = remember { FocusRequester() }
    CornerWindow(heading, end = 24.dp, width = 320.dp, onClose = onClose, focus = focus) {
        Text(text, style = TvText.settingsValue, color = Tokens.mutedForeground)
        Spacer(Modifier.height(32.dp))
        buttons(focus)
    }
}

@Composable
private fun CornerWindow(heading: String, end: Dp, width: Dp, onClose: () -> Unit, focus: FocusRequester, content: @Composable ColumnScope.() -> Unit) {
    val properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    Dialog(onDismissRequest = onClose, properties = properties) {
        DialogDim(0f)
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
            MenuPanel(heading = heading, modifier = Modifier.padding(end = end, bottom = 27.dp), width = width, compactHeading = true, rows = content)
        }
    }
}

// T03d B3: a centred dialog, Cancel first and focused. Log out is blocked while it runs. Whatever the server answers,
// the TV forgets its cookie (AuthApi.logout), so it is signed out either way.
@Composable
private fun LogOutDialog(auth: AuthApi, onCancel: () -> Unit, onLoggedOut: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val cancel = remember { FocusRequester() }
    TvDialog(
        title = "Log out of this TV?",
        onDismiss = { if (!busy) onCancel() },
        description = "You’ll need a new sign-in code from Media Manager on the web to use this TV again.",
    ) {
        // Asked from inside the dialog, which composes in its own window after the page.
        LaunchedEffect(Unit) { runCatching { cancel.requestFocus() } }
        TvButton("Cancel", onClick = { if (!busy) onCancel() }, modifier = Modifier.focusRequester(cancel))
        TvButton(
            if (busy) "Logging out…" else "Log out",
            onClick = {
                if (!busy) {
                    busy = true
                    scope.launch {
                        auth.logout()
                        onLoggedOut()
                    }
                }
            },
            kind = ButtonKind.Outline,
            destructive = true,
        )
    }
}
