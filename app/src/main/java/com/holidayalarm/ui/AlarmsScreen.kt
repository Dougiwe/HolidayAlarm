package com.holidayalarm.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.holidayalarm.core.Alarm
import com.holidayalarm.core.Holiday
import com.holidayalarm.core.HolidayMode
import com.holidayalarm.core.Schedule
import com.holidayalarm.data.AlarmStore
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val DAY_FMT = DateTimeFormatter.ofPattern("EEE d MMM")

@Composable
fun AlarmsScreen(holidays: List<Holiday>, includeRegional: Boolean) {
    val alarms by AlarmStore.alarms.collectAsState()
    var editing by remember { mutableStateOf<Alarm?>(null) }

    Box(Modifier.fillMaxSize()) {
        if (alarms.isEmpty()) {
            Text(
                "No alarms yet.\nTap + to add one.",
                Modifier.align(Alignment.Center),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(alarms, key = { it.id }) { alarm ->
                AlarmCard(alarm, holidays, includeRegional, onClick = { editing = alarm })
            }
            item { Spacer(Modifier.padding(40.dp)) }
        }
        FloatingActionButton(
            onClick = { editing = Alarm(id = AlarmStore.newId(), hour = 5, minute = 0, days = Schedule.daysFromMask(0b0011111)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        ) { Icon(Icons.Default.Add, "Add alarm") }
    }

    editing?.let { a ->
        AlarmEditor(
            initial = a,
            isNew = AlarmStore.get(a.id) == null,
            onSave = { AlarmStore.upsert(it); editing = null },
            onDelete = { AlarmStore.delete(a.id); editing = null },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun AlarmCard(alarm: Alarm, holidays: List<Holiday>, includeRegional: Boolean, onClick: () -> Unit) {
    val now = LocalDateTime.now()
    val next = Schedule.nextOccurrence(alarm, now)
    val dim = if (alarm.enabled) 1f else 0.5f

    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        alarm.timeText, fontSize = 44.sp, fontWeight = FontWeight.Light,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = dim),
                    )
                    val label = listOf(alarm.label, Schedule.daysSummary(alarm.days)).filter { it.isNotBlank() }.joinToString(" · ")
                    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = dim))
                    if (next != null) {
                        Text(
                            "Next: ${next.format(DAY_FMT)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(checked = alarm.enabled, onCheckedChange = { AlarmStore.setEnabled(alarm.id, it) })
            }
            HolidayHint(alarm, holidays, includeRegional, now)
        }
    }
}

/** Shows the next public holiday this alarm would ring on (within 2 weeks), with a one-tap skip. */
@Composable
private fun HolidayHint(alarm: Alarm, holidays: List<Holiday>, includeRegional: Boolean, now: LocalDateTime) {
    if (!alarm.enabled) return
    val horizon = now.toLocalDate().plusDays(14)
    val relevant = holidays.filter {
        !it.date.isAfter(horizon) && (it.nationwide || it.custom || includeRegional)
    }

    val skipped = alarm.skipDate?.let { d -> relevant.firstOrNull { it.date == d } }
    if (skipped != null) {
        HintRow(
            "Skipping ${skipped.date.format(DAY_FMT)} · ${skipped.name}",
            "Undo",
        ) { AlarmStore.undoSkip(alarm.id) }
        return
    }
    if (alarm.holidayMode == HolidayMode.IGNORE) return
    val hit = relevant.firstOrNull { Schedule.ringsOn(alarm, it.date, now) } ?: return
    HintRow(
        "${hit.date.format(DAY_FMT)} is ${hit.name}",
        if (alarm.isRepeating) "Skip that day" else "Turn off",
    ) { AlarmStore.skipOn(alarm.id, hit.date) }
}

@Composable
private fun HintRow(text: String, action: String, onAction: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    ) {
        Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Spacer(Modifier.width(8.dp))
            Text(
                text, Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}
