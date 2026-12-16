@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.vanshavali.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vanshavali.app.R
import com.vanshavali.app.ui.Phones
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.graph.Relatives
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person

/** Name, surname and male / female, as one block used by every form. */
@Composable
fun NameAndGender(
    name: String,
    onName: (String) -> Unit,
    surname: String,
    onSurname: (String) -> Unit,
    gender: Gender,
    onGender: ((Gender) -> Unit)?,
    focus: FocusRequester? = null,
) {
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = name, onValueChange = onName,
                label = { Text(stringResource(R.string.name)) },
                singleLine = true, keyboardOptions = words,
                modifier = Modifier.weight(1f).let { m -> focus?.let { m.focusRequester(it) } ?: m },
            )
            OutlinedTextField(
                value = surname, onValueChange = onSurname,
                label = { Text(stringResource(R.string.surname)) },
                singleLine = true, keyboardOptions = words,
                modifier = Modifier.weight(1f),
            )
        }
        if (onGender != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(gender == Gender.MALE, { onGender(Gender.MALE) }, { Text(stringResource(R.string.male)) }, Modifier.weight(1f))
                FilterChip(gender == Gender.FEMALE, { onGender(Gender.FEMALE) }, { Text(stringResource(R.string.female)) }, Modifier.weight(1f))
            }
        }
    }
}

/** The quick "add a relative" form, in a dialog. */
@Composable
fun AddRelativeDialog(
    graph: FamilyGraph,
    of: Person,
    kind: RelationKind,
    onDismiss: () -> Unit,
    onSave: (RelationKind, Person) -> Unit,
    onPickExisting: (RelationKind, Long) -> Unit,
) {
    var picking by remember { mutableStateOf<RelationKind?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            AddRelativeForm(
                graph = graph, of = of, kind = kind,
                onDismiss = onDismiss, onSave = onSave,
                onPickExisting = { picking = it },
                autoFocus = true,
            )
        }
    }
    picking?.let { k ->
        PersonPickerDialog(
            graph = graph,
            title = stringResource(R.string.choose_existing),
            exclude = setOf(of.id),
            onDismiss = { picking = null },
            onPick = { onPickExisting(k, it.id); picking = null },
        )
    }
}

/**
 * The form inside [AddRelativeDialog]: for a child or sibling the user first says son or
 * daughter (brother or sister). Only the name is required.
 */
@Composable
fun AddRelativeForm(
    graph: FamilyGraph,
    of: Person,
    kind: RelationKind,
    onDismiss: () -> Unit,
    onSave: (RelationKind, Person) -> Unit,
    onPickExisting: (RelationKind) -> Unit,
    autoFocus: Boolean = false,
) {
    // Son and brother stand for "child" and "sibling" until the user picks.
    var chosen by rememberSaveable { mutableStateOf(kind) }
    val askGender = kind.isChild || kind.isSibling
    var genderPicked by rememberSaveable { mutableStateOf(!askGender) }
    val prefill = remember(chosen) { Relatives.prefill(graph, of.id, chosen) }
    var name by rememberSaveable { mutableStateOf("") }
    var surname by rememberSaveable(chosen) { mutableStateOf(prefill.surname) }
    var living by rememberSaveable { mutableStateOf(true) }
    var phone by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val gender = when (chosen) {
        RelationKind.SPOUSE -> if (of.gender == Gender.FEMALE) Gender.MALE else if (of.gender == Gender.MALE) Gender.FEMALE else Gender.UNKNOWN
        else -> chosen.gender ?: Gender.UNKNOWN
    }
    val phoneOk = phone.isBlank() || Phones.normalize(phone) != null

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val what = if (chosen == RelationKind.SPOUSE) spouseLabel(of.gender) else relationLabel(chosen)
        Text(
            if (askGender && !genderPicked) stringResource(if (kind.isChild) R.string.add_child_of else R.string.add_sibling_of, of.givenName)
            else stringResource(R.string.add_relation_of, what, of.givenName),
            style = MaterialTheme.typography.titleLarge,
        )
        if (askGender) {
            val (male, female) = if (kind.isChild) RelationKind.SON to RelationKind.DAUGHTER else RelationKind.BROTHER to RelationKind.SISTER
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = genderPicked && chosen == male, onClick = { chosen = male; genderPicked = true },
                    label = { Text(relationLabel(male).replaceFirstChar { it.uppercase() }) }, modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = genderPicked && chosen == female, onClick = { chosen = female; genderPicked = true },
                    label = { Text(relationLabel(female).replaceFirstChar { it.uppercase() }) }, modifier = Modifier.weight(1f),
                )
            }
        }
        if (genderPicked) {
            NameAndGender(name, { name = it }, surname, { surname = it }, gender, onGender = null, focus = focus)
            if (autoFocus) LaunchedEffect(chosen) { runCatching { focus.requestFocus() } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.alive), Modifier.weight(1f))
                Switch(checked = living, onCheckedChange = { living = it })
            }
            if (living) {
                OutlinedTextField(
                    value = phone, onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(18) },
                    label = { Text(stringResource(R.string.mobile_optional)) },
                    isError = !phoneOk,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onPickExisting(chosen) }, enabled = genderPicked) {
                Text(stringResource(R.string.already_added))
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                Button(
                    onClick = {
                        onSave(
                            chosen,
                            Person(
                                givenName = name.trim(), surname = surname.trim(), gender = gender, isLiving = living,
                                phone = if (living) Phones.normalize(phone) else null,
                            ),
                        )
                    },
                    enabled = genderPicked && name.isNotBlank() && phoneOk,
                ) { Text(stringResource(R.string.add)) }
            }
        }
    }
}
