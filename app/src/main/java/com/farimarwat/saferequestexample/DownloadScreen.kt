package com.farimarwat.saferequestexample

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.farimarwat.saferequest.HttpException
import com.farimarwat.saferequest.NetworkException
import com.farimarwat.saferequest.SafeRequest
import com.farimarwat.saferequest.SafeRequestException
import com.farimarwat.saferequest.SecurityBlockedException
import com.farimarwat.saferequestexample.ui.StepSwap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

// The file this sample downloads: a free 63 MB voice model on Hugging Face, with its known SHA-256.
private const val FILE_BASE = "https://huggingface.co/rhasspy/piper-voices/resolve/v1.0.0/en/en_US/lessac/medium/"
private const val FILE_PATH = "en_US-lessac-medium.onnx"
private const val FILE_SHA256 = "5efe09e69902187827af646e1a6e9d269dee769f9877d17b16b1b46eeaaf019f"

/** The client for downloads, made once and kept, like [UsersApi]. */
private object DownloadApi {
    @Volatile
    private var client: SafeRequest? = null

    fun get(context: Context): SafeRequest = client ?: synchronized(this) {
        client ?: SafeRequest(context.applicationContext, FILE_BASE) {
            protection = USERS_LEVEL
            if (BuildConfig.DEBUG_KEY_SHA256.isNotEmpty()) debugSignatures(BuildConfig.DEBUG_KEY_SHA256)
            if (BuildConfig.RELEASE_KEY_SHA256.isNotEmpty()) expectSignatures(BuildConfig.RELEASE_KEY_SHA256)
            // Hugging Face sends the file from its CDN (e.g. us.aws.cdn.hf.co). Downloads follow
            // redirects to another host only if it is listed here. "*." covers one level only.
            allowDownloadRedirects("*.aws.cdn.hf.co", "*.xethub.hf.co")
        }.also { client = it }
    }
}

private fun targetFile(context: Context): File = File(File(context.filesDir, "downloads").apply { mkdirs() }, FILE_PATH)

/** What the download card shows. */
private sealed interface DownloadState {
    /** Nothing downloaded yet; [canResume] = an unfinished part is kept from before. */
    data class Idle(val canResume: Boolean) : DownloadState
    data class Running(val received: Long, val total: Long) : DownloadState
    data class Done(val size: Long, val resumed: Boolean) : DownloadState
    data class Failed(val message: String) : DownloadState
}

private fun initialState(context: Context): DownloadState {
    val file = targetFile(context)
    return if (file.isFile) DownloadState.Done(file.length(), resumed = false)
    else DownloadState.Idle(canResume = File(file.path + ".part").isFile)
}

private fun megabytes(bytes: Long): String = String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))

/** A failure in words a user understands. */
private fun messageOf(e: Exception): String = when (e) {
    is SecurityBlockedException -> "Blocked for your safety on this device or network."
    is HttpException -> "The server answered with error ${e.code}."
    is NetworkException -> "No connection. Try again to continue where it stopped."
    is SafeRequestException -> "The file couldn't be saved or didn't match its checksum."
    else -> "Something went wrong."
}

/** The download test: one file, with progress, cancel, resume, checksum and Delete when done. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadScreen(onBack: () -> Unit) {
    Scaffold(topBar = { BackTopBar("Download", "Streaming to a file", onBack) }) { padding ->
        DownloadCard(Modifier.padding(padding).padding(16.dp))
    }
}

@Composable
private fun DownloadCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(initialState(context)) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun start() {
        if (job?.isActive == true) return
        state = DownloadState.Running(0, -1)
        job = scope.launch {
            state = try {
                val result = DownloadApi.get(context).download(FILE_PATH, targetFile(context)) {
                    resume = true  // a stopped download continues where it stopped
                    sha256 = FILE_SHA256  // a wrong or damaged file is deleted, never kept
                    onDownload { received, total -> state = DownloadState.Running(received, total) }
                }
                DownloadState.Done(result.size, result.resumed)
            } catch (e: CancellationException) {
                state = DownloadState.Idle(canResume = File(targetFile(context).path + ".part").isFile)
                throw e
            } catch (e: Exception) {
                DownloadState.Failed(messageOf(e))
            }
        }
    }

    fun delete() {
        val file = targetFile(context)
        file.delete()
        File(file.path + ".part").delete()
        File(file.path + ".part.meta").delete()
        state = DownloadState.Idle(canResume = false)
    }

    ElevatedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Download a file", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Voice model, 60 MB, checked with SHA-256", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            StepSwap(
                target = state,
                contentKey = { it::class },  // progress updates don't swap the content, only a new kind of state
                label = "download",
            ) { shown ->
                when (shown) {
                    is DownloadState.Idle -> Button(onClick = ::start) {
                        Text(if (shown.canResume) "Resume download" else "Download")
                    }
                    is DownloadState.Running -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // The live numbers come from `state`, so they update without a swap.
                        val live = state as? DownloadState.Running ?: shown
                        if (live.total > 0) {
                            LinearProgressIndicator(
                                progress = { (live.received.toFloat() / live.total).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (live.total > 0) "${megabytes(live.received)} of ${megabytes(live.total)}" else "Starting…",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedButton(onClick = { job?.cancel() }) { Text("Cancel") }
                        }
                    }
                    is DownloadState.Done -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Downloaded, ${megabytes(shown.size)}", style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold)
                            Text(if (shown.resumed) "Checksum OK (resumed)" else "Checksum OK",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        OutlinedButton(onClick = ::delete) { Text("Delete") }
                    }
                    is DownloadState.Failed -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(shown.message, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                        Button(onClick = ::start) { Text("Try again") }
                    }
                }
            }
        }
    }
}
