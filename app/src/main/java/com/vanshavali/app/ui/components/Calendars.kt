package com.vanshavali.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vanshavali.app.R
import com.vanshavali.core.model.HinduDate
import com.vanshavali.core.model.Paksha
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val MONTHS = listOf(
    R.string.hmonth_1, R.string.hmonth_2, R.string.hmonth_3, R.string.hmonth_4, R.string.hmonth_5, R.string.hmonth_6,
    R.string.hmonth_7, R.string.hmonth_8, R.string.hmonth_9, R.string.hmonth_10, R.string.hmonth_11, R.string.hmonth_12,
)
private val TITHIS = listOf(
    R.string.tithi_1, R.string.tithi_2, R.string.tithi_3, R.string.tithi_4, R.string.tithi_5, R.string.tithi_6, R.string.tithi_7,
    R.string.tithi_8, R.string.tithi_9, R.string.tithi_10, R.string.tithi_11, R.string.tithi_12, R.string.tithi_13, R.string.tithi_14,
)

@Composable
fun hinduMonthName(month: Int): String = stringResource(MONTHS[(month - 1).mod(12)])

@Composable
fun tithiName(paksha: Paksha, tithi: Int): String = stringResource(
    when {
        tithi == 15 && paksha == Paksha.SHUKLA -> R.string.tithi_purnima
        tithi == 15 -> R.string.tithi_amavasya
        else -> TITHIS[tithi - 1]
    },
)

@Composable
fun pakshaName(paksha: Paksha): String = stringResource(if (paksha == Paksha.SHUKLA) R.string.paksha_shukla else R.string.paksha_krishna)

/** "Ashwin Krishna Navami", with the month named as the family's calendar names it. */
@Composable
fun hinduDateLabel(date: HinduDate, purnimanta: Boolean): String = stringResource(
    R.string.hindu_date_format,
    hinduMonthName(if (purnimanta) date.purnimantaMonth else date.month),
    pakshaName(date.paksha),
    tithiName(date.paksha, date.tithi),
)

/** "15 September" (and the year when given). */
fun dayMonthLabel(month: Int?, day: Int?, year: Int? = null, locale: Locale = Locale.getDefault()): String? {
    if (month == null || day == null) return null
    val name = java.time.Month.of(month).getDisplayName(TextStyle.FULL, locale)
    return listOfNotNull(day.toString(), name, year?.toString()).joinToString(" ")
}

fun shortDate(date: LocalDate, locale: Locale = Locale.getDefault()): String =
    date.format(DateTimeFormatter.ofPattern("EEE, d MMM", locale))

/** Picks a day and month (the year is optional and typed separately). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayMonthDialog(
    title: String,
    initialMonth: Int?,
    initialDay: Int?,
    initialYear: Int? = null,
    askYear: Boolean = false,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onPick: (month: Int, day: Int, year: Int?) -> Unit,
) {
    var month by rememberSaveable { mutableIntStateOf(initialMonth ?: 0) }
    var day by rememberSaveable { mutableIntStateOf(initialDay ?: 0) }
    var year by rememberSaveable { mutableStateOf(initialYear?.toString() ?: "") }
    val maxDay = if (month == 0) 31 else java.time.Month.of(month).maxLength()
    val locale = Locale.getDefault()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.month), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..12).forEach { m ->
                        FilterChip(month == m, { month = m; if (day > java.time.Month.of(m).maxLength()) day = 0 },
                            { Text(java.time.Month.of(m).getDisplayName(TextStyle.SHORT, locale)) })
                    }
                }
                Text(stringResource(R.string.day), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..maxDay).forEach { d -> FilterChip(day == d, { day = d }, { Text(d.toString()) }) }
                }
                if (askYear) {
                    OutlinedTextField(
                        value = year, onValueChange = { year = it.filter(Char::isDigit).take(4) },
                        label = { Text(stringResource(R.string.year_optional)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(month, day, year.toIntOrNull()?.takeIf { it in 1000..LocalDate.now().year }) }, enabled = month > 0 && day > 0) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = {
            Row {
                if (initialMonth != null) TextButton(onClick = onClear) { Text(stringResource(R.string.clear)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

/** Picks a Hindu date: paksha, month (named the family's way) and tithi. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TithiDialog(
    title: String,
    initial: HinduDate?,
    purnimanta: Boolean,
    onPurnimantaChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
    onPick: (HinduDate) -> Unit,
) {
    var paksha by rememberSaveable { mutableStateOf(initial?.paksha ?: Paksha.KRISHNA) }
    // The month as shown (purnimanta or amanta); converted when saving.
    var shownMonth by rememberSaveable {
        mutableIntStateOf(initial?.let { if (purnimanta) it.purnimantaMonth else it.month } ?: 0)
    }
    var tithi by rememberSaveable { mutableIntStateOf(initial?.tithi ?: 0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.purnimanta_switch), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = purnimanta, onCheckedChange = { now ->
                        // Keep the same date selected: only the dark fortnight's month name differs.
                        if (paksha == Paksha.KRISHNA && shownMonth > 0) {
                            shownMonth = if (now) shownMonth % 12 + 1 else (shownMonth + 10) % 12 + 1
                        }
                        onPurnimantaChange(now)
                    })
                }
                Text(stringResource(R.string.paksha), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Paksha.entries.forEach { p -> FilterChip(paksha == p, { paksha = p }, { Text(pakshaName(p)) }) }
                }
                Text(stringResource(R.string.month), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..12).forEach { m -> FilterChip(shownMonth == m, { shownMonth = m }, { Text(hinduMonthName(m)) }) }
                }
                Text(stringResource(R.string.tithi), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..15).forEach { t -> FilterChip(tithi == t, { tithi = t }, { Text(tithiName(paksha, t)) }) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = shownMonth > 0 && tithi > 0,
                onClick = {
                    onPick(
                        if (purnimanta) HinduDate.fromPurnimanta(shownMonth, paksha, tithi)
                        else HinduDate(shownMonth, paksha, tithi),
                    )
                },
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            Row {
                if (initial != null) TextButton(onClick = onClear) { Text(stringResource(R.string.clear)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
