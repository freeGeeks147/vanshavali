package com.vanshavali.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.Phones
import com.vanshavali.app.ui.components.DayMonthDialog
import com.vanshavali.app.ui.components.TithiDialog
import com.vanshavali.app.ui.components.dayMonthLabel
import com.vanshavali.app.ui.components.hinduDateLabel
import com.vanshavali.core.calendar.FamilyCalendar
import com.vanshavali.core.model.HinduDate
import androidx.compose.foundation.clickable
import androidx.compose.material3.Surface
import com.vanshavali.core.gotra.GotraAdvisor
import com.vanshavali.core.gotra.GotraNames
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.graph.Relatives
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person
import java.time.Year

/**
 * Add a person, add a relative of [ofId] ([relation]), or edit [personId].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditPersonScreen(
    vm: FamilyViewModel,
    snackbar: SnackbarHostState,
    personId: Long?,
    ofId: Long?,
    relation: RelationKind?,
    onDone: (Long) -> Unit,
    onCancel: () -> Unit,
) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val g = graph
    val of = ofId?.let { g?.get(it) }
    val title = when {
        personId != null -> stringResource(R.string.edit_person)
        relation != null && of != null -> stringResource(R.string.add_relation_of, relationLabel(relation), of.givenName)
        else -> stringResource(R.string.add_person)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (g == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
        } else {
            // Computed once the data is loaded; the form keeps its own state afterwards.
            val initial = remember(g.isEmpty()) {
                when {
                    personId != null -> g[personId] ?: Person(givenName = "")
                    ofId != null && relation != null -> Relatives.prefill(g, ofId, relation)
                    else -> Person(givenName = "")
                }
            }
            val purnimanta by vm.purnimanta.collectAsStateWithLifecycle()
            PersonForm(
                modifier = Modifier.padding(padding),
                purnimanta = purnimanta,
                onPurnimantaChange = vm::setPurnimanta,
                initial = initial,
                // Gotra a new child/sibling would inherit, shown as a hint under the field.
                inheritedGotra = inheritedGotraHint(g, personId, ofId, relation),
                onSave = { person ->
                    vm.save(person, isNew = personId == null, ofId = ofId, kind = relation, onSaved = onDone)
                },
            )
        }
    }
}

private fun inheritedGotraHint(g: FamilyGraph, personId: Long?, ofId: Long?, relation: RelationKind?): String? = when {
    personId != null -> g.father(personId)?.let { GotraAdvisor.effectiveGotra(g, it.id) }
    ofId == null || relation == null -> null
    relation.isChild -> {
        val of = g[ofId]
        val father = if (of?.gender == Gender.FEMALE) g.spouses(ofId).singleOrNull() else of
        father?.let { GotraAdvisor.effectiveGotra(g, it.id) }
    }
    relation.isSibling -> g.father(ofId)?.let { GotraAdvisor.effectiveGotra(g, it.id) }
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonForm(
    modifier: Modifier,
    purnimanta: Boolean,
    onPurnimantaChange: (Boolean) -> Unit,
    initial: Person,
    inheritedGotra: String?,
    onSave: (Person) -> Unit,
) {
    var givenName by rememberSaveable { mutableStateOf(initial.givenName) }
    var surname by rememberSaveable { mutableStateOf(initial.surname) }
    var gender by rememberSaveable { mutableStateOf(initial.gender) }
    var isLiving by rememberSaveable { mutableStateOf(initial.isLiving) }
    var birthYear by rememberSaveable { mutableStateOf(initial.birthYear?.toString() ?: "") }
    var deathYear by rememberSaveable { mutableStateOf(initial.deathYear?.toString() ?: "") }
    var gotra by rememberSaveable { mutableStateOf(initial.gotra ?: "") }
    var nativePlace by rememberSaveable { mutableStateOf(initial.nativePlace ?: "") }
    var kuldevta by rememberSaveable { mutableStateOf(initial.kuldevta ?: "") }
    var notes by rememberSaveable { mutableStateOf(initial.notes ?: "") }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var phone by rememberSaveable { mutableStateOf(initial.phone?.let { Phones.pretty(it) } ?: "") }
    var birthMonth by rememberSaveable { mutableStateOf(initial.birthMonth) }
    var birthDay by rememberSaveable { mutableStateOf(initial.birthDay) }
    var deathMonth by rememberSaveable { mutableStateOf(initial.deathMonth) }
    var deathDay by rememberSaveable { mutableStateOf(initial.deathDay) }
    var deathTithi by rememberSaveable { mutableStateOf(initial.deathTithi?.encode()) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) } // "birth", "death" or "tithi"

    val thisYear = Year.now().value
    fun parseYear(s: String): Int? = s.trim().toIntOrNull()
    fun yearError(s: String): Boolean = s.isNotBlank() && parseYear(s).let { it == null || it < 1000 || it > thisYear }
    val nameError = givenName.isBlank()
    val birthError = yearError(birthYear)
    val deathError = !isLiving && (yearError(deathYear) ||
        (parseYear(birthYear) != null && parseYear(deathYear) != null && parseYear(deathYear)!! < parseYear(birthYear)!!))
    val phoneError = isLiving && phone.isNotBlank() && Phones.normalize(phone) == null
    val hasErrors = nameError || birthError || deathError || phoneError

    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
    val numbers = KeyboardOptions(keyboardType = KeyboardType.Number)

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = givenName, onValueChange = { givenName = it },
            label = { Text(stringResource(R.string.given_name)) },
            isError = showErrors && nameError,
            supportingText = { if (showErrors && nameError) Text(stringResource(R.string.err_name_required)) },
            singleLine = true, keyboardOptions = words, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = surname, onValueChange = { surname = it },
            label = { Text(stringResource(R.string.surname)) },
            singleLine = true, keyboardOptions = words, modifier = Modifier.fillMaxWidth(),
        )

        Text(stringResource(R.string.gender), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Gender.MALE to R.string.male, Gender.FEMALE to R.string.female, Gender.UNKNOWN to R.string.unknown).forEach { (value, label) ->
                FilterChip(selected = gender == value, onClick = { gender = value }, label = { Text(stringResource(label)) })
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.living), Modifier.weight(1f))
            Switch(checked = isLiving, onCheckedChange = { isLiving = it })
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = birthYear, onValueChange = { birthYear = it.filter(Char::isDigit).take(4) },
                label = { Text(stringResource(R.string.birth_year)) },
                isError = showErrors && birthError,
                singleLine = true, keyboardOptions = numbers, modifier = Modifier.weight(1f),
            )
            if (!isLiving) {
                OutlinedTextField(
                    value = deathYear, onValueChange = { deathYear = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.death_year)) },
                    isError = showErrors && deathError,
                    singleLine = true, keyboardOptions = numbers, modifier = Modifier.weight(1f),
                )
            }
        }
        Text(stringResource(R.string.year_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        DateRow(
            label = stringResource(R.string.birthday),
            value = dayMonthLabel(birthMonth, birthDay),
            hint = stringResource(R.string.birthday_hint),
            onClick = { picking = "birth" },
        )
        if (!isLiving) {
            DateRow(
                label = stringResource(R.string.date_of_passing),
                value = dayMonthLabel(deathMonth, deathDay),
                hint = stringResource(R.string.date_of_passing_hint),
                onClick = { picking = "death" },
            )
            // The tithi: as recorded, or worked out from the full date of passing.
            val recorded = HinduDate.decode(deathTithi)
            val estimated = remember(deathYear, deathMonth, deathDay, recorded) {
                if (recorded != null) null
                else FamilyCalendar.deathTithi(
                    Person(givenName = "", isLiving = false, deathYear = parseYear(deathYear), deathMonth = deathMonth, deathDay = deathDay),
                )?.first
            }
            DateRow(
                label = stringResource(R.string.tithi_of_passing),
                value = recorded?.let { hinduDateLabel(it, purnimanta) },
                hint = estimated?.let { stringResource(R.string.tithi_estimated, hinduDateLabel(it, purnimanta)) }
                    ?: stringResource(R.string.tithi_of_passing_hint),
                onClick = { picking = "tithi" },
            )
        }
        if (isLiving) {
            OutlinedTextField(
                value = phone, onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(18) },
                label = { Text(stringResource(R.string.mobile_number)) },
                prefix = { if (!phone.trim().startsWith("+")) Text("+91 ") },
                isError = showErrors && phoneError,
                supportingText = { Text(stringResource(if (showErrors && phoneError) R.string.err_phone else R.string.phone_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
        }

        OutlinedTextField(
            value = gotra, onValueChange = { gotra = it },
            label = { Text(stringResource(R.string.gotra)) },
            supportingText = {
                Text(
                    if (gotra.isBlank() && inheritedGotra != null) stringResource(R.string.gotra_will_inherit, inheritedGotra)
                    else stringResource(R.string.gotra_hint),
                )
            },
            singleLine = true, keyboardOptions = words, modifier = Modifier.fillMaxWidth(),
        )
        val suggestions = remember(gotra) { GotraNames.suggest(gotra) }
        if (suggestions.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                suggestions.forEach { s -> SuggestionChip(onClick = { gotra = s }, label = { Text(s) }) }
            }
        }

        OutlinedTextField(
            value = nativePlace, onValueChange = { nativePlace = it },
            label = { Text(stringResource(R.string.native_place)) },
            supportingText = { Text(stringResource(R.string.native_place_hint)) },
            singleLine = true, keyboardOptions = words, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = kuldevta, onValueChange = { kuldevta = it },
            label = { Text(stringResource(R.string.kuldevta)) },
            singleLine = true, keyboardOptions = words, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = notes, onValueChange = { notes = it },
            label = { Text(stringResource(R.string.notes)) },
            minLines = 3, modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = {
                showErrors = true
                if (!hasErrors) {
                    onSave(
                        initial.copy(
                            givenName = givenName.trim(),
                            surname = surname.trim(),
                            gender = gender,
                            isLiving = isLiving,
                            birthYear = parseYear(birthYear),
                            deathYear = if (isLiving) null else parseYear(deathYear),
                            gotra = gotra.trim().ifEmpty { null },
                            nativePlace = nativePlace.trim().ifEmpty { null },
                            kuldevta = kuldevta.trim().ifEmpty { null },
                            notes = notes.trim().ifEmpty { null },
                            phone = if (isLiving) Phones.normalize(phone) else initial.phone,
                            birthMonth = birthMonth,
                            birthDay = birthDay,
                            deathMonth = if (isLiving) null else deathMonth,
                            deathDay = if (isLiving) null else deathDay,
                            deathTithi = if (isLiving) null else HinduDate.decode(deathTithi),
                        ),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.save)) }
    }

    when (picking) {
        "birth" -> DayMonthDialog(
            title = stringResource(R.string.birthday), initialMonth = birthMonth, initialDay = birthDay,
            onDismiss = { picking = null },
            onClear = { birthMonth = null; birthDay = null; picking = null },
            onPick = { m, d, _ -> birthMonth = m; birthDay = d; picking = null },
        )
        "death" -> DayMonthDialog(
            title = stringResource(R.string.date_of_passing), initialMonth = deathMonth, initialDay = deathDay,
            onDismiss = { picking = null },
            onClear = { deathMonth = null; deathDay = null; picking = null },
            onPick = { m, d, _ -> deathMonth = m; deathDay = d; picking = null },
        )
        "tithi" -> TithiDialog(
            title = stringResource(R.string.tithi_of_passing), initial = HinduDate.decode(deathTithi),
            purnimanta = purnimanta, onPurnimantaChange = onPurnimantaChange,
            onDismiss = { picking = null },
            onClear = { deathTithi = null; picking = null },
            onPick = { deathTithi = it.encode(); picking = null },
        )
    }
}

/** A tappable row showing a date (or a hint when it is not set). */
@Composable
private fun DateRow(label: String, value: String?, hint: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value ?: stringResource(R.string.tap_to_set), style = MaterialTheme.typography.bodyLarge)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
