@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.vanshavali.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vanshavali.app.R
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.JoinState
import com.vanshavali.app.ui.JoinViewModel
import com.vanshavali.app.ui.Qr
import com.vanshavali.app.ui.QrState
import com.vanshavali.app.ui.Share
import com.vanshavali.app.ui.components.Initials
import com.vanshavali.app.ui.components.NameAndGender
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A person's QR code: relatives scan it to join the family as that person's relative. */
@Composable
fun QrScreen(
    vm: FamilyViewModel,
    personId: Long,
    onBack: () -> Unit,
    onScan: () -> Unit,
    onMembers: () -> Unit,
    joinVm: JoinViewModel = viewModel(),
) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val state by joinVm.qr.collectAsStateWithLifecycle()
    val familyName by vm.familyName.collectAsStateWithLifecycle()
    val person = graph?.get(personId)
    val context = LocalContext.current
    val ready = person != null
    LaunchedEffect(personId, ready) { person?.let { joinVm.loadQr(it) } }
    // Each QR code works for 10 minutes: show how long is left, then make a new one.
    var minutesLeft by remember { mutableStateOf<Int?>(null) }
    val current = state
    LaunchedEffect(current) {
        val expires = (current as? QrState.Ready)?.expiresAt ?: run { minutesLeft = null; return@LaunchedEffect }
        while (true) {
            val left = expires - System.currentTimeMillis()
            if (left <= 0) { person?.let { joinVm.loadQr(it) }; break }
            minutesLeft = ((left + 59_999) / 60_000).toInt()
            delay(minOf(left, 15_000L))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.qr_code)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        if (person == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val shareText = (state as? QrState.Ready)?.shareLink?.let {
            context.getString(R.string.qr_share_text, person.givenName, familyName ?: "", it)
        }
        QrContent(
            modifier = Modifier.padding(padding),
            person = person,
            state = state,
            minutesLeft = minutesLeft,
            onShare = { shareText?.let { Share.whatsApp(context, null, it) } },
            onScan = onScan,
            onRetry = { joinVm.loadQr(personId) },
            onMembers = onMembers,
        )
    }
}

@Composable
fun QrContent(
    modifier: Modifier = Modifier,
    person: Person,
    state: QrState,
    minutesLeft: Int? = null,
    onShare: () -> Unit,
    onScan: () -> Unit,
    onRetry: () -> Unit,
    onMembers: () -> Unit,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(person.displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        when (state) {
            QrState.Loading -> Box(Modifier.size(260.dp), Alignment.Center) { CircularProgressIndicator() }
            is QrState.Ready -> {
                val bitmap: Bitmap = remember(state.link) { Qr.bitmap(state.link) }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shadowElevation = 2.dp,
                ) {
                    Image(
                        bitmap.asImageBitmap(), contentDescription = stringResource(R.string.qr_code),
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.padding(14.dp).size(250.dp),
                    )
                }
                if (state.example) {
                    Text(stringResource(R.string.qr_example_note), color = MaterialTheme.colorScheme.secondary, textAlign = TextAlign.Center)
                } else if (minutesLeft != null) {
                    Text(
                        stringResource(R.string.qr_minutes_left, minutesLeft),
                        color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    )
                }
                Text(
                    stringResource(R.string.qr_explain, person.givenName),
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge,
                )
                Button(onClick = onShare, modifier = Modifier.fillMaxWidth().height(50.dp), enabled = !state.example) {
                    Icon(painterResource(R.drawable.ic_chat), null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.invite_on_whatsapp))
                }
                Text(
                    stringResource(R.string.qr_share_hint), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is QrState.NotReady -> {
                Text(stringResource(state.message), textAlign = TextAlign.Center)
                if (state.needsMobileSignIn) Button(onClick = onMembers) { Text(stringResource(R.string.sign_in_with_mobile)) }
                else OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
            }
        }
        OutlinedButton(onClick = onScan, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Icon(painterResource(R.drawable.ic_scan), null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.scan_relative_qr))
        }
        Card(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.qr_how), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Scan a relative's QR code (or open their link) and say how they are related to you. */
@Composable
fun JoinScreen(
    vm: FamilyViewModel,
    snackbar: SnackbarHostState,
    link: String?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    onMembers: () -> Unit,
    joinVm: JoinViewModel = viewModel(),
) {
    val state by joinVm.join.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scannedOnce by rememberSaveable { mutableStateOf(false) }

    fun scan() {
        Qr.scan(
            context,
            onResult = { text -> if (text != null) joinVm.start(text, vm.me.value) },
            onError = { e -> scope.launch { snackbar.showSnackbar(context.getString(R.string.err_scanner, e.message ?: "")) } },
        )
    }

    LaunchedEffect(link) {
        joinVm.reset()
        if (link != null) joinVm.start(link, vm.me.value)
        else if (!scannedOnce) { scannedOnce = true; scan() }
    }
    LaunchedEffect(state) {
        val s = state
        if (s is JoinState.Done) {
            snackbar.showSnackbar(context.getString(R.string.msg_welcome_family, s.familyName))
        }
    }
    LaunchedEffect(state) { if (state is JoinState.Done) onDone() }
    LaunchedEffect(state) { if (state is JoinState.Requested) vm.waitingForApproval.value = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.join_family)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val m = Modifier.padding(padding)
        when (val s = state) {
            JoinState.Idle -> ScanStart(m, onScan = ::scan, onPaste = { joinVm.start(it, vm.me.value) })
            JoinState.Working, is JoinState.Done -> Box(m.fillMaxSize(), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.joining))
                }
            }
            is JoinState.Requested -> RequestSentContent(m, s.personName, onOk = onDone)
            is JoinState.Choose -> ChooseRelationContent(
                modifier = m,
                qrPerson = s.qrPerson,
                familyName = s.familyName,
                needMyName = s.needMyName,
                asking = s.asking,
                onChoose = { relation, name, surname, gender -> joinVm.choose(relation, vm.me.value, name, surname, gender) },
                onJustLook = joinVm::justLook,
            )
            is JoinState.Failed -> Column(
                m.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                Text(stringResource(s.message), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                if (s.needsMobileSignIn) Button(onClick = onMembers) { Text(stringResource(R.string.sign_in_with_mobile)) }
                FilledTonalButton(onClick = { joinVm.reset(); scan() }) { Text(stringResource(R.string.try_again)) }
            }
        }
    }
}

