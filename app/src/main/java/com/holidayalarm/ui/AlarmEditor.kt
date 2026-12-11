package com.holidayalarm.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.holidayalarm.core.Alarm
import com.holidayalarm.core.HolidayMode
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AlarmEditor(
    initial: Alarm,
    isNew: Boolean,
    onSave: (Alarm) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val time = rememberTimePickerState(initial.hour, initial.minute, DateFormat.is24HourFormat(context))
    var label by remember { mutableStateOf(initial.label) }
    var days by remember { mutableStateOf(initial.days) }
    var mode by remember { mutableStateOf(initial.holidayMode) }
    var vibrate by remember { mutableStateOf(initial.vibrate) }
    var snooze by remember { mutableIntStateOf(initial.snoozeMinutes) }

    var sound by remember { mutableStateOf(Sound(initial.ringtoneUri, initial.ringtoneName)) }
    var gradual by remember { mutableStateOf(initial.gradualVolume) }

    fun save() = onSave(
        initial.copy(
            hour = time.hour, minute = time.minute, label = label.trim(), days = days,
            holidayMode = mode, vibrate = vibrate, snoozeMinutes = snooze,
            ringtoneUri = sound.uri, ringtoneName = sound.name, gradualVolume = gradual,
            enabled = true,
            // Changing the schedule clears any pending holiday skip.
            skipDate = if (days == initial.days && time.hour == initial.hour && time.minute == initial.minute) initial.skipDate else null,
        )
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize()) {
            // safeDrawingPadding keeps everything clear of the status bar, the navigation buttons and the keyboard.
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                // Fixed top bar: Save is always reachable, however long the page is.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Text(
                        if (isNew) "New alarm" else "Edit alarm",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = { save() }) { Text("Save") }
                }
                HorizontalDivider()

                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TimePicker(state = time, modifier = Modifier.align(Alignment.CenterHorizontally))

                    Text("Repeat", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DayOfWeek.values().forEach { d ->
                            FilterChip(
                                selected = d in days,
                                onClick = { days = if (d in days) days - d else days + d },
                                label = { Text(d.getDisplayName(TextStyle.SHORT, Locale.getDefault())) },
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { days = DayOfWeek.values().take(5).toSet() }, label = { Text("Weekdays") })
                        AssistChip(onClick = { days = DayOfWeek.values().toSet() }, label = { Text("Every day") })
                        AssistChip(onClick = { days = emptySet() }, label = { Text("Once only") })
                    }
                    if (days.isEmpty()) {
                        Text(
                            "Once-off: rings at the next ${"%02d:%02d".format(time.hour, time.minute)}, then switches off.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    OutlinedTextField(label, { label = it }, Modifier.fillMaxWidth(), label = { Text("Label (optional)") }, singleLine = true)

                    HorizontalDivider()
                    SoundSection(sound) { sound = it }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Gentle wake-up", style = MaterialTheme.typography.titleMedium)
                            Text("Starts quietly and gets louder", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(gradual, { gradual = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Vibrate", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Switch(vibrate, { vibrate = it })
                    }

                    HorizontalDivider()
                    Text("On public holidays", style = MaterialTheme.typography.titleMedium)
                    HolidayMode.values().forEach { m ->
                        Row(
                            Modifier.fillMaxWidth().selectable(m == mode, role = Role.RadioButton, onClick = { mode = m }),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = m == mode, onClick = null)
                            Spacer(Modifier.padding(4.dp))
                            Text(m.label)
                        }
                    }

                    HorizontalDivider()
                    Text("Snooze length", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 10, 15, 20).forEach { m ->
                            FilterChip(selected = snooze == m, onClick = { snooze = m }, label = { Text("$m min") })
                        }
                    }

                    // Bottom buttons too, for when you've scrolled all the way down.
                    Row(
                        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isNew) TextButton(onClick = onDelete) { Text("Delete alarm", color = MaterialTheme.colorScheme.error) }
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(onClick = onDismiss) { Text("Cancel") }
                        Button(onClick = { save() }) { Text("Save") }
                    }
                }
            }
        }
    }
}
