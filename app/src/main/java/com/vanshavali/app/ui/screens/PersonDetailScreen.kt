package com.vanshavali.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.components.PersonAvatar
import com.vanshavali.app.ui.components.PersonListItem
import com.vanshavali.app.ui.components.PersonPickerDialog
import com.vanshavali.app.ui.components.SectionTitle
import com.vanshavali.core.gotra.GotraAdvisor
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.model.Person

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PersonDetailScreen(
    vm: FamilyViewModel,
    snackbar: SnackbarHostState,
    personId: Long,
    onBack: () -> Unit,
    onOpenPerson: (Long) -> Unit,
    onEdit: () -> Unit,
    onAddRelative: (RelationKind) -> Unit,
    onTree: (TreeMode) -> Unit,
    onRelationship: () -> Unit,
    onGotra: () -> Unit,
) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val canEdit by vm.canEdit.collectAsStateWithLifecycle()
    val g = graph
    val person = g?.get(personId)
    var confirmDelete by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf<Pair<String, List<RelationKind>>?>(null) }
    var left by remember { mutableStateOf(false) }
    var seen by remember { mutableStateOf(false) }

    // The person was deleted (here or by an import): leave the screen, once. A person who was
    // just created may not be in the data yet, so only leave after having seen them.
    LaunchedEffect(g, person) {
        if (person != null) {
            seen = true
        } else if (g != null && seen && !left) {
            left = true
            onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(person?.displayName ?: "") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    if (canEdit) {
                        IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, stringResource(R.string.edit)) }
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (g == null || person == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
        } else Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            ProfileCard(g, person)

            FlowRow(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(onClick = { onTree(TreeMode.DESCENDANTS) }) { Text(stringResource(R.string.family_tree)) }
                FilledTonalButton(onClick = { onTree(TreeMode.ANCESTORS) }) { Text(stringResource(R.string.ancestors)) }
                OutlinedButton(onClick = onRelationship) { Text(stringResource(R.string.find_relationship)) }
                OutlinedButton(onClick = onGotra) { Text(stringResource(R.string.gotra_check)) }
            }

            RelativesSection(
                title = stringResource(R.string.parents),
                canEdit = canEdit, graph = g, people = g.parents(personId), selfId = personId,
                onOpen = onOpenPerson, onUnlink = { vm.unlink(personId, it) },
                addActions = buildList {
                    if (g.father(personId) == null) add(RelationKind.FATHER)
                    if (g.mother(personId) == null) add(RelationKind.MOTHER)
                },
                onAdd = onAddRelative, onLink = { title, kinds -> linking = title to kinds },
            )
            RelativesSection(
                title = stringResource(R.string.spouses),
                canEdit = canEdit, graph = g, people = g.spouses(personId), selfId = personId,
                onOpen = onOpenPerson, onUnlink = { vm.unlink(personId, it) },
                addActions = listOf(RelationKind.SPOUSE),
                onAdd = onAddRelative, onLink = { title, kinds -> linking = title to kinds },
            )
            RelativesSection(
                title = stringResource(R.string.children),
                canEdit = canEdit, graph = g, people = g.children(personId), selfId = personId,
                onOpen = onOpenPerson, onUnlink = { vm.unlink(personId, it) },
                addActions = listOf(RelationKind.SON, RelationKind.DAUGHTER),
                onAdd = onAddRelative, onLink = { title, kinds -> linking = title to kinds },
            )
            RelativesSection(
                title = stringResource(R.string.siblings),
                canEdit = canEdit, graph = g, people = g.siblings(personId), selfId = personId,
                onOpen = onOpenPerson, onUnlink = null, // siblings are linked through parents
                addActions = listOf(RelationKind.BROTHER, RelationKind.SISTER),
                onAdd = onAddRelative, onLink = { title, kinds -> linking = title to kinds },
            )
            Box(Modifier.padding(24.dp))
        }
    }

    if (confirmDelete && person != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title, person.displayName)) },
            text = { Text(stringResource(R.string.delete_body)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(personId) {} }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    val link = linking
    if (link != null && g != null) {
        val (sectionTitle, kinds) = link
        PersonPickerDialog(
            graph = g,
            title = stringResource(R.string.link_existing_as, sectionTitle),
            exclude = setOf(personId),
            onDismiss = { linking = null },
            onPick = { picked ->
                // Father or mother, son or daughter: decided by the chosen person's gender.
                val kind = kinds.firstOrNull { it.gender == picked.gender } ?: kinds.first()
                vm.link(personId, kind, picked.id)
                linking = null
            },
        )
    }
}