@Composable
private fun ScanStart(modifier: Modifier, onScan: () -> Unit, onPaste: (String) -> Unit) {
    var pasted by rememberSaveable { mutableStateOf("") }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(R.drawable.ic_qr), null, Modifier.size(96.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.scan_explain), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onScan, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Icon(painterResource(R.drawable.ic_scan), null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.scan_qr))
        }
        Text(stringResource(R.string.or), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = pasted, onValueChange = { pasted = it },
            label = { Text(stringResource(R.string.paste_link)) },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
        )
        OutlinedButton(onClick = { onPaste(pasted) }, enabled = pasted.isNotBlank()) { Text(stringResource(R.string.join_family)) }
    }
}

/** "Who is Ramesh to you?" with one big button per relation. */
@Composable
fun ChooseRelationContent(
    modifier: Modifier = Modifier,
    qrPerson: Person,
    familyName: String,
    needMyName: Boolean,
    asking: Boolean = false,
    onChoose: (RelationKind?, String, String, Gender) -> Unit,
    onJustLook: () -> Unit,
) {
    // null = "this is me"; NONE = nothing chosen yet.
    var chosen by rememberSaveable { mutableStateOf<String?>(NONE) }
    var name by rememberSaveable { mutableStateOf("") }
    var surname by rememberSaveable { mutableStateOf(qrPerson.surname) }
    var gender by rememberSaveable { mutableStateOf(Gender.UNKNOWN) }
    val g = qrPerson.gender
    val options = buildList {
        add(ME to R.string.this_is_me)
        if (g != Gender.FEMALE) add(RelationKind.FATHER.name to R.string.my_father)
        if (g != Gender.MALE) add(RelationKind.MOTHER.name to R.string.my_mother)
        add(RelationKind.SPOUSE.name to if (g == Gender.FEMALE) R.string.my_wife else if (g == Gender.MALE) R.string.my_husband else R.string.my_spouse)
        if (g != Gender.FEMALE) add(RelationKind.BROTHER.name to R.string.my_brother)
        if (g != Gender.MALE) add(RelationKind.SISTER.name to R.string.my_sister)
        if (g != Gender.FEMALE) add(RelationKind.SON.name to R.string.my_son)
        if (g != Gender.MALE) add(RelationKind.DAUGHTER.name to R.string.my_daughter)
    }
    val relation = chosen?.takeIf { it != ME && it != NONE }?.let { RelationKind.valueOf(it) }
    val askName = needMyName && chosen != ME && chosen != NONE
    val ready = chosen != NONE && (!askName || (name.isNotBlank() && gender != Gender.UNKNOWN))

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Initials(qrPerson, 72.dp)
        Text(
            stringResource(R.string.who_is_to_you, qrPerson.displayName.ifBlank { stringResource(R.string.this_person) }),
            style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold,
        )
        if (familyName.isNotBlank()) Text(familyName, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (asking) {
            Card(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ask_explain), Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            maxItemsInEachRow = 2,
        ) {
            options.forEach { (key, label) ->
                val selected = chosen == key
                Surface(
                    onClick = { chosen = key },
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).height(56.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(stringResource(label), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        if (askName) {
            Text(stringResource(R.string.about_you), style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
            NameAndGender(name, { name = it }, surname, { surname = it }, gender, { gender = it })
        }
        Button(
            onClick = { onChoose(relation, name, surname, gender) },
            enabled = ready,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(stringResource(if (asking) R.string.send_request else R.string.join_family)) }
        if (!asking) TextButton(onClick = onJustLook) { Text(stringResource(R.string.just_look)) }
    }
}

/** "Request sent ✓ — someone in Suresh Sharma's family will accept you." */
@Composable
fun RequestSentContent(modifier: Modifier = Modifier, personName: String, onOk: () -> Unit) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text("✅", fontSize = 56.sp)
        Text(stringResource(R.string.request_sent), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.request_sent_explain, personName.ifBlank { stringResource(R.string.this_person) }),
            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge,
        )
        Button(onClick = onOk, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.ok)) }
    }
}

private const val ME = "ME"
private const val NONE = "NONE"
