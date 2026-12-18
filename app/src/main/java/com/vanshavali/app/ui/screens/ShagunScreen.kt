@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.vanshavali.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.ShagunViewModel
import com.vanshavali.app.ui.components.PersonPickerDialog
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.shagun.Shagun
import com.vanshavali.core.shagun.ShagunEntry
import com.vanshavali.core.shagun.ShagunLedger
import com.vanshavali.core.shagun.ShagunOccasion
import com.vanshavali.core.shagun.ShagunWay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The register, by person or by function. */
@Composable
fun ShagunScreen(
    shagunVm: ShagunViewModel,
    snackbar: SnackbarHostState,
    bottomBar: @Composable () -> Unit,
    onAdd: () -> Unit,
) {
    val entries by shagunVm.entries.collectAsStateWithLifecycle()
    ShagunContent(entries, snackbar, bottomBar, onAdd, onDelete = shagunVm::delete)
}

private enum class ShagunView { PEOPLE, FUNCTIONS }

@Composable
fun ShagunContent(
    entries: List<ShagunEntry>?,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    bottomBar: @Composable () -> Unit = {},
    onAdd: () -> Unit = {},
    onDelete: (String) -> Unit = {},
) {
    var view by rememberSaveable { mutableStateOf(ShagunView.PEOPLE) }
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.shagun_title)) }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(stringResource(R.string.shagun_add)) })
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = bottomBar,
    ) { padding ->
        if (entries == null) {
            CircularProgressIndicator(Modifier.padding(padding).padding(32.dp))
            return@Scaffold
        }
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(stringResource(R.string.shagun_private), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (entries.isEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text(stringResource(R.string.shagun_empty), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                return@LazyColumn
            }
            item {
                val received = entries.filter { it.way == ShagunWay.RECEIVED }.sumOf { it.amount }
                val gave = entries.filter { it.way == ShagunWay.GAVE }.sumOf { it.amount }
                Text(
                    stringResource(R.string.shagun_totals, Shagun.rupees(received), Shagun.rupees(gave)),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ShagunView.entries.forEachIndexed { i, v ->
                        SegmentedButton(
                            selected = view == v,
                            onClick = { view = v; open = null },
                            shape = SegmentedButtonDefaults.itemShape(i, ShagunView.entries.size),
                        ) { Text(stringResource(if (v == ShagunView.PEOPLE) R.string.shagun_by_person else R.string.shagun_by_function)) }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.shagun_search)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val q = Shagun.key(query)
            if (view == ShagunView.PEOPLE) {
                val people = Shagun.byPerson(entries).filter { q.isEmpty() || Shagun.key(it.name).contains(q) }
                items(people, key = { "p-" + (it.personId?.toString() ?: Shagun.key(it.name)) }) { ledger ->
                    val id = "p-" + (ledger.personId?.toString() ?: Shagun.key(ledger.name))
                    LedgerCard(ledger, expanded = open == id, onClick = { open = if (open == id) null else id }, onDelete = onDelete)
                }
            } else {
                val functions = Shagun.byOccasion(entries).filter { q.isEmpty() || Shagun.key(it.occasion).contains(q) }
                items(functions, key = { "f-" + Shagun.key(it.occasion) }) { occasion ->
                    val id = "f-" + Shagun.key(occasion.occasion)
                    OccasionCard(occasion, expanded = open == id, onClick = { open = if (open == id) null else id }, onDelete = onDelete)
                }
            }
        }
    }
}

private fun monthYear(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault()))
private fun fullDate(date: LocalDate): String = date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))

/** "Gave ₹1,100 + silver coin" / "Received ₹2,100". */
@Composable
private fun entryWhat(e: ShagunEntry): String {
    val what = listOfNotNull(e.amount.takeIf { it > 0 }?.let { Shagun.rupees(it) }, e.gift.takeIf { it.isNotBlank() }).joinToString(" + ")
    return stringResource(if (e.way == ShagunWay.GAVE) R.string.shagun_gave_what else R.string.shagun_received_what, what)
}

@Composable
private fun LedgerCard(ledger: ShagunLedger, expanded: Boolean, onClick: () -> Unit, onDelete: (String) -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(ledger.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.shagun_person_totals, Shagun.rupees(ledger.received), Shagun.rupees(ledger.gave)),
                style = MaterialTheme.typography.bodyMedium,
            )
            val last = ledger.entries.first()
            if (!expanded) {
                Text(
                    stringResource(R.string.shagun_last, entryWhat(last), last.occasion, monthYear(last.date)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                ledger.entries.forEach { e -> EntryRow(e, title = e.occasion, onDelete = onDelete) }
            }
        }
    }
}

@Composable
private fun OccasionCard(occasion: ShagunOccasion, expanded: Boolean, onClick: () -> Unit, onDelete: (String) -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(occasion.occasion, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val parts = buildList {
                add(fullDate(occasion.date))
                add(stringResource(R.string.shagun_gift_count, occasion.entries.size))
                if (occasion.received > 0) add(stringResource(R.string.shagun_received_what, Shagun.rupees(occasion.received)))
                if (occasion.gave > 0) add(stringResource(R.string.shagun_gave_what, Shagun.rupees(occasion.gave)))
            }
            Text(parts.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium)
            if (expanded) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                occasion.entries.forEach { e -> EntryRow(e, title = e.personName, onDelete = onDelete) }
            }
        }
    }
}

