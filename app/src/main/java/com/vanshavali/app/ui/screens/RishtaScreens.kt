@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.vanshavali.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.rishta.RishtaProfile
import com.vanshavali.app.rishta.RishtaSuggestion
import com.vanshavali.app.rishta.SuggestionStatus
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.Phones
import com.vanshavali.app.ui.RishtaViewModel
import com.vanshavali.app.ui.Share
import com.vanshavali.app.ui.components.PersonAvatar
import com.vanshavali.app.ui.components.relationText
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.kinship.Relationship
import com.vanshavali.core.model.Person
import com.vanshavali.core.rishta.Rishta
import com.vanshavali.core.rishta.RishtaEligibility
import java.time.LocalDate

// ---------- Who is looking ----------

@Composable
fun RishtaListScreen(vm: FamilyViewModel, rishtaVm: RishtaViewModel, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val profiles by rishtaVm.profiles.collectAsStateWithLifecycle()
    val relations by vm.relationsToMe.collectAsStateWithLifecycle()
    val available by rishtaVm.available.collectAsStateWithLifecycle()
    RishtaListContent(
        graph = graph ?: FamilyGraph.EMPTY, profiles = profiles, relations = relations, available = available,
        photo = { rishtaVm.photo(it) }, onBack = onBack, onOpen = onOpen,
    )
}

