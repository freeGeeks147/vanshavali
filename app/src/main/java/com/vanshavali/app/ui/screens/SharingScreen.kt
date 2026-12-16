package com.vanshavali.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vanshavali.app.R
import com.vanshavali.app.cloud.CloudManager
import com.vanshavali.app.cloud.Member
import com.vanshavali.app.cloud.Role
import com.vanshavali.app.ui.PhoneStep
import com.vanshavali.app.ui.SharingViewModel
import com.vanshavali.app.ui.components.SectionTitle

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun roleLabel(role: Role): String = stringResource(
    when (role) {
        Role.OWNER -> R.string.member_owner
        Role.EDITOR -> R.string.member_editor
        Role.VIEWER -> R.string.member_viewer
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharingScreen(snackbar: SnackbarHostState, onBack: () -> Unit, vm: SharingViewModel = viewModel()) {
    val user by vm.cloud.user.collectAsStateWithLifecycle()
    val profile by vm.cloud.profile.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()

    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.family_sharing)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val p = profile
                when {
                    !vm.cloud.isAvailable -> InfoCard(stringResource(R.string.sharing_not_set_up))
                    user == null -> SignIn(vm)
                    p == null -> Box(Modifier.fillMaxWidth(), Alignment.Center) { CircularProgressIndicator() }
                    p.name.isNullOrBlank() -> AskName(vm)
                    else -> SignedIn(vm, p.name)
                }
            }
        }
    }
}

