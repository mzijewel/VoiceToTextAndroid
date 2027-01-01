package dev.jewel.voicetotext.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.jewel.voicetotext.MainViewModel
import dev.jewel.voicetotext.Phase
import dev.jewel.voicetotext.R
import dev.jewel.voicetotext.UiState
import dev.jewel.voicetotext.asr.ModelFile
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var showLanguages by rememberSaveable { mutableStateOf(false) }

    val askForMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.startRecording()
        } else {
            scope.launch {
                val result = snackbar.showSnackbar(
                    "Recording needs the microphone permission", "Settings", duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) context.openAppSettings()
            }
        }
    }

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(it, withDismissAction = true, duration = SnackbarDuration.Long)
            viewModel.errorShown()
        }
    }

    KeepScreenOn(state.phase == Phase.Recording)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    TextButton(onClick = { showLanguages = true }, enabled = state.phase == Phase.Idle) {
                        Text(state.language.name, style = MaterialTheme.typography.titleLarge)
                        Icon(painterResource(R.drawable.ic_expand), contentDescription = "Change language")
                    }
                },
                actions = {
                    val enabled = state.phase == Phase.Idle && state.text.isNotEmpty()
                    IconButton(
                        onClick = {
                            context.copyText(state.text)
                            // Android 13 and later confirm a copy themselves.
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                scope.launch { snackbar.showSnackbar("Copied") }
                            }
                        },
                        enabled = enabled,
                    ) {
                        Icon(painterResource(R.drawable.ic_copy), contentDescription = "Copy text")
                    }
                    IconButton(
                        onClick = {
                            viewModel.editText("")
                            focusManager.clearFocus()
                        },
                        enabled = enabled,
                    ) {
                        Icon(painterResource(R.drawable.ic_delete), contentDescription = "Clear text")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            Transcript(state, viewModel::editText, Modifier.weight(1f).fillMaxWidth())
            Box(
                Modifier.fillMaxWidth().height(136.dp).padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (state.language.model in state.ready) {
                    RecordButton(
                        phase = state.phase,
                        onStart = {
                            val permission = Manifest.permission.RECORD_AUDIO
                            if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                                viewModel.startRecording()
                            } else {
                                askForMicrophone.launch(permission)
                            }
                        },
                        onStop = viewModel::stopRecording,
                    )
                } else {
                    val model = state.language.model
                    DownloadPanel(
                        state,
                        onDownload = { viewModel.download(model) },
                        onCancel = { viewModel.cancelDownload(model) },
                    )
                }
            }
        }
    }

    if (showLanguages) {
        LanguageSheet(
            state = state,
            onSelect = {
                viewModel.selectLanguage(it)
                showLanguages = false
            },
            onDownload = viewModel::download,
            onCancel = viewModel::cancelDownload,
            onDelete = viewModel::deleteModel,
            onDismiss = { showLanguages = false },
        )
    }
}

@Composable
private fun Transcript(state: UiState, onEdit: (String) -> Unit, modifier: Modifier) {
    var editing by remember(state.phase) { mutableStateOf(false) }
    val scroll = rememberScrollState()
    // Follow the text while it grows.
    LaunchedEffect(scroll.maxValue) {
        if (state.phase != Phase.Idle) scroll.animateScrollTo(scroll.maxValue)
    }
    // While editing, the text may be empty for a moment.
    if (state.text.isEmpty() && state.partial.isEmpty() && !editing) {
        Box(modifier.padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                when {
                    state.phase == Phase.Recording -> "Listening…"
                    state.phase == Phase.Finishing -> "Finishing…"
                    state.language.model in state.ready -> "Tap the microphone and speak"
                    else -> "Download the ${state.language.name} model to start.\nSpeech is then recognized on this device, without internet."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    if (state.phase == Phase.Idle) {
        // Kept here, as the state arrives too late to keep the cursor in place while typing.
        var value by remember { mutableStateOf(TextFieldValue(state.text)) }
        Box(modifier.verticalScroll(scroll)) {
            BasicTextField(
                value = value,
                onValueChange = {
                    val changed = it.text != value.text
                    value = it
                    if (changed) onEdit(it.text)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { editing = it.isFocused }
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            )
        }
        return
    }
    val partialColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    SelectionContainer(modifier.verticalScroll(scroll)) {
        Text(
            buildAnnotatedString {
                append(state.text)
                withStyle(SpanStyle(color = partialColor)) { append(state.partial) }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun RecordButton(phase: Phase, onStart: () -> Unit, onStop: () -> Unit) {
    val recording = phase == Phase.Recording
    val colors = MaterialTheme.colorScheme
    FilledIconButton(
        onClick = if (recording) onStop else onStart,
        enabled = phase != Phase.Finishing,
        modifier = Modifier.size(80.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (recording) colors.error else colors.primary,
            contentColor = if (recording) colors.onError else colors.onPrimary,
        ),
    ) {
        if (phase == Phase.Finishing) {
            CircularProgressIndicator(Modifier.size(36.dp))
        } else {
            Icon(
                painterResource(if (recording) R.drawable.ic_stop else R.drawable.ic_mic),
                contentDescription = if (recording) "Stop recording" else "Start recording",
                modifier = Modifier.size(36.dp),
            )
        }
    }
}

@Composable
private fun DownloadPanel(state: UiState, onDownload: () -> Unit, onCancel: () -> Unit) {
    val progress = state.downloads[state.language.model]
    if (progress == null) {
        Button(onClick = onDownload) {
            Text("Download ${state.language.name} (${state.language.model.megabytes})")
        }
    } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text("Downloading… ${(progress * 100).toInt()}%")
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}

@Composable
private fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

internal val ModelFile.megabytes: String get() = "${(gzBytes + 500_000) / 1_000_000} MB"

private fun Context.copyText(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Transcript", text))
}

private fun Context.openAppSettings() {
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
}