@Composable
fun RishtaListContent(
    graph: FamilyGraph,
    profiles: List<RishtaProfile>,
    relations: Map<Long, Relationship>,
    available: Boolean,
    year: Int = LocalDate.now().year,
    photo: suspend (RishtaProfile) -> ImageBitmap? = { null },
    onBack: () -> Unit = {},
    onOpen: (Long) -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.rishta_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        val shown = profiles.mapNotNull { p -> graph[p.personId]?.let { it to p } }.sortedBy { it.first.givenName }
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { Text(stringResource(R.string.rishta_explain), style = MaterialTheme.typography.bodyMedium) }
            if (!available) {
                item { Text(stringResource(R.string.rishta_needs_family), color = MaterialTheme.colorScheme.error) }
            } else if (shown.isEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth()) { Text(stringResource(R.string.rishta_none), Modifier.padding(16.dp)) }
                }
            }
            items(shown, key = { it.second.personId }) { (person, profile) ->
                RishtaCard(person, profile, relations[person.id], year, photo, onClick = { onOpen(person.id) })
            }
            item {
                Text(
                    stringResource(R.string.rishta_how_to_add),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun RishtaPhoto(person: Person, profile: RishtaProfile, size: Int, photo: suspend (RishtaProfile) -> ImageBitmap?) {
    val image by produceState<ImageBitmap?>(null, profile.personId, profile.hasPhoto) { value = photo(profile) }
    val img = image
    if (img != null) {
        Image(img, null, Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
    } else {
        PersonAvatar(person, size.dp)
    }
}

@Composable
private fun RishtaCard(person: Person, profile: RishtaProfile, relation: Relationship?, year: Int, photo: suspend (RishtaProfile) -> ImageBitmap?, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RishtaPhoto(person, profile, 64, photo)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(person.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                relation?.let { Text(relationText(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                val line = listOfNotNull(
                    Rishta.age(person, year)?.let { stringResource(R.string.biodata_age, it) },
                    profile.city.takeIf { it.isNotBlank() },
                    profile.education.takeIf { it.isNotBlank() },
                ).joinToString("  ·  ")
                if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// ---------- One person's biodata ----------

@Composable
fun RishtaDetailScreen(
    vm: FamilyViewModel,
    rishtaVm: RishtaViewModel,
    snackbar: SnackbarHostState,
    personId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val profiles by rishtaVm.profiles.collectAsStateWithLifecycle()
    val relations by vm.relationsToMe.collectAsStateWithLifecycle()
    val canEdit by vm.canEdit.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val g = graph ?: return
    val person = g[personId] ?: return
    val profile = profiles.firstOrNull { it.personId == personId }
    if (profile == null) {
        // Stopped (or not yet loaded): nothing to show.
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(1500); onBack() }
        return
    }
    val suggestions by remember(profile.personId, profile.managers) { rishtaVm.suggestions(profile) }.collectAsStateWithLifecycle(emptyList())
    RishtaDetailContent(
        graph = g, person = person, profile = profile, relation = relations[personId],
        manager = rishtaVm.isManager(profile), canEdit = canEdit, suggestions = suggestions, snackbar = snackbar,
        photo = { rishtaVm.photo(it) },
        onBack = onBack, onEdit = onEdit,
        onShare = { rishtaVm.shareBiodata(context, g, person, profile) },
        onStop = { rishtaVm.stop(personId); onBack() },
        onSuggest = { name, about, phone, how -> rishtaVm.suggest(personId, name, about, phone, how, vm.myName()) },
        onStatus = { id, status -> rishtaVm.setStatus(personId, id, status) },
        onDeleteSuggestion = { rishtaVm.deleteSuggestion(personId, it) },
    )
}

@Composable
fun RishtaDetailContent(
    graph: FamilyGraph,
    person: Person,
    profile: RishtaProfile,
    relation: Relationship?,
    manager: Boolean,
    canEdit: Boolean,
    suggestions: List<RishtaSuggestion>,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    year: Int = LocalDate.now().year,
    photo: suspend (RishtaProfile) -> ImageBitmap? = { null },
    onBack: () -> Unit = {},
    onEdit: () -> Unit = {},
    onShare: () -> Unit = {},
    onStop: () -> Unit = {},
    onSuggest: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onStatus: (String, SuggestionStatus) -> Unit = { _, _ -> },
    onDeleteSuggestion: (String) -> Unit = {},
) {
    val context = LocalContext.current
    var suggesting by rememberSaveable { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.rishta_biodata)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    if (manager || canEdit) IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, stringResource(R.string.edit)) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RishtaPhoto(person, profile, 112, photo)
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(person.displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    relation?.let { Text(relationText(it), color = MaterialTheme.colorScheme.primary) }
                    Rishta.age(person, year)?.let { Text(stringResource(R.string.biodata_age, it), style = MaterialTheme.typography.bodyLarge) }
                }
            }
            Button(onClick = onShare, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Spacer(Modifier.size(8.dp)); Text(stringResource(R.string.rishta_share))
            }
            FilledTonalButton(onClick = { suggesting = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.rishta_suggest, person.givenName))
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((title, lines) in com.vanshavali.app.rishta.Biodata.sections(context, graph, person, profile, year)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
                        lines.forEach { (label, value) ->
                            Row {
                                Text(label, Modifier.width(120.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
            profile.contactPhone.takeIf { it.isNotBlank() }?.let { phone ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { Share.call(context, phone) }) {
                        Icon(Icons.Filled.Call, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(stringResource(R.string.rishta_call_contact, profile.contactName.ifBlank { Phones.pretty(phone) }))
                    }
                }
            }
            HorizontalDivider()
            Text(
                stringResource(if (manager) R.string.rishta_suggestions_title else R.string.rishta_your_suggestions),
                style = MaterialTheme.typography.titleMedium,
            )
            if (manager) Text(stringResource(R.string.rishta_suggestions_private), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (suggestions.isEmpty()) {
                Text(stringResource(if (manager) R.string.rishta_no_suggestions else R.string.rishta_no_own_suggestions), style = MaterialTheme.typography.bodyMedium)
            }
            suggestions.forEach { s -> SuggestionCard(s, manager, onStatus = { onStatus(s.id, it) }, onDelete = { onDeleteSuggestion(s.id) }) }
            if (manager || canEdit) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { confirmStop = true }) { Text(stringResource(R.string.rishta_stop), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    if (suggesting) SuggestDialog(person.givenName, onDismiss = { suggesting = false }, onSend = { a, b, c, d -> onSuggest(a, b, c, d); suggesting = false })
    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text(stringResource(R.string.rishta_stop)) },
            text = { Text(stringResource(R.string.rishta_stop_explain, person.givenName)) },
            confirmButton = { TextButton(onClick = { confirmStop = false; onStop() }) { Text(stringResource(R.string.rishta_stop_yes)) } },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SuggestionCard(s: RishtaSuggestion, manager: Boolean, onStatus: (SuggestionStatus) -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(s.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (s.about.isNotBlank()) Text(s.about, style = MaterialTheme.typography.bodyMedium)
            if (s.howKnown.isNotBlank()) Text(stringResource(R.string.rishta_how_known_line, s.howKnown), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.rishta_suggested_by, s.authorName), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (s.phone.isNotBlank()) {
                    OutlinedButton(onClick = { Share.call(context, s.phone) }) {
                        Icon(Icons.Filled.Call, null, Modifier.size(16.dp)); Spacer(Modifier.size(4.dp)); Text(Phones.pretty(s.phone))
                    }
                }
                if (manager) {
                    FilterChip(selected = s.status == SuggestionStatus.INTERESTED, onClick = {
                        onStatus(if (s.status == SuggestionStatus.INTERESTED) SuggestionStatus.NEW else SuggestionStatus.INTERESTED)
                    }, label = { Text(stringResource(R.string.rishta_interested)) })
                    FilterChip(selected = s.status == SuggestionStatus.NOT_SUITABLE, onClick = {
                        onStatus(if (s.status == SuggestionStatus.NOT_SUITABLE) SuggestionStatus.NEW else SuggestionStatus.NOT_SUITABLE)
                    }, label = { Text(stringResource(R.string.rishta_not_suitable)) })
                } else {
                    Text(
                        stringResource(
                            when (s.status) {
                                SuggestionStatus.NEW -> R.string.rishta_status_new
                                SuggestionStatus.INTERESTED -> R.string.rishta_status_interested
                                SuggestionStatus.NOT_SUITABLE -> R.string.rishta_status_not_suitable
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
                }
            }
        }
    }
}

@Composable
private fun SuggestDialog(name: String, onDismiss: () -> Unit, onSend: (String, String, String, String) -> Unit) {
    var who by rememberSaveable { mutableStateOf("") }
    var about by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var how by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rishta_suggest, name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.rishta_suggest_private, name), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(who, { who = it.take(100) }, label = { Text(stringResource(R.string.rishta_their_name)) }, singleLine = true)
                OutlinedTextField(about, { about = it.take(1000) }, label = { Text(stringResource(R.string.rishta_their_details)) }, minLines = 2)
                OutlinedTextField(how, { how = it.take(200) }, label = { Text(stringResource(R.string.rishta_how_known)) }, singleLine = true)
                OutlinedTextField(
                    phone, { phone = it.take(20) }, label = { Text(stringResource(R.string.rishta_their_phone)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSend(who, about, Phones.normalize(phone) ?: phone, how) }, enabled = who.isNotBlank()) { Text(stringResource(R.string.rishta_send)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ---------- Start or change ----------

@Composable
fun RishtaEditScreen(vm: FamilyViewModel, rishtaVm: RishtaViewModel, personId: Long, onBack: () -> Unit, onSaved: () -> Unit) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val profiles by rishtaVm.profiles.collectAsStateWithLifecycle()
    val saving by rishtaVm.saving.collectAsStateWithLifecycle()
    val g = graph ?: return
    val person = g[personId] ?: return
    val existing = profiles.firstOrNull { it.personId == personId }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var removePhoto by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) { photo = uri; removePhoto = false } }
    val myName = vm.myName()
    RishtaEditContent(
        person = person,
        eligibility = if (existing != null) RishtaEligibility.OK else Rishta.eligibility(g, personId, LocalDate.now().year),
        existing = existing,
        defaultContact = myName,
        defaultPhone = g.people.firstOrNull { it.id == vm.me.value }?.phone.orEmpty(),
        hasPhoto = photo != null || (existing?.hasPhoto == true && !removePhoto),
        saving = saving,
        onBack = onBack,
        onPickPhoto = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRemovePhoto = { photo = null; removePhoto = true },
        onSave = { profile -> rishtaVm.save(profile, g, myName, photo, removePhoto, onDone = onSaved) },
    )
}

@Composable
fun RishtaEditContent(
    person: Person,
    eligibility: RishtaEligibility,
    existing: RishtaProfile?,
    defaultContact: String,
    defaultPhone: String,
    hasPhoto: Boolean,
    saving: Boolean = false,
    onBack: () -> Unit = {},
    onPickPhoto: () -> Unit = {},
    onRemovePhoto: () -> Unit = {},
    onSave: (RishtaProfile) -> Unit = {},
) {
    var education by rememberSaveable { mutableStateOf(existing?.education.orEmpty()) }
    var work by rememberSaveable { mutableStateOf(existing?.work.orEmpty()) }
    var city by rememberSaveable { mutableStateOf(existing?.city.orEmpty()) }
    var height by rememberSaveable { mutableStateOf(existing?.height.orEmpty()) }
    var about by rememberSaveable { mutableStateOf(existing?.about.orEmpty()) }
    var lookingFor by rememberSaveable { mutableStateOf(existing?.lookingFor.orEmpty()) }
    var contactName by rememberSaveable { mutableStateOf(existing?.contactName ?: defaultContact) }
    var contactPhone by rememberSaveable { mutableStateOf(existing?.contactPhone ?: defaultPhone) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (existing == null) R.string.rishta_start_title else R.string.rishta_edit_title, person.givenName)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (eligibility != RishtaEligibility.OK) {
                Text(
                    stringResource(
                        when (eligibility) {
                            RishtaEligibility.NEEDS_BIRTH_YEAR -> R.string.rishta_needs_year
                            RishtaEligibility.TOO_YOUNG -> R.string.rishta_too_young
                            RishtaEligibility.MARRIED -> R.string.rishta_married
                            else -> R.string.rishta_not_possible
                        },
                        person.givenName,
                    ),
                    color = MaterialTheme.colorScheme.error,
                )
                return@Column
            }
            if (existing == null) Text(stringResource(R.string.rishta_start_explain, person.givenName), style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onPickPhoto) {
                    Icon(painterResource(R.drawable.ic_photo), null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                    Text(stringResource(if (hasPhoto) R.string.rishta_change_photo else R.string.rishta_add_photo))
                }
                if (hasPhoto) TextButton(onClick = onRemovePhoto) { Text(stringResource(R.string.rishta_remove_photo)) }
            }
            OutlinedTextField(education, { education = it.take(200) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.rishta_education)) }, placeholder = { Text(stringResource(R.string.rishta_education_hint)) }, singleLine = true)
            OutlinedTextField(work, { work = it.take(200) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.rishta_work)) }, placeholder = { Text(stringResource(R.string.rishta_work_hint)) }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(city, { city = it.take(100) }, Modifier.weight(1f), label = { Text(stringResource(R.string.rishta_city)) }, singleLine = true)
                OutlinedTextField(height, { height = it.take(20) }, Modifier.weight(0.7f), label = { Text(stringResource(R.string.rishta_height)) }, placeholder = { Text("5' 6\"") }, singleLine = true)
            }
            OutlinedTextField(about, { about = it.take(1000) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.rishta_about)) }, placeholder = { Text(stringResource(R.string.rishta_about_hint)) }, minLines = 2)
            OutlinedTextField(lookingFor, { lookingFor = it.take(1000) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.rishta_looking_for)) }, minLines = 2)
            Text(stringResource(R.string.rishta_contact), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(contactName, { contactName = it.take(100) }, Modifier.weight(1f), label = { Text(stringResource(R.string.rishta_contact_name)) }, singleLine = true)
                OutlinedTextField(
                    contactPhone, { contactPhone = it.take(20) }, Modifier.weight(1f), label = { Text(stringResource(R.string.rishta_contact_phone)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )
            }
            Text(stringResource(R.string.rishta_family_auto), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        onSave(
                            RishtaProfile(
                                personId = person.id, managers = existing?.managers.orEmpty(),
                                education = education.trim(), work = work.trim(), city = city.trim(), height = height.trim(),
                                about = about.trim(), lookingFor = lookingFor.trim(), contactName = contactName.trim(),
                                contactPhone = Phones.normalize(contactPhone) ?: contactPhone.trim(),
                            ),
                        )
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(stringResource(if (existing == null) R.string.rishta_start else R.string.save)) }
            }
        }
    }
}
