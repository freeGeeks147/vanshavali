@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.vanshavali.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.care.Care
import com.vanshavali.app.cloud.Member
import com.vanshavali.app.ui.CareViewModel
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.components.ElderCheckInCard
import com.vanshavali.app.ui.components.WatchedCareCard
import com.vanshavali.core.care.CheckIn
import com.vanshavali.core.model.Person

/** Sets up, shows and changes one person's daily check-in. */
@Composable
fun CareScreen(
    vm: FamilyViewModel,
    careVm: CareViewModel,
    snackbar: SnackbarHostState,
    personId: Long,
    onBack: () -> Unit,
    onQr: (Long) -> Unit,
) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val cares by careVm.cares.collectAsStateWithLifecycle()
    val members by careVm.members.collectAsStateWithLifecycle()
    val available by careVm.available.collectAsStateWithLifecycle()
    val canEdit by vm.canEdit.collectAsStateWithLifecycle()
    val now by careVm.now.collectAsStateWithLifecycle()
    val person = graph?.get(personId) ?: return
    CareContent(
        person = person,
        care = cares.firstOrNull { it.personId == personId },
        elder = members.firstOrNull { it.personId == personId },
        members = members,
        myUid = careVm.myUid,
        canEdit = canEdit,
        available = available,
        now = now,
        snackbar = snackbar,
        onBack = onBack,
        onQr = { onQr(personId) },
        onStart = { deadline -> graph?.let { careVm.start(person, deadline, it, vm.myName()) } },
        onStop = { careVm.stop(personId) },
        onWatch = { careVm.watch(personId, it) },
        onDeadline = { careVm.setDeadline(personId, it) },
        onCheckIn = { help -> careVm.checkIn(personId, help) },
    )
}

@Composable
fun CareContent(
    person: Person,
    care: Care?,
    elder: Member?,
    members: List<Member>,
    myUid: String,
    canEdit: Boolean,
    available: Boolean,
    now: Long,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    onBack: () -> Unit = {},
    onQr: () -> Unit = {},
    onStart: (Int) -> Unit = {},
    onStop: () -> Unit = {},
    onWatch: (Boolean) -> Unit = {},
    onDeadline: (Int) -> Unit = {},
    onCheckIn: (Boolean) -> Unit = {},
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.checkin_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(person.displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.checkin_explain, person.givenName), style = MaterialTheme.typography.bodyLarge)
            when {
                !available -> Text(stringResource(R.string.checkin_needs_family), color = MaterialTheme.colorScheme.error)
                care == null && elder == null -> {
                    Card {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.checkin_needs_app, person.givenName))
                            if (person.isLiving) Button(onClick = onQr) { Text(stringResource(R.string.checkin_show_qr, person.givenName)) }
                        }
                    }
                }
                care == null -> {
                    var deadline by rememberSaveable { mutableIntStateOf(CheckIn.DEFAULT_DEADLINE) }
                    DeadlineChooser(person.givenName, deadline) { deadline = it }
                    Text(stringResource(R.string.checkin_who_told), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { onStart(deadline) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text(stringResource(R.string.checkin_start))
                    }
                }
                else -> {
                    if (care.elderUid == myUid) {
                        ElderCheckInCard(care, now, onFine = { onCheckIn(false) }, onHelp = { onCheckIn(true) })
                    } else {
                        WatchedCareCard(care, now, phone = person.phone, onOpen = {})
                    }
                    val manage = care.canManage(myUid, canEdit)
                    if (manage) {
                        DeadlineChooser(person.givenName, care.deadline, onDeadline)
                    } else {
                        Text(stringResource(R.string.checkin_by_time, CheckIn.clock(care.deadline)))
                    }
                    val names = care.watchers.mapNotNull { uid -> members.firstOrNull { it.uid == uid }?.name?.takeIf { it.isNotBlank() } }
                    Text(stringResource(R.string.checkin_watchers_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (names.isEmpty()) stringResource(R.string.checkin_watchers_none) else names.joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (care.elderUid != myUid) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.checkin_tell_me), Modifier.weight(1f))
                            Switch(checked = myUid in care.watchers, onCheckedChange = onWatch)
                        }
                    }
                    Text(stringResource(R.string.checkin_how_it_works), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (manage) TextButton(onClick = onStop) { Text(stringResource(R.string.checkin_stop), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun DeadlineChooser(name: String, selected: Int, onSelect: (Int) -> Unit) {
    Text(stringResource(R.string.checkin_choose_time, name), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckIn.DEADLINES.forEach { minutes ->
            FilterChip(selected = minutes == selected, onClick = { onSelect(minutes) }, label = { Text(CheckIn.clock(minutes)) })
        }
    }
}
