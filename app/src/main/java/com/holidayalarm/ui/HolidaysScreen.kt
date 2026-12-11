package com.holidayalarm.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.holidayalarm.core.Country
import com.holidayalarm.core.Holiday
import com.holidayalarm.data.Settings
import com.holidayalarm.holidays.HolidayRepository
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val FMT = DateTimeFormatter.ofPattern("EEE d MMM yyyy")

@Composable
fun HolidaysScreen(holidays: List<Holiday>, loading: Boolean, onChanged: () -> Unit) {
    val context = LocalContext.current
    val settings by Settings.state.collectAsState()
    var countries by remember { mutableStateOf<List<Country>>(emptyList()) }
    var pickCountry by remember { mutableStateOf(false) }
    var addDay by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { countries = HolidayRepository.countries(context) }
    val countryName = countries.firstOrNull { it.code == settings.countryCode }?.name ?: settings.countryCode

    Column {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Country", style = MaterialTheme.typography.labelMedium)
                Text(countryName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.clickable { pickCountry = true })
            }
            OutlinedButton(onClick = { pickCountry = true }) { Text("Change") }
            IconButton(onClick = onChanged) { Icon(Icons.Default.Refresh, "Refresh holidays") }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        LazyColumn(Modifier.weight(1f)) {
            if (holidays.isEmpty() && !loading) {
                item {
                    Text(
                        "No holidays loaded. Check your internet connection and tap refresh. " +
                            "Once downloaded, holidays are saved on your phone and work offline.",
                        Modifier.padding(16.dp),
                    )
                }
            }
            items(holidays, key = { "${it.date}-${it.name}" }) { h ->
                val tags = buildList {
                    if (h.custom) add("Your day off")
                    if (!h.nationwide) add("Regional only")
                    if (h.localName != h.name && !h.custom) add(h.localName)
                }
                ListItem(
                    headlineContent = { Text(h.name) },
                    overlineContent = { Text(h.date.format(FMT)) },
                    supportingContent = if (tags.isEmpty()) null else ({ Text(tags.joinToString(" · ")) }),
                    trailingContent = if (!h.custom) null else ({
                        IconButton(onClick = { HolidayRepository.removeCustom(context, h); onChanged() }) {
                            Icon(Icons.Default.Delete, "Remove")
                        }
                    }),
                )
                HorizontalDivider()
            }
        }
        OutlinedButton(onClick = { addDay = true }, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Icon(Icons.Default.Add, null)
            Text("  Add your own day off")
        }
    }

    if (pickCountry) {
        CountryPicker(countries, onPick = { c ->
            Settings.update { it.copy(countryCode = c.code) }
            pickCountry = false
        }, onDismiss = { pickCountry = false })
    }
    if (addDay) {
        AddDayOffDialog(onDone = { addDay = false; onChanged() }, onDismiss = { addDay = false })
    }
}

@Composable
private fun CountryPicker(countries: List<Country>, onPick: (Country) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose your country") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search") }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(countries.filter { it.name.contains(query, ignoreCase = true) || it.code.equals(query, ignoreCase = true) }) { c ->
                        Text(
                            "${c.name} (${c.code})",
                            Modifier.fillMaxWidth().clickable { onPick(c) }.padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddDayOffDialog(onDone: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val dateState = rememberDatePickerState()
    var name by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(0) }

    if (step == 0) {
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton(onClick = { if (dateState.selectedDateMillis != null) step = 1 }) { Text("Next") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        ) { DatePicker(dateState) }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Name this day off") },
            text = {
                OutlinedTextField(name, { name = it }, placeholder = { Text("e.g. Company shutdown") }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    val date = Instant.ofEpochMilli(dateState.selectedDateMillis!!).atZone(ZoneOffset.UTC).toLocalDate()
                    HolidayRepository.addCustom(context, date, name)
                    onDone()
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    }
}
