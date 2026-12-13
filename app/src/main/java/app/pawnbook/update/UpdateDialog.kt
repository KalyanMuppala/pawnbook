package app.pawnbook.update

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pawnbook.BuildConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Ready(val info: UpdateInfo, val apk: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

class UpdateViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var job: Job? = null
    private var autoChecked = false

    /** Quiet check when the app opens: only speaks up if there's an update. */
    fun autoCheck() {
        if (autoChecked || !Updater.available || BuildConfig.DEBUG) return
        autoChecked = true
        viewModelScope.launch { runCatching { Updater.check() }.getOrNull()?.let { _state.value = UpdateState.Available(it) } }
    }

    fun check() {
        if (!Updater.available) return
        _state.value = UpdateState.Checking
        viewModelScope.launch {
            _state.value = runCatching { Updater.check() }.fold(
                { it?.let(UpdateState::Available) ?: UpdateState.UpToDate },
                { UpdateState.Failed("Couldn't check for updates. Check your internet and try again.") },
            )
        }
    }

    fun download(info: UpdateInfo) {
        job?.cancel()
        _state.value = UpdateState.Downloading(info, 0f)
        job = viewModelScope.launch {
            runCatching { Updater.download(getApplication(), info) { p -> _state.value = UpdateState.Downloading(info, p) } }
                .onSuccess { apk -> _state.value = UpdateState.Ready(info, apk); Updater.install(getApplication(), apk) }
                .onFailure { _state.value = UpdateState.Failed(it.message ?: "Download failed. Try again.") }
        }
    }

    fun install(s: UpdateState.Ready) { Updater.install(getApplication(), s.apk) }

    fun dismiss() {
        job?.cancel()
        _state.value = UpdateState.Idle
    }
}

@Composable
fun UpdateDialog(state: UpdateState, vm: UpdateViewModel) {
    if (state == UpdateState.Idle) return
    val (title, body) = when (state) {
        UpdateState.Checking -> "Checking for updates…" to ""
        UpdateState.UpToDate -> "You're up to date" to "PawnBook ${BuildConfig.VERSION_NAME} is the latest version."
        is UpdateState.Available -> "Update available" to "Version ${state.info.versionName} is ready (you have ${BuildConfig.VERSION_NAME}). Your loans and settings are kept."
        is UpdateState.Downloading -> "Downloading ${state.info.versionName}…" to ""
        is UpdateState.Ready -> "Ready to install" to "If Android asks, allow PawnBook to install apps, then come back and tap Install."
        is UpdateState.Failed -> "Update failed" to state.message
        UpdateState.Idle -> "" to ""
    }
    AlertDialog(
        onDismissRequest = { if (state !is UpdateState.Downloading) vm.dismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (body.isNotEmpty()) Text(body, style = MaterialTheme.typography.bodyMedium)
                if (state is UpdateState.Available && state.info.notes.isNotBlank()) {
                    Text(state.info.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                when (state) {
                    UpdateState.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    is UpdateState.Downloading -> {
                        LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                        Text("${(state.progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                    }
                    else -> Unit
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.Available -> TextButton({ vm.download(state.info) }) { Text("Update") }
                is UpdateState.Ready -> TextButton({ vm.install(state) }) { Text("Install") }
                is UpdateState.Failed -> TextButton({ vm.check() }) { Text("Try again") }
                is UpdateState.Downloading -> TextButton({ vm.dismiss() }) { Text("Cancel") }
                else -> TextButton({ vm.dismiss() }) { Text("OK") }
            }
        },
        dismissButton = {
            if (state is UpdateState.Available || state is UpdateState.Ready || state is UpdateState.Failed) TextButton({ vm.dismiss() }) { Text("Later") }
        },
    )
}