@Composable
private fun InfoCard(text: String) {
    Card(Modifier.fillMaxWidth()) { Text(text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun SignIn(vm: SharingViewModel) {
    val step by vm.step.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findActivity()
    var phone by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }

    InfoCard(stringResource(R.string.sharing_intro))
    when (val s = step) {
        PhoneStep.EnterPhone, PhoneStep.Sending -> {
            OutlinedTextField(
                value = phone, onValueChange = { phone = it.take(16) },
                label = { Text(stringResource(R.string.mobile_number)) },
                prefix = { if (!phone.trim().startsWith("+")) Text("+91 ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { activity?.let { vm.sendCode(it, phone) } },
                enabled = step == PhoneStep.EnterPhone && phone.count { it.isDigit() } >= 10,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(if (step == PhoneStep.Sending) R.string.sending else R.string.send_otp)) }
        }
        is PhoneStep.EnterCode, PhoneStep.Verifying -> {
            if (s is PhoneStep.EnterCode) Text(stringResource(R.string.otp_sent_to, s.phone))
            OutlinedTextField(
                value = code, onValueChange = { code = it.filter(Char::isDigit).take(6) },
                label = { Text(stringResource(R.string.otp_code)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { vm.verify(code) },
                enabled = step is PhoneStep.EnterCode && code.length == 6,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(if (step == PhoneStep.Verifying) R.string.verifying else R.string.verify)) }
            TextButton(onClick = { code = ""; vm.changeNumber() }) { Text(stringResource(R.string.change_number)) }
        }
    }
}

@Composable
private fun AskName(vm: SharingViewModel) {
    var name by rememberSaveable { mutableStateOf("") }
    Text(stringResource(R.string.your_name_title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.your_name_explain), style = MaterialTheme.typography.bodyMedium)
    OutlinedTextField(
        value = name, onValueChange = { name = it.take(60) },
        label = { Text(stringResource(R.string.given_name)) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
    Button(onClick = { vm.saveName(name) }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.save))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignedIn(vm: SharingViewModel, myName: String) {
    val families by vm.cloud.families.collectAsStateWithLifecycle()
    val activeId by vm.cloud.activeFamilyId.collectAsStateWithLifecycle()
    val role by vm.cloud.activeRole.collectAsStateWithLifecycle()
    val user by vm.cloud.user.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var joining by remember { mutableStateOf(false) }
    var confirmCopy by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    SectionTitle(stringResource(R.string.which_tree), Modifier.padding(0.dp))
    SpaceRow(stringResource(R.string.this_phone_only), stringResource(R.string.this_phone_only_explain), activeId == null) { vm.select(null) }
    families.forEach { f ->
        SpaceRow(f.name, roleLabel(f.role), activeId == f.id) { vm.select(f.id) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { creating = true }) { Text(stringResource(R.string.create_family)) }
        OutlinedButton(onClick = { joining = true }) { Text(stringResource(R.string.join_with_code)) }
    }

    val active = families.firstOrNull { it.id == activeId }
    if (active != null) {
        SectionTitle(stringResource(R.string.members_of, active.name), Modifier.padding(0.dp))
        val members by vm.members.collectAsStateWithLifecycle()
        members.forEach { m ->
            MemberRow(m, isMe = m.uid == user?.uid, iAmOwner = role == Role.OWNER, vm = vm)
        }
        if (role == Role.OWNER) InviteSection(vm, active.name)
        if (role?.canEdit == true) {
            OutlinedButton(onClick = { confirmCopy = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.copy_phone_tree))
            }
        }
        if (role != null && role != Role.OWNER) {
            TextButton(onClick = { confirmLeave = true }) { Text(stringResource(R.string.leave_family)) }
        }
    }

    SectionTitle(stringResource(R.string.account), Modifier.padding(0.dp))
    Text(stringResource(R.string.signed_in_as, myName, user?.phoneNumber ?: ""), style = MaterialTheme.typography.bodyMedium)
    OutlinedButton(onClick = { vm.signOut() }) { Text(stringResource(R.string.sign_out)) }

    if (creating) CreateFamilyDialog(vm) { creating = false }
    if (joining) JoinDialog(vm) { joining = false }
    if (confirmCopy) {
        ConfirmDialog(stringResource(R.string.copy_phone_tree), stringResource(R.string.copy_phone_tree_explain), { confirmCopy = false }) {
            vm.copyPhoneTreeIntoActiveFamily()
        }
    }
    if (confirmLeave && active != null) {
        ConfirmDialog(stringResource(R.string.leave_family), stringResource(R.string.leave_explain, active.name), { confirmLeave = false }) {
            vm.leave()
        }
    }
}

@Composable
private fun SpaceRow(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { RadioButton(selected = selected, onClick = onClick) },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
    )
}

@Composable
private fun MemberRow(member: Member, isMe: Boolean, iAmOwner: Boolean, vm: SharingViewModel) {
    var menu by remember { mutableStateOf(false) }
    val name = member.name.ifBlank { stringResource(R.string.unnamed_member) }
    ListItem(
        headlineContent = { Text(if (isMe) stringResource(R.string.you_marker, name) else name) },
        supportingContent = { Text(roleLabel(member.role)) },
        trailingContent = if (iAmOwner && !isMe) {
            {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (member.role != Role.EDITOR) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.make_editor)) }, onClick = { menu = false; vm.setRole(member, Role.EDITOR) })
                        }
                        if (member.role != Role.VIEWER) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.make_viewer)) }, onClick = { menu = false; vm.setRole(member, Role.VIEWER) })
                        }
                        DropdownMenuItem(text = { Text(stringResource(R.string.remove_member)) }, onClick = { menu = false; vm.remove(member) })
                    }
                }
            }
        } else null,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InviteSection(vm: SharingViewModel, familyName: String) {
    val context = LocalContext.current
    val invite by vm.lastInvite.collectAsStateWithLifecycle()
    var role by rememberSaveable { mutableStateOf(Role.EDITOR) }

    SectionTitle(stringResource(R.string.invite_title), Modifier.padding(0.dp))
    Text(stringResource(R.string.invite_explain), style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(role == Role.EDITOR, { role = Role.EDITOR }, { Text(stringResource(R.string.can_edit)) })
        FilterChip(role == Role.VIEWER, { role = Role.VIEWER }, { Text(stringResource(R.string.can_only_view)) })
    }
    Button(onClick = { vm.invite(role) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.create_invite)) }

    val current = invite
    if (current != null) {
        val (code, codeRole) = current
        val shareText = stringResource(R.string.invite_message, familyName, code, CloudManager.INVITE_DAYS)
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(roleLabel(codeRole), style = MaterialTheme.typography.labelLarge)
                Text(code.chunked(4).joinToString(" "), fontFamily = FontFamily.Monospace, fontSize = 32.sp)
                Text(stringResource(R.string.invite_valid_days, CloudManager.INVITE_DAYS), style = MaterialTheme.typography.bodySmall)
                Row(Modifier.padding(top = 8.dp)) {
                    Button(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText)
                        context.startActivity(Intent.createChooser(send, null))
                    }) { Text(stringResource(R.string.share_invite)) }
                }
            }
        }
    }
}

@Composable
private fun CreateFamilyDialog(vm: SharingViewModel, onDismiss: () -> Unit) {
    val phoneTreeSize by vm.phoneTreeSize.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }
    var copy by rememberSaveable { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.create_family)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.create_family_explain))
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(60) },
                    label = { Text(stringResource(R.string.family_name)) },
                    placeholder = { Text(stringResource(R.string.family_name_example)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    singleLine = true,
                )
                if (phoneTreeSize > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = copy, onCheckedChange = { copy = it })
                        Text(stringResource(R.string.copy_phone_tree_count, phoneTreeSize))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.createFamily(name, copy && phoneTreeSize > 0); onDismiss() }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.create))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun JoinDialog(vm: SharingViewModel, onDismiss: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    val clean = CloudManager.normalizeCode(code)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.join_with_code)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.join_explain))
                OutlinedTextField(
                    value = code, onValueChange = { code = it.take(12) },
                    label = { Text(stringResource(R.string.invite_code)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.join(clean); onDismiss() }, enabled = clean.length == CloudManager.CODE_LENGTH) {
                Text(stringResource(R.string.join))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ConfirmDialog(title: String, body: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
