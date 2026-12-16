package com.vanshavali.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.components.PersonListItem
import com.vanshavali.app.ui.components.SearchField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: FamilyViewModel,
    snackbar: SnackbarHostState,
    onOpenPerson: (Long) -> Unit,
    onAddPerson: () -> Unit,
    onRelationship: () -> Unit,
    onGotra: () -> Unit,
    onBackup: () -> Unit,
    onSharing: () -> Unit,
) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val canEdit by vm.canEdit.collectAsStateWithLifecycle()
    val familyName by vm.familyName.collectAsStateWithLifecycle()
    val isShared by vm.isShared.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.app_name))
                        Text(
                            if (isShared) familyName ?: "…" else stringResource(R.string.this_phone_only),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.family_sharing)) }, onClick = { menuOpen = false; onSharing() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.relationship_finder)) }, onClick = { menuOpen = false; onRelationship() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.gotra_check)) }, onClick = { menuOpen = false; onGotra() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.backup_export)) }, onClick = { menuOpen = false; onBackup() })
                    }
                },
            )
        },
        floatingActionButton = {
            if (graph?.isEmpty() == false && canEdit) {
                ExtendedFloatingActionButton(
                    onClick = onAddPerson,
                    icon = { Icon(Icons.Filled.Add, null) },
                    text = { Text(stringResource(R.string.add_person)) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val g = graph
        when {
            g == null -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            g.isEmpty() -> EmptyFamily(Modifier.padding(padding), canEdit, onAddPerson, onBackup, onSharing)
            else -> {
                val results = remember(g, query) { g.search(query) }
                Column(Modifier.padding(padding)) {
                    Text(
                        stringResource(R.string.family_stats, g.size, g.generationCount()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(results, key = { it.id }) { person ->
                            PersonListItem(g, person, onClick = { onOpenPerson(person.id) })
                        }
                        if (results.isEmpty()) item { Text(stringResource(R.string.no_matches), Modifier.padding(24.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyFamily(modifier: Modifier, canEdit: Boolean, onAddPerson: () -> Unit, onBackup: () -> Unit, onSharing: () -> Unit) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(stringResource(R.string.welcome_body), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (canEdit) {
            Button(onClick = onAddPerson) { Text(stringResource(R.string.start_with_yourself)) }
            androidx.compose.material3.TextButton(onClick = onBackup) { Text(stringResource(R.string.restore_backup)) }
        }
        androidx.compose.material3.TextButton(onClick = onSharing) { Text(stringResource(R.string.join_family_hint)) }
    }
}