@Composable
private fun ProfileCard(g: FamilyGraph, person: Person) {
    Card(Modifier.fillMaxWidth().padding(16.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            PersonAvatar(person, 64.dp)
            Column(Modifier.padding(start = 16.dp)) {
                Text(person.displayName, style = MaterialTheme.typography.headlineSmall)
                val status = if (person.isLiving) "" else stringResource(R.string.late_marker)
                if (person.lifeSpan.isNotEmpty() || status.isNotEmpty()) {
                    Text(listOf(person.lifeSpan, status).filter { it.isNotEmpty() }.joinToString(" · "))
                }
            }
        }
        HorizontalDivider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val gotra = GotraAdvisor.effectiveGotra(g, person.id)
            val source = GotraAdvisor.gotraSource(g, person.id)
            InfoRow(
                stringResource(R.string.gotra),
                when {
                    gotra == null -> stringResource(R.string.not_recorded)
                    source != null && source.id != person.id -> stringResource(R.string.gotra_inherited, gotra, source.displayName)
                    else -> gotra
                },
            )
            GotraAdvisor.marriedGotra(g, person.id)?.let { married ->
                if (married != gotra) InfoRow(stringResource(R.string.married_gotra), married)
            }
            person.nativePlace?.let { InfoRow(stringResource(R.string.native_place), it) }
            person.kuldevta?.let { InfoRow(stringResource(R.string.kuldevta), it) }
            person.notes?.let { InfoRow(stringResource(R.string.notes), it) }
            val line = g.paternalLine(person.id)
            if (line.size > 2) {
                InfoRow(stringResource(R.string.paternal_line), line.joinToString(" ← ") { it.givenName })
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RelativesSection(
    title: String,
    canEdit: Boolean,
    graph: FamilyGraph,
    people: List<Person>,
    selfId: Long,
    onOpen: (Long) -> Unit,
    onUnlink: ((Long) -> Unit)?,
    addActions: List<RelationKind>,
    onAdd: (RelationKind) -> Unit,
    onLink: (String, List<RelationKind>) -> Unit,
) {
    SectionTitle(title)
    people.forEach { p ->
        PersonListItem(graph, p, onClick = { onOpen(p.id) }, trailing = onUnlink?.takeIf { canEdit }?.let { unlink ->
            {
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.remove_link)) },
                            onClick = { menu = false; unlink(p.id) },
                        )
                    }
                }
            }
        })
    }
    if (canEdit) FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        addActions.forEach { kind ->
            AssistChip(
                onClick = { onAdd(kind) },
                label = { Text(stringResource(R.string.add_relation, relationLabel(kind))) },
                leadingIcon = { Icon(Icons.Filled.Add, null) },
            )
        }
        if (addActions.isNotEmpty()) {
            AssistChip(
                onClick = { onLink(title, addActions) },
                label = { Text(stringResource(R.string.link_existing)) },
            )
        }
    }
}

@Composable
fun relationLabel(kind: RelationKind): String = stringResource(
    when (kind) {
        RelationKind.FATHER -> R.string.rel_father
        RelationKind.MOTHER -> R.string.rel_mother
        RelationKind.SPOUSE -> R.string.rel_spouse
        RelationKind.SON -> R.string.rel_son
        RelationKind.DAUGHTER -> R.string.rel_daughter
        RelationKind.BROTHER -> R.string.rel_brother
        RelationKind.SISTER -> R.string.rel_sister
    },
)
