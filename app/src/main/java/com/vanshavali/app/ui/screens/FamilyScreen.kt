@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.vanshavali.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.ui.CareViewModel
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.RishtaViewModel
import com.vanshavali.app.ui.components.ElderCheckInCard
import com.vanshavali.app.ui.components.WatchedCareCard
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vanshavali.core.rishta.Rishta
import com.vanshavali.core.rishta.RishtaEligibility
import com.vanshavali.app.ui.Phones
import com.vanshavali.app.ui.Share
import com.vanshavali.app.ui.components.AddCard
import com.vanshavali.app.ui.components.CARD
import com.vanshavali.app.ui.components.LINK
import com.vanshavali.app.ui.components.AddRelativeDialog
import com.vanshavali.app.ui.components.Connector
import com.vanshavali.app.ui.components.CoupleLink
import com.vanshavali.app.ui.components.NameAndGender
import com.vanshavali.app.ui.components.PersonCard
import com.vanshavali.app.ui.components.PersonPickerDialog
import com.vanshavali.app.ui.components.dayMonthLabel
import com.vanshavali.app.ui.components.eventEmoji
import com.vanshavali.app.ui.components.eventTitle
import com.vanshavali.app.ui.components.relationText
import com.vanshavali.app.ui.components.relationWord
import com.vanshavali.app.ui.components.relativeDay
import com.vanshavali.app.ui.components.spouseLabel
import com.vanshavali.core.calendar.FamilyEvent
import com.vanshavali.core.graph.CloseFamily
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.graph.closeFamily
import com.vanshavali.core.kinship.Relationship
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person
import com.vanshavali.app.ui.components.JoinRequestCard
import com.vanshavali.app.ui.components.WaitingCard
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The home screen: one person in the middle with their parents above and children below. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyScreen(
    vm: FamilyViewModel,
    snackbar: SnackbarHostState,
    onEdit: (Long) -> Unit,
    onTree: (Long) -> Unit,
    onQr: (Long) -> Unit,
    onScan: () -> Unit,
    onUpcoming: () -> Unit,
    onBackup: () -> Unit,
    onMembers: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    careVm: CareViewModel = viewModel(),
    rishtaVm: RishtaViewModel = viewModel(),
    onCare: (Long) -> Unit = {},
    onRishta: (Long, Boolean) -> Unit = { _, _ -> },
    onRishtaList: () -> Unit = {},
) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val myCheckIns by careVm.mine.collectAsStateWithLifecycle()
    val watching by careVm.watching.collectAsStateWithLifecycle()
    val cares by careVm.cares.collectAsStateWithLifecycle()
    val careAvailable by careVm.available.collectAsStateWithLifecycle()
    val now by careVm.now.collectAsStateWithLifecycle()
    val rishtas by rishtaVm.profiles.collectAsStateWithLifecycle()
    val rishtaAvailable by rishtaVm.available.collectAsStateWithLifecycle()
    val requests by vm.requests.collectAsStateWithLifecycle()
    val waiting by vm.waitingForApproval.collectAsStateWithLifecycle()
    // Each time the app is opened: has a family we asked to join answered?
    LifecycleResumeEffect(vm) {
        vm.checkMyRequests()
        onPauseOrDispose { }
    }
    val centerId by vm.center.collectAsStateWithLifecycle()
    val meId by vm.me.collectAsStateWithLifecycle()
    val relations by vm.relationsToMe.collectAsStateWithLifecycle()
    val canEdit by vm.canEdit.collectAsStateWithLifecycle()
    val example by vm.exampleMode.collectAsStateWithLifecycle()
    val familyName by vm.familyName.collectAsStateWithLifecycle()
    val canGoBack by vm.canGoBack.collectAsStateWithLifecycle()
    val upcoming by vm.upcoming.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()

    var adding by remember { mutableStateOf<RelationKind?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    BackHandler(enabled = canGoBack) { vm.back() }

    val g = graph
    if (g == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (g.isEmpty()) {
        Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
            Column(Modifier.padding(padding)) {
                if (waiting) WaitingCard(onCancel = vm::cancelMyRequests, modifier = Modifier.padding(16.dp))
                WelcomeContent(
                    modifier = Modifier.weight(1f),
                    onStart = vm::startWithMe,
                    onScan = onScan,
                    onExample = vm::startExample,
                    onRestore = onBackup,
                )
            }
        }
        return
    }
    if (!example) AskForNotifications()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (example) stringResource(R.string.example_family) else familyName ?: stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = { searching = true }) { Icon(Icons.Filled.Search, stringResource(R.string.search)) }
                    IconButton(onClick = onScan) { Icon(painterResource(R.drawable.ic_scan), stringResource(R.string.scan_qr)) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.upcoming)) }, onClick = { menu = false; onUpcoming() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.rishta_title)) }, onClick = { menu = false; onRishtaList() })
                            centerId?.let { id ->
                                DropdownMenuItem(text = { Text(stringResource(R.string.full_tree)) }, onClick = { menu = false; onTree(id) })
                            }
                            if (example) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.exit_example)) }, onClick = { menu = false; vm.exitExample() })
                            } else {
                                DropdownMenuItem(text = { Text(stringResource(R.string.family_members)) }, onClick = { menu = false; onMembers() })
                                DropdownMenuItem(text = { Text(stringResource(R.string.backup_export)) }, onClick = { menu = false; onBackup() })
                                DropdownMenuItem(text = { Text(stringResource(R.string.see_example)) }, onClick = { menu = false; vm.startExample() })
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = bottomBar,
    ) { padding ->
        val close = centerId?.let { g.closeFamily(it) }
        if (close == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        // A newly tapped person is shown from the top; coming back from another screen keeps the place.
        val scroll = rememberScrollState()
        var shownCenter by rememberSaveable { mutableStateOf(centerId) }
        LaunchedEffect(centerId) {
            if (centerId != shownCenter) {
                shownCenter = centerId
                scroll.animateScrollTo(0)
            }
        }
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(scroll)) {
            if (example) ExampleBanner(onExit = vm::exitExample)
            requests.forEach { r ->
                JoinRequestCard(r, onAccept = { vm.accept(r) }, onDecline = { vm.decline(r) }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }
            if (waiting) WaitingCard(onCancel = vm::cancelMyRequests, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            myCheckIns.forEach { care ->
                ElderCheckInCard(
                    care, now,
                    onFine = { careVm.checkIn(care.personId, help = false) },
                    onHelp = { careVm.checkIn(care.personId, help = true) },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            watching.forEach { care ->
                WatchedCareCard(
                    care, now, phone = g[care.personId]?.phone?.takeIf { g[care.personId]?.isLiving == true },
                    onOpen = { onCare(care.personId) },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            val soon = upcoming.filter { ChronoUnit.DAYS.between(today, it.date) <= 7 }
            if (soon.isNotEmpty()) UpcomingBanner(soon.take(2), g, today, onClick = onUpcoming)
            val looking = rishtas.count { g[it.personId] != null }
            if (looking > 0) RishtaBanner(looking, onClick = onRishtaList)
            if (meId == null && !example) WhoAreYouCard(close.person, onYes = { vm.setMe(close.person.id) })
            if (centerId != meId && meId != null) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AssistChip(
                        onClick = vm::goToMe,
                        label = { Text(stringResource(R.string.back_to_me)) },
                        leadingIcon = { Icon(Icons.Filled.Home, null, Modifier.size(18.dp)) },
                    )
                    if (canGoBack) TextButton(onClick = { vm.back() }) { Text(stringResource(R.string.back)) }
                }
            }
            Spacer(Modifier.height(8.dp))
            FamilyNavigator(
                close = close,
                meId = meId,
                relations = relations,
                canEdit = canEdit,
                onOpen = vm::open,
                onAdd = { adding = it },
            )
            Spacer(Modifier.height(16.dp))
            val p = close.person
            val age = p.birthYear?.let { today.year - it }
            val hasCare = cares.any { it.personId == p.id }
            val showCare = careAvailable && p.isLiving && (hasCare || age == null || age >= 50)
            val rishta = rishtas.firstOrNull { it.personId == p.id }
            val canStartRishta = rishtaAvailable && (canEdit || p.id == meId) &&
                Rishta.eligibility(g, p.id, today.year) == RishtaEligibility.OK
            PersonDetails(
                person = p,
                isMe = p.id == meId,
                relation = relations[p.id],
                canEdit = canEdit,
                onEdit = { onEdit(p.id) },
                onQr = { onQr(p.id) },
                onTree = { onTree(p.id) },
                onCare = if (showCare) ({ onCare(p.id) }) else null,
                onRishta = if (rishta != null || canStartRishta) ({ onRishta(p.id, rishta != null) }) else null,
                rishtaStarted = rishta != null,
            )
            if (g.size < 6) HintCard()
            Spacer(Modifier.height(24.dp))
        }

        adding?.let { kind ->
            AddRelativeDialog(
                graph = g,
                of = close.person,
                kind = kind,
                onDismiss = { adding = null },
                onSave = { k, draft -> vm.addRelative(close.person.id, k, draft); adding = null },
                onPickExisting = { k, other -> vm.link(close.person.id, k, other); adding = null },
            )
        }
    }
    if (searching) {
        PersonPickerDialog(
            graph = g,
            title = stringResource(R.string.search),
            onDismiss = { searching = false },
            onPick = { vm.open(it.id); searching = false },
        )
    }
}

/** "Papa" / "You" under a card. */
@Composable
private fun relationOf(person: Person, meId: Long?, relations: Map<Long, Relationship>): String? = when {
    person.id == meId -> stringResource(R.string.you)
    else -> relations[person.id]?.let { relationWord(it) }
}

/**
 * The family of one person, as a small tree: parents, then the person with their spouse, then
 * their children; brothers and sisters below. Tapping anyone shows their family instead.
 */
@Composable
fun FamilyNavigator(
    close: CloseFamily,
    meId: Long?,
    relations: Map<Long, Relationship>,
    canEdit: Boolean,
    onOpen: (Long) -> Unit,
    onAdd: (RelationKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = close.person
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Parents
        if (close.father != null || close.mother != null || canEdit) {
            SectionLabel(stringResource(R.string.parents_of, p.givenName))
            CenteredRow {
                if (close.father != null) PersonCard(close.father!!, relationOf(close.father!!, meId, relations), { onOpen(close.father!!.id) })
                else if (canEdit) AddCard(stringResource(R.string.add_father), { onAdd(RelationKind.FATHER) })
                if (close.father != null || close.mother != null) CoupleLink()
                if (close.mother != null) PersonCard(close.mother!!, relationOf(close.mother!!, meId, relations), { onOpen(close.mother!!.id) })
                else if (canEdit) AddCard(stringResource(R.string.add_mother), { onAdd(RelationKind.MOTHER) })
            }
            Connector()
        }
        // The person and their spouse. An empty space as wide as the spouse's keeps the person
        // in the middle, under the line from their parents.
        val spouseSlot = close.spouses.isNotEmpty() || canEdit
        CenteredRow {
            if (spouseSlot) Spacer(Modifier.width(CARD + LINK))
            PersonCard(p, relationOf(p, meId, relations), {}, big = true)
            close.spouses.forEach { s ->
                CoupleLink()
                PersonCard(s, relationOf(s, meId, relations), { onOpen(s.id) })
            }
            if (close.spouses.isEmpty() && canEdit) {
                CoupleLink()
                AddCard(spouseLabel(p.gender).replaceFirstChar { it.uppercase() }, { onAdd(RelationKind.SPOUSE) })
            }
        }
        // Children
        if (close.children.isNotEmpty() || canEdit) {
            Connector()
            SectionLabel(stringResource(R.string.children_of, p.givenName))
            CenteredRow {
                close.children.forEach { c -> PersonCard(c, relationOf(c, meId, relations), { onOpen(c.id) }) }
                if (canEdit) AddCard(stringResource(R.string.add_child), { onAdd(RelationKind.SON) })
            }
        }
        // Brothers and sisters
        if (close.siblings.isNotEmpty() || canEdit) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(Modifier.padding(horizontal = 24.dp))
            SectionLabel(stringResource(R.string.siblings_of, p.givenName))
            CenteredRow {
                close.siblings.forEach { s -> PersonCard(s, relationOf(s, meId, relations), { onOpen(s.id) }) }
                if (canEdit) AddCard(stringResource(R.string.add_sibling), { onAdd(RelationKind.BROTHER) })
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
    )
}

/** A row that is centred when it fits and scrolls sideways when it doesn't. */
@Composable
private fun CenteredRow(content: @Composable RowScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Row(
                Modifier.widthIn(min = width).padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

/** Name, relation, dates and the buttons for the person in the middle. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonDetails(
    person: Person,
    isMe: Boolean,
    relation: Relationship?,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onQr: () -> Unit,
    onTree: () -> Unit,
    onCare: (() -> Unit)? = null,
    onRishta: (() -> Unit)? = null,
    rishtaStarted: Boolean = false,
) {
    val context = LocalContext.current
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(person.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            val rel = when {
                isMe -> stringResource(R.string.this_is_you)
                relation != null -> stringResource(R.string.your_relation, relationText(relation))
                else -> null
            }
            rel?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge) }
            val facts = buildList {
                if (!person.isLiving) add(stringResource(R.string.late_full) + (person.deathYear?.let { " · $it" } ?: ""))
                person.birthYear?.let { add(stringResource(R.string.born_in, it)) }
                dayMonthLabel(person.birthMonth, person.birthDay)?.takeIf { person.isLiving }?.let { add("🎂 $it") }
                person.phone?.takeIf { person.isLiving }?.let { add("📞 " + Phones.pretty(it)) }
            }
            if (facts.isNotEmpty()) Text(facts.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val phone = person.phone?.takeIf { person.isLiving && !isMe }
                if (phone != null) {
                    FilledTonalButton(onClick = { Share.call(context, phone) }) {
                        Icon(Icons.Filled.Call, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(stringResource(R.string.call))
                    }
                    FilledTonalButton(onClick = { Share.whatsApp(context, phone, "") }) {
                        Icon(painterResource(R.drawable.ic_chat), null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(stringResource(R.string.whatsapp))
                    }
                }
                if (canEdit) {
                    FilledTonalButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(stringResource(R.string.edit))
                    }
                }
                if (person.isLiving) {
                    FilledTonalButton(onClick = onQr) {
                        Icon(painterResource(R.drawable.ic_qr), null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(stringResource(R.string.qr_code))
                    }
                }
                FilledTonalButton(onClick = onTree) {
                    Icon(painterResource(R.drawable.ic_tree), null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(stringResource(R.string.full_tree))
                }
                if (onCare != null) {
                    FilledTonalButton(onClick = onCare) {
                        Icon(Icons.Filled.Notifications, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(stringResource(R.string.checkin_title))
                    }
                }
                if (onRishta != null) {
                    FilledTonalButton(onClick = onRishta) {
                        Icon(Icons.Filled.Favorite, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                        Text(stringResource(if (rishtaStarted) R.string.rishta_biodata else R.string.rishta_looking))
                    }
                }
            }
        }
    }
}

@Composable
private fun ExampleBanner(onExit: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.example_explain), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onExit) { Text(stringResource(R.string.exit_example)) }
        }
    }
}

@Composable
private fun UpcomingBanner(events: List<FamilyEvent>, graph: FamilyGraph, today: LocalDate, onClick: () -> Unit) {
    val res = LocalContext.current.resources
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            events.forEach { e ->
                Text(
                    "${eventEmoji(e.kind)}  ${relativeDay(e.date, today)}: ${eventTitle(res, e, graph)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun RishtaBanner(count: Int, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Text(
            if (count == 1) stringResource(R.string.rishta_banner_one) else stringResource(R.string.rishta_banner_many, count),
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun WhoAreYouCard(person: Person, onYes: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.is_this_you, person.givenName), Modifier.weight(1f))
            TextButton(onClick = onYes) { Text(stringResource(R.string.yes_this_is_me)) }
        }
    }
}

@Composable
private fun HintCard() {
    Text(
        stringResource(R.string.navigator_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
    )
}

/** Asks once (Android 13+) for permission to show the morning birthday reminders. */
@Composable
private fun AskForNotifications() {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!asked && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            asked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** First start: who are you? Or join a relative's family by scanning their QR code. */
@Composable
fun WelcomeContent(
    modifier: Modifier = Modifier,
    onStart: (String, String, Gender) -> Unit,
    onScan: () -> Unit,
    onExample: () -> Unit,
    onRestore: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var surname by rememberSaveable { mutableStateOf("") }
    var gender by rememberSaveable { mutableStateOf(Gender.UNKNOWN) }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("🌳", style = MaterialTheme.typography.displayMedium)
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.welcome_simple), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        NameAndGender(name, { name = it }, surname, { surname = it }, gender, { gender = it })
        Button(
            onClick = { onStart(name, surname, gender) },
            enabled = name.isNotBlank() && gender != Gender.UNKNOWN,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(stringResource(R.string.start_my_tree)) }
        Text(stringResource(R.string.or), color = MaterialTheme.colorScheme.onSurfaceVariant)
        FilledTonalButton(onClick = onScan, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Icon(painterResource(R.drawable.ic_scan), null)
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.scan_relative_qr))
        }
        TextButton(onClick = onExample) { Text(stringResource(R.string.see_example)) }
        TextButton(onClick = onRestore) { Text(stringResource(R.string.restore_backup)) }
    }
}
