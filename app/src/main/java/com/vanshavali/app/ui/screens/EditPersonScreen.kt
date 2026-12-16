@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vanshavali.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.Phones
import com.vanshavali.app.ui.components.DayMonthDialog
import com.vanshavali.app.ui.components.NameAndGender
import com.vanshavali.app.ui.components.PersonPickerDialog
import com.vanshavali.app.ui.components.dayMonthLabel
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Person
import java.time.Year

/** Change someone's details. Only a few, simple fields; everything else stays as it was. */
@Composable
fun EditPersonScreen(
    vm: FamilyViewModel,
    snackbar: SnackbarHostState,
    personId: Long,
    onDone: () -> Unit,
) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val meId by vm.me.collectAsStateWithLifecycle()
    val g = graph
    val person = g?.get(personId)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.edit_person)) },
                navigationIcon = { IconButton(onClick = onDone) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (g == null || person == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
        } else {
            PersonForm(
                modifier = Modifier.padding(padding),
                graph = g,
                initial = person,
                isMe = person.id == meId,
                onSave = { vm.save(it) { onDone() } },
                onDelete = { vm.delete(person.id) { onDone() } },
                onMerge = { other -> vm.merge(keepId = other, dropId = person.id); onDone() },
                onUnlink = { other -> vm.unlink(person.id, other) },
                onThisIsMe = { vm.setMe(person.id) },
            )
        }
    }
}

@Composable
fun PersonForm(
    modifier: Modifier,
    graph: FamilyGraph,
    initial: Person,
    isMe: Boolean,
    onSave: (Person) -> Unit,
    onDelete: () -> Unit,
    onMerge: (Long) -> Unit,
    onUnlink: (Long) -> Unit,
    onThisIsMe: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial.givenName) }
    var surname by rememberSaveable { mutableStateOf(initial.surname) }
    var gender by rememberSaveable { mutableStateOf(initial.gender) }
    var living by rememberSaveable { mutableStateOf(initial.isLiving) }
    var birthYear by rememberSaveable { mutableStateOf(initial.birthYear?.toString() ?: "") }
    var deathYear by rememberSaveable { mutableStateOf(initial.deathYear?.toString() ?: "") }
    var phone by rememberSaveable { mutableStateOf(initial.phone?.let { Phones.pretty(it) } ?: "") }
    var birthMonth by rememberSaveable { mutableStateOf(initial.birthMonth) }
    var birthDay by rememberSaveable { mutableStateOf(initial.birthDay) }
    var deathMonth by rememberSaveable { mutableStateOf(initial.deathMonth) }
    var deathDay by rememberSaveable { mutableStateOf(initial.deathDay) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var merging by remember { mutableStateOf(false) }

    val thisYear = Year.now().value
    fun year(s: String): Int? = s.trim().toIntOrNull()?.takeIf { it in 1000..thisYear }
    val birthOk = birthYear.isBlank() || year(birthYear) != null
    val deathOk = living || deathYear.isBlank() || year(deathYear) != null
    val phoneOk = !living || phone.isBlank() || Phones.normalize(phone) != null
    val ok = name.isNotBlank() && birthOk && deathOk && phoneOk
    val numbers = KeyboardOptions(keyboardType = KeyboardType.Number)

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NameAndGender(name, { name = it }, surname, { surname = it }, gender, { gender = it })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.alive), Modifier.weight(1f))
            Switch(checked = living, onCheckedChange = { living = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = birthYear, onValueChange = { birthYear = it.filter(Char::isDigit).take(4) },
                label = { Text(stringResource(R.string.birth_year)) }, isError = !birthOk,
                singleLine = true, keyboardOptions = numbers, modifier = Modifier.weight(1f),
            )
            DateBox(stringResource(R.string.birthday), dayMonthLabel(birthMonth, birthDay), Modifier.weight(1f)) { picking = "birth" }
        }
        if (!living) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = deathYear, onValueChange = { deathYear = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.death_year)) }, isError = !deathOk,
                    singleLine = true, keyboardOptions = numbers, modifier = Modifier.weight(1f),
                )
                DateBox(stringResource(R.string.date_of_passing), dayMonthLabel(deathMonth, deathDay), Modifier.weight(1f)) { picking = "death" }
            }
        } else {
            OutlinedTextField(
                value = phone, onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(18) },
                label = { Text(stringResource(R.string.mobile_optional)) }, isError = !phoneOk,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
        }
        Button(
            onClick = {
                onSave(
                    initial.copy(
                        givenName = name.trim(), surname = surname.trim(), gender = gender, isLiving = living,
                        birthYear = year(birthYear), deathYear = if (living) null else year(deathYear),
                        phone = if (living) Phones.normalize(phone) else initial.phone,
                        birthMonth = birthMonth, birthDay = birthDay,
                        deathMonth = if (living) null else deathMonth, deathDay = if (living) null else deathDay,
                    ),
                )
            },
            enabled = ok,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(stringResource(R.string.save)) }

        if (!isMe && living) {
            OutlinedButton(onClick = onThisIsMe, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.yes_this_is_me)) }
        }

        // Fixing mistakes
        HorizontalDivider(Modifier.padding(top = 8.dp))
        Text(stringResource(R.string.fix_mistakes), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        val linked = (graph.parents(initial.id) + graph.spouses(initial.id) + graph.children(initial.id)).distinctBy { it.id }
        linked.forEach { other ->
            ListItem(
                headlineContent = { Text(other.displayName) },
                trailingContent = { TextButton(onClick = { onUnlink(other.id) }) { Text(stringResource(R.string.remove_link)) } },
            )
        }
        OutlinedButton(onClick = { merging = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.entered_twice)) }
        TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.delete_person, initial.givenName), color = MaterialTheme.colorScheme.error)
        }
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
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title, initial.displayName)) },
            text = { Text(stringResource(R.string.delete_body)) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (merging) {
        PersonPickerDialog(
            graph = graph,
            title = stringResource(R.string.same_person_as, initial.givenName),
            exclude = setOf(initial.id),
            onDismiss = { merging = false },
            onPick = { merging = false; onMerge(it.id) },
        )
    }
}

@Composable
private fun DateBox(label: String, value: String?, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value ?: stringResource(R.string.tap_to_set), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
