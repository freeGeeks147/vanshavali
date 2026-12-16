package com.vanshavali.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.components.EventRow
import com.vanshavali.app.ui.components.PersonListItem
import com.vanshavali.app.ui.components.PersonPickerDialog
import com.vanshavali.app.ui.components.QuestionCard
import com.vanshavali.app.ui.components.SearchField
import com.vanshavali.app.ui.components.SectionTitle
import com.vanshavali.app.ui.components.relationToAdd
import com.vanshavali.app.ui.components.shortDate
import com.vanshavali.core.graph.RelationKind
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: FamilyViewModel,
    snackbar: SnackbarHostState,
    onOpenPerson: (Long) -> Unit,
    onAddPerson: () -> Unit,
    onEditPerson: (Long) -> Unit,
    onAddRelative: (Long, RelationKind) -> Unit,
    onUpcoming: () -> Unit,
    onRelationship: () -> Unit,
    onGotra: () -> Unit,
    onBackup: () -> Unit,
    onSharing: () -> Unit,
) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val canEdit by vm.canEdit.collectAsStateWithLifecycle()
    val familyName by vm.familyName.collectAsStateWithLifecycle()
    val isShared by vm.isShared.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val me by vm.me.collectAsStateWithLifecycle()
    val relations by vm.relationsToMe.collectAsStateWithLifecycle()
    val purnimanta by vm.purnimanta.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var pickingMe by remember { mutableStateOf(false) }

    AskForNotifications()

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
                        DropdownMenuItem(text = { Text(stringResource(R.string.upcoming)) }, onClick = { menuOpen = false; onUpcoming() })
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
            g.isEmpty() -> EmptyFamily(Modifier.padding(padding), canEdit, isShared, onAddPerson, onBackup, onSharing)
            else -> {
                val results = remember(g, query) { g.search(query) }
                LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                    val t = today
                    if (query.isEmpty()) {
                        if (me == null) item(key = "who") { WhoAreYouCard(onPick = { pickingMe = true }) }
                        if (t != null) {
                            val range = t.pitruPaksha
                            if (range != null && !t.date.isBefore(range.start.minusDays(15))) {
                                item(key = "pitru") { PitruPakshaBanner(range, t.date, onClick = onUpcoming) }
                            }
                            val soon = t.events.filter { !it.date.isAfter(t.date.plusDays(7)) }
                            item(key = "todayTitle") { SectionTitle(stringResource(R.string.today_in_family)) }
                            if (soon.isEmpty()) {
                                item(key = "nothing") {
                                    Text(
                                        stringResource(R.string.nothing_this_week),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            items(soon.take(6), key = { "e${it.date}-${it.kind}-${it.personIds}" }) { e ->
                                EventRow(e, g, t.date, purnimanta, relations, onOpenPerson)
                            }
                            item(key = "allUpcoming") {
                                TextButton(onClick = onUpcoming, modifier = Modifier.padding(horizontal = 8.dp)) {
                                    Text(stringResource(R.string.see_upcoming))
                                }
                            }
                            val q = t.question
                            if (q != null && canEdit) {
                                item(key = "question") {
                                    QuestionCard(q, g, onAnswer = {
                                        val kind = q.relationToAdd()
                                        if (kind != null) onAddRelative(q.personId, kind) else onEditPerson(q.personId)
                                    })
                                }
                            }
                        }
                        item(key = "peopleTitle") { SectionTitle(stringResource(R.string.family_members)) }
                    }
                    item(key = "stats") {
                        Text(
                            stringResource(R.string.family_stats, g.size, g.generationCount()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                    item(key = "search") { SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                    items(results, key = { it.id }) { person ->
                        PersonListItem(
                            g, person, onClick = { onOpenPerson(person.id) },
                            relation = if (person.id == me) stringResource(R.string.you) else relations[person.id]?.let { relationText(it) },
                        )
                    }
                    if (results.isEmpty()) item { Text(stringResource(R.string.no_matches), Modifier.padding(24.dp)) }
                    item { Box(Modifier.padding(40.dp)) } // room for the add button
                }
                if (pickingMe) {
                    PersonPickerDialog(
                        graph = g,
                        title = stringResource(R.string.which_is_you),
                        onDismiss = { pickingMe = false },
                        onPick = { vm.setMe(it.id); pickingMe = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun WhoAreYouCard(onPick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.which_is_you), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.which_is_you_explain), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onPick) { Text(stringResource(R.string.choose_yourself)) }
        }
    }
}

@Composable
fun PitruPakshaBanner(range: ClosedRange<LocalDate>, today: LocalDate, onClick: (() -> Unit)? = null) {
    val inside = !today.isBefore(range.start) && !today.isAfter(range.endInclusive)
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🙏 " + stringResource(R.string.pitru_paksha), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(
                    if (inside) R.string.pitru_paksha_now else R.string.pitru_paksha_soon,
                    shortDate(range.start), shortDate(range.endInclusive),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (onClick != null) OutlinedButton(onClick = onClick) { Text(stringResource(R.string.see_shraddh_dates)) }
        }
    }
}

/** On Android 13 and newer, ask once whether the app may send the morning reminders. */
@Composable
private fun AskForNotifications() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted && !prefs.getBoolean("asked_notifications", false)) {
            prefs.edit().putBoolean("asked_notifications", true).apply()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun EmptyFamily(
    modifier: Modifier,
    canEdit: Boolean,
    isShared: Boolean,
    onAddPerson: () -> Unit,
    onBackup: () -> Unit,
    onSharing: () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(stringResource(R.string.welcome_body), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (!isShared) {
            // Most people arrive because a relative added them: signing in brings them straight in.
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.invited_title), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Text(stringResource(R.string.invited_body), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    Button(onClick = onSharing) { Text(stringResource(R.string.sign_in_with_mobile)) }
                }
            }
        }
        if (canEdit) {
            OutlinedButton(onClick = onAddPerson) { Text(stringResource(R.string.start_with_yourself)) }
            TextButton(onClick = onBackup) { Text(stringResource(R.string.restore_backup)) }
        }
    }
}
