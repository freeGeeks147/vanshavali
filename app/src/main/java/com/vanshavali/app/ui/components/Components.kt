package com.vanshavali.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.vanshavali.app.R
import com.vanshavali.app.ui.theme.genderTint
import com.vanshavali.core.gotra.GotraAdvisor
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Person

@Composable
fun PersonAvatar(person: Person, size: Dp = 40.dp) {
    val initials = listOf(person.givenName, person.surname)
        .mapNotNull { it.trim().firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifEmpty { "?" }
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(genderTint(person.gender, isSystemInDarkTheme())),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.38f).sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** "1950 – 2010 · Kashyap · Sikar" */
fun personSummary(graph: FamilyGraph, person: Person): String = listOfNotNull(
    person.lifeSpan.ifEmpty { null },
    GotraAdvisor.effectiveGotra(graph, person.id),
    person.nativePlace?.ifBlank { null },
).joinToString(" · ")

@Composable
fun PersonListItem(
    graph: FamilyGraph,
    person: Person,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
    /** How the person is related to the user, e.g. "Chacha (father's brother)". */
    relation: String? = null,
) {
    val summary = personSummary(graph, person)
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { PersonAvatar(person) },
        headlineContent = { Text(person.displayName) },
        overlineContent = relation?.let { { Text(it, color = MaterialTheme.colorScheme.primary) } },
        supportingContent = summary.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
        trailingContent = trailing,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        placeholder = { Text(stringResource(R.string.search_hint)) },
    )
}

/** Full-screen-ish dialog to choose one person from the family. */
@Composable
fun PersonPickerDialog(
    graph: FamilyGraph,
    title: String,
    exclude: Set<Long> = emptySet(),
    onDismiss: () -> Unit,
    onPick: (Person) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(graph, query, exclude) { graph.search(query).filter { it.id !in exclude } }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
            Column(Modifier.padding(16.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                SearchField(query, { query = it }, Modifier.padding(vertical = 12.dp))
                if (results.isEmpty()) {
                    Text(stringResource(R.string.no_matches), Modifier.padding(16.dp))
                } else {
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(results, key = { it.id }) { p ->
                            PersonListItem(graph, p, onClick = { onPick(p) })
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }
}

/** A button-like field that shows the chosen person and opens a picker. */
@Composable
fun PersonField(label: String, graph: FamilyGraph, selected: Person?, onSelect: (Person) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier.fillMaxWidth().clickable { open = true },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected != null) PersonAvatar(selected, 32.dp)
            Column(Modifier.padding(start = if (selected != null) 12.dp else 0.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium)
                Text(selected?.displayName ?: stringResource(R.string.tap_to_choose), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    if (open) {
        PersonPickerDialog(graph, label, onDismiss = { open = false }, onPick = { onSelect(it); open = false })
    }
}
