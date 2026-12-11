package com.holidayalarm.ui

import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.holidayalarm.Notifications
import com.holidayalarm.alarm.AlarmScheduler
import com.holidayalarm.core.Alarm
import com.holidayalarm.core.Holiday
import com.holidayalarm.data.Settings
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val s by Settings.state.collectAsState()
    var pickTime by remember { mutableStateOf(false) }

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Holiday warning time", style = MaterialTheme.typography.titleMedium)
                Text(
                    "The evening before a public holiday, you'll be asked about tomorrow's alarms at this time.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            OutlinedButton(onClick = { pickTime = true }) { Text("%02d:%02d".format(s.warnHour, s.warnMinute)) }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Include regional holidays", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Also warn for holidays that only apply in some states or provinces.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(s.includeRegional, { v -> Settings.update { it.copy(includeRegional = v) } })
        }

        Column {
            Text("Try it out", style = MaterialTheme.typography.titleMedium)
            Text("Shows what the holiday warning looks like (the buttons won't change any alarm).", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = {
                Notifications.showHolidayWarning(
                    context,
                    Alarm(id = 9_999, hour = 5, minute = 0, label = "Work", days = setOf(java.time.DayOfWeek.MONDAY)),
                    Holiday(LocalDate.now().plusDays(1), "Sample Holiday"),
                    LocalDate.now().plusDays(1),
                )
            }, modifier = Modifier.padding(top = 8.dp)) { Text("Send a test warning") }
        }
    }

    if (pickTime) {
        val state = rememberTimePickerState(s.warnHour, s.warnMinute, DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text("Warn me at") },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    Settings.update { it.copy(warnHour = state.hour, warnMinute = state.minute) }
                    AlarmScheduler.scheduleHolidayCheck(context)
                    pickTime = false
                    Toast.makeText(context, "Holiday check moved to %02d:%02d".format(state.hour, state.minute), Toast.LENGTH_SHORT).show()
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } },
        )
    }
}
