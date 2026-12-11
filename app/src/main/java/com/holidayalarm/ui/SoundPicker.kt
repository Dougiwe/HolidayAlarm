package com.holidayalarm.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat

/** A chosen sound: null uri = the phone's default alarm. */
data class Sound(val uri: String?, val name: String)

/**
 * "Alarm sound" row: shows the current sound, lets the user pick from the phone's alarm tones,
 * ringtones, or any song/audio file, and preview it.
 */
@Composable
fun SoundSection(sound: Sound, onChange: (Sound) -> Unit) {
    val context = LocalContext.current
    var choosing by remember { mutableStateOf(false) }
    val preview = remember { Previewer() }
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { preview.stop() } }

    fun pick(s: Sound) {
        preview.stop(); playing = false
        onChange(s)
    }

    val systemPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val uri = res.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
        if (uri == null) pick(Sound(null, "Default alarm sound"))
        else pick(Sound(uri.toString(), RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: "Phone sound"))
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // Keep permission to read the file after a reboot, so the alarm can still play it.
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        pick(Sound(uri.toString(), displayName(context, uri)))
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable { choosing = true }) {
            Text("Alarm sound", style = MaterialTheme.typography.titleMedium)
            Text("🎵 ${sound.name}", color = MaterialTheme.colorScheme.primary)
        }
        TextButton(onClick = {
            playing = if (playing) { preview.stop(); false } else preview.play(context, sound.uri)
        }) { Text(if (playing) "■ Stop" else "▶ Play") }
        TextButton(onClick = { choosing = true }) { Text("Change") }
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("Choose alarm sound") },
            text = {
                Column {
                    Option("⏰  Phone's alarm sounds") {
                        choosing = false
                        systemPicker.launch(pickerIntent(RingtoneManager.TYPE_ALARM, sound.uri, "Alarm sounds"))
                    }
                    Option("📞  Phone's ringtones") {
                        choosing = false
                        systemPicker.launch(pickerIntent(RingtoneManager.TYPE_RINGTONE, sound.uri, "Ringtones"))
                    }
                    Option("🎶  A song or audio file on my phone") {
                        choosing = false
                        filePicker.launch(arrayOf("audio/*"))
                    }
                    Option("🔔  Default alarm sound") {
                        choosing = false
                        pick(Sound(null, "Default alarm sound"))
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosing = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Option(text: String, onClick: () -> Unit) {
    Text(text, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp), style = MaterialTheme.typography.bodyLarge)
}

private fun pickerIntent(type: Int, current: String?, title: String) =
    Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, type)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, title)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
        .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current?.let { Uri.parse(it) })

private fun displayName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()?.substringBeforeLast('.') ?: "Chosen audio file"

/** Plays a short preview through the alarm volume. */
private class Previewer {
    private var player: MediaPlayer? = null

    fun play(context: Context, uri: String?): Boolean {
        stop()
        val target = uri?.let { Uri.parse(it) } ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                setDataSource(context, target)
                prepare()
                start()
            }
        }.getOrNull()
        return player != null
    }

    fun stop() {
        player?.runCatching { stop(); release() }
        player = null
    }
}
