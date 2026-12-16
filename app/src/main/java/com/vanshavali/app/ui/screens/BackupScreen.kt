package com.vanshavali.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vanshavali.app.R
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.components.SectionTitle
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(vm: FamilyViewModel, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val canEdit by vm.canEdit.collectAsStateWithLifecycle()
    val isShared by vm.isShared.collectAsStateWithLifecycle()
    var hideLiving by rememberSaveable { mutableStateOf(true) }
    var confirmReplace by remember { mutableStateOf(false) }
    var replaceOnImport by rememberSaveable { mutableStateOf(false) }

    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(vm::writeBackup)
    }
    val saveGedcom = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let { vm.writeGedcom(it, hideLiving) }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importBackup(it, replaceExisting = replaceOnImport) }
    }
    val backupTypes = arrayOf("application/json", "application/octet-stream", "text/plain")
    val today = LocalDate.now().toString()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.backup_export)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(if (isShared) R.string.privacy_note_shared else R.string.privacy_note),
                    Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium,
                )
            }

            SectionTitle(stringResource(R.string.backup), Modifier.padding(0.dp))
            Text(stringResource(R.string.backup_explain), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { saveBackup.launch("vanshavali-backup-$today.json") }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.save_backup))
            }
            if (canEdit) {
                OutlinedButton(onClick = { confirmReplace = true }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.restore_backup))
                }
                OutlinedButton(onClick = { replaceOnImport = false; openBackup.launch(backupTypes) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.add_from_backup))
                }
            }

            SectionTitle(stringResource(R.string.gedcom), Modifier.padding(0.dp))
            Text(stringResource(R.string.gedcom_explain), style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = hideLiving, onCheckedChange = { hideLiving = it })
                Text(stringResource(R.string.hide_living))
            }
            Button(onClick = { saveGedcom.launch("vanshavali-$today.ged") }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.export_gedcom))
            }
        }
    }

    if (confirmReplace) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text(stringResource(R.string.restore_backup)) },
            text = { Text(stringResource(R.string.restore_warning)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReplace = false
                    replaceOnImport = true
                    openBackup.launch(backupTypes)
                }) { Text(stringResource(R.string.choose_file)) }
            },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
