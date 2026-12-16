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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.components.PersonField
import com.vanshavali.app.ui.components.SectionTitle
import com.vanshavali.core.gotra.Finding
import com.vanshavali.core.gotra.GotraAdvisor
import com.vanshavali.core.gotra.GotraCustom
import com.vanshavali.core.gotra.GotraProfile
import com.vanshavali.core.gotra.GotraRole
import com.vanshavali.core.gotra.Severity
import com.vanshavali.core.gotra.Side
import com.vanshavali.core.graph.FamilyGraph

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GotraScreen(vm: FamilyViewModel, initialA: Long?, onBack: () -> Unit) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    var manual by rememberSaveable { mutableStateOf(false) }
    var custom by rememberSaveable { mutableStateOf(GotraCustom.SAME_GOTRA) }
    var a by rememberSaveable { mutableStateOf(initialA) }
    var b by rememberSaveable { mutableStateOf<Long?>(null) }
    // Manual entry: [own, mother, father's mother, mother's mother] for each side.
    var manualA by rememberSaveable { mutableStateOf(listOf("", "", "", "")) }
    var manualB by rememberSaveable { mutableStateOf(listOf("", "", "", "")) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.gotra_check)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        val g = graph
        if (g == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
        } else Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.gotra_intro), style = MaterialTheme.typography.bodyMedium)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!manual, { manual = false }, { Text(stringResource(R.string.from_family_tree)) })
                FilterChip(manual, { manual = true }, { Text(stringResource(R.string.enter_gotras)) })
            }

            Text(stringResource(R.string.custom_followed), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(custom == GotraCustom.SAME_GOTRA, { custom = GotraCustom.SAME_GOTRA }, { Text(stringResource(R.string.custom_same)) })
                FilterChip(custom == GotraCustom.THREE_GOTRA, { custom = GotraCustom.THREE_GOTRA }, { Text(stringResource(R.string.custom_three)) })
                FilterChip(custom == GotraCustom.FOUR_GOTRA, { custom = GotraCustom.FOUR_GOTRA }, { Text(stringResource(R.string.custom_four)) })
            }

            val findings: List<Finding>?
            val nameA: String
            val nameB: String
            if (!manual) {
                PersonField(stringResource(R.string.person_a), g, g[a], { a = it.id })
                PersonField(stringResource(R.string.person_b), g, g[b], { b = it.id })
                val idA = a
                val idB = b
                nameA = g[idA]?.givenName ?: "A"
                nameB = g[idB]?.givenName ?: "B"
                findings = if (idA != null && idB != null && g[idA] != null && g[idB] != null && idA != idB) {
                    val report = remember(g, idA, idB, custom) { GotraAdvisor.check(g, idA, idB, custom) }
                    ProfileSummary(nameA, report.profileA, custom)
                    ProfileSummary(nameB, report.profileB, custom)
                    report.findings
                } else null
            } else {
                nameA = stringResource(R.string.side_a)
                nameB = stringResource(R.string.side_b)
                SectionTitle(nameA, Modifier.padding(0.dp))
                ManualGotras(manualA, custom) { manualA = it }
                SectionTitle(nameB, Modifier.padding(0.dp))
                ManualGotras(manualB, custom) { manualB = it }
                val pa = manualA.toProfile()
                val pb = manualB.toProfile()
                findings = if (pa.own == null && pb.own == null) null else remember(pa, pb, custom) {
                    GotraAdvisor.checkProfiles(pa, pb, custom).let { list ->
                        if (list.none { it.severity >= Severity.CAUTION }) list + Finding.NoIssues else list
                    }.sortedByDescending { it.severity }
                }
            }

            if (findings != null) {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.results), style = MaterialTheme.typography.titleMedium)
                        findings.forEach { FindingRow(it, g, nameA, nameB) }
                    }
                }
            }

            HorizontalDivider()
            Text(stringResource(R.string.gotra_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun List<String>.toProfile() = GotraProfile(
    own = this[0].trim().ifEmpty { null },
    mother = this[1].trim().ifEmpty { null },
    fathersMother = this[2].trim().ifEmpty { null },
    mothersMother = this[3].trim().ifEmpty { null },
)

@Composable
private fun roleLabel(role: GotraRole): String = stringResource(
    when (role) {
        GotraRole.OWN -> R.string.role_own
        GotraRole.MOTHER -> R.string.role_mother
        GotraRole.FATHERS_MOTHER -> R.string.role_fathers_mother
        GotraRole.MOTHERS_MOTHER -> R.string.role_mothers_mother
    },
)

@Composable
private fun ManualGotras(values: List<String>, custom: GotraCustom, onChange: (List<String>) -> Unit) {
    GotraRole.entries.forEachIndexed { i, role ->
        if (role in custom.roles) {
            OutlinedTextField(
                value = values[i],
                onValueChange = { v -> onChange(values.toMutableList().also { it[i] = v }) },
                label = { Text(roleLabel(role)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ProfileSummary(name: String, profile: GotraProfile, custom: GotraCustom) {
    val unknown = stringResource(R.string.unknown_short)
    // Labels are read first: composable calls can't run inside joinToString's lambda.
    val labels = custom.roles.map { role -> roleLabel(role) to (profile[role] ?: unknown) }
    Text(
        "$name: " + labels.joinToString(" · ") { (label, value) -> "$label: $value" },
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun FindingRow(finding: Finding, g: FamilyGraph, nameA: String, nameB: String) {
    val (icon, tint) = when (finding.severity) {
        Severity.CONFLICT -> Icons.Filled.Warning to MaterialTheme.colorScheme.error
        Severity.CAUTION -> Icons.Filled.Warning to Color(0xFFB45F06)
        Severity.INFO -> Icons.Filled.Info to MaterialTheme.colorScheme.onSurfaceVariant
        Severity.OK -> Icons.Filled.CheckCircle to Color(0xFF3D7A2A)
    }
    fun name(side: Side) = if (side == Side.A) nameA else nameB
    fun other(side: Side) = if (side == Side.A) nameB else nameA
    val text = when (finding) {
        is Finding.SameGotra -> stringResource(R.string.finding_same, finding.gotra)
        is Finding.CrossGotra -> stringResource(R.string.finding_cross, name(finding.side), finding.gotra, other(finding.side), roleLabel(finding.role))
        is Finding.Missing -> stringResource(R.string.finding_missing, name(finding.side), roleLabel(finding.role))
        is Finding.Sapinda ->
            if (finding.lineal) stringResource(R.string.finding_sapinda_lineal)
            else stringResource(R.string.finding_sapinda, finding.commonAncestorIds.mapNotNull { g[it]?.displayName }.joinToString(", "))
        is Finding.BloodRelated -> stringResource(
            R.string.finding_blood,
            finding.relationship.to.givenName,
            finding.relationship.from.givenName,
            finding.relationship.hindi?.roman ?: finding.relationship.english,
        )
        Finding.NoIssues -> stringResource(R.string.finding_none)
    }
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(end = 10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