@Composable
private fun EntryRow(e: ShagunEntry, title: String, onDelete: (String) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text("${entryWhat(e)}  ·  ${fullDate(e.date)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (confirm) {
            TextButton(onClick = { onDelete(e.id); confirm = false }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
        } else {
            IconButton(onClick = { confirm = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** Notes one gift. "Save and add another" keeps the function, the date and the direction. */
@Composable
fun AddShagunScreen(
    vm: FamilyViewModel,
    shagunVm: ShagunViewModel,
    onBack: () -> Unit,
) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val entries by shagunVm.entries.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val saved = stringResource(R.string.shagun_saved)
    AddShagunContent(
        graph = graph ?: FamilyGraph.EMPTY,
        entries = entries.orEmpty(),
        snackbar = snackbar,
        onBack = onBack,
        onSave = { way, name, personId, amount, gift, occasion, date, again ->
            shagunVm.add(way, name, personId, amount, gift, occasion, date)
            if (again) scope.launch { snackbar.showSnackbar(saved) } else onBack()
        },
    )
}

@Composable
fun AddShagunContent(
    graph: FamilyGraph,
    entries: List<ShagunEntry>,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    today: LocalDate = LocalDate.now(),
    onBack: () -> Unit = {},
    onSave: (ShagunWay, String, Long?, Int, String, String, LocalDate, Boolean) -> Unit = { _, _, _, _, _, _, _, _ -> },
) {
    var way by rememberSaveable { mutableStateOf(ShagunWay.RECEIVED) }
    var occasion by rememberSaveable { mutableStateOf("") }
    var dateText by rememberSaveable { mutableStateOf(today.toString()) }
    val date = LocalDate.parse(dateText)
    var name by rememberSaveable { mutableStateOf("") }
    var personId by rememberSaveable { mutableStateOf<Long?>(null) }
    var amount by rememberSaveable { mutableStateOf("") }
    var gift by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var choosingDate by remember { mutableStateOf(false) }

    val recentOccasions = remember(entries) { Shagun.byOccasion(entries).map { it.occasion }.take(4) }
    val history = remember(entries, name, personId) { Shagun.history(entries, name, personId).take(4) }
    val nameSuggestions = remember(entries, name, personId, history) { if (personId != null || history.isNotEmpty()) emptyList() else Shagun.suggestNames(entries, name, 4) }
    val rupees = amount.filter { it.isDigit() }.take(9).toIntOrNull() ?: 0
    val canSave = name.isNotBlank() && occasion.isNotBlank() && (rupees > 0 || gift.isNotBlank())

    fun save(again: Boolean) {
        onSave(way, name, personId, rupees, gift, occasion, date, again)
        name = ""; personId = null; amount = ""; gift = ""
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.shagun_add_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(ShagunWay.RECEIVED, ShagunWay.GAVE).forEachIndexed { i, w ->
                    SegmentedButton(
                        selected = way == w, onClick = { way = w },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                    ) { Text(stringResource(if (w == ShagunWay.RECEIVED) R.string.shagun_way_received else R.string.shagun_way_gave)) }
                }
            }
            OutlinedTextField(
                value = occasion, onValueChange = { occasion = it.take(100) }, singleLine = true,
                label = { Text(stringResource(R.string.shagun_occasion)) },
                placeholder = { Text(stringResource(R.string.shagun_occasion_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (recentOccasions.isNotEmpty() && occasion.isBlank()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    recentOccasions.forEach { o -> AssistChip(onClick = { occasion = o }, label = { Text(o) }) }
                }
            }
            OutlinedButton(onClick = { choosingDate = true }) { Text(stringResource(R.string.shagun_date, fullDate(date))) }

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(100); personId = null }, singleLine = true,
                    label = { Text(stringResource(if (way == ShagunWay.RECEIVED) R.string.shagun_from_whom else R.string.shagun_to_whom)) },
                    modifier = Modifier.weight(1f),
                )
                if (!graph.isEmpty()) {
                    Spacer(Modifier.size(8.dp))
                    FilledTonalButton(onClick = { picking = true }) { Text(stringResource(R.string.shagun_from_family)) }
                }
            }
            if (nameSuggestions.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    nameSuggestions.forEach { n -> AssistChip(onClick = { name = n }, label = { Text(n) }) }
                }
            }
            if (history.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.shagun_before, history.first().personName), style = MaterialTheme.typography.titleSmall)
                        history.forEach { e ->
                            Text("• ${entryWhat(e)} · ${e.occasion} · ${monthYear(e.date)}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            OutlinedTextField(
                value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() }.take(9) }, singleLine = true,
                label = { Text(stringResource(R.string.shagun_amount)) },
                prefix = { Text("₹ ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(501, 1100, 2100, 5100, 11000).forEach { a ->
                    FilterChip(selected = rupees == a, onClick = { amount = a.toString() }, label = { Text(Shagun.rupees(a)) })
                }
            }
            OutlinedTextField(
                value = gift, onValueChange = { gift = it.take(200) }, singleLine = true,
                label = { Text(stringResource(R.string.shagun_gift)) },
                placeholder = { Text(stringResource(R.string.shagun_gift_hint)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { save(false) }, enabled = canSave, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.save))
            }
            OutlinedButton(onClick = { save(true) }, enabled = canSave, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.shagun_save_another))
            }
        }
    }
    if (picking) {
        PersonPickerDialog(
            graph = graph,
            title = stringResource(R.string.shagun_from_family),
            onDismiss = { picking = false },
            onPick = { name = it.displayName; personId = it.id; picking = false },
        )
    }
    if (choosingDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { choosingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { dateText = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    choosingDate = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { choosingDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state = state) }
    }
}

