package com.vanshavali.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.components.PersonField
import com.vanshavali.core.kinship.Relationship
import com.vanshavali.core.kinship.RelationshipFinder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RelationshipScreen(vm: FamilyViewModel, initialA: Long?, initialB: Long?, onBack: () -> Unit) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    var a by rememberSaveable { mutableStateOf(initialA) }
    var b by rememberSaveable { mutableStateOf(initialB) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.relationship_finder)) },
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
            Text(stringResource(R.string.relationship_intro), style = MaterialTheme.typography.bodyMedium)
            PersonField(stringResource(R.string.person_a), g, g[a], { a = it.id })
            TextButton(onClick = { val t = a; a = b; b = t }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.swap))
            }
            PersonField(stringResource(R.string.person_b), g, g[b], { b = it.id })

            val idA = a
            val idB = b
            if (idA != null && idB != null && g[idA] != null && g[idB] != null) {
                val forward = remember(g, idA, idB) { RelationshipFinder(g).find(idA, idB) }
                val backward = remember(g, idA, idB) { RelationshipFinder(g).find(idB, idA) }
                if (forward == null || backward == null) {
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.no_connection), Modifier.padding(16.dp))
                    }
                } else {
                    RelationshipCard(forward, primary = true)
                    RelationshipCard(backward, primary = false)
                }
            }
        }
    }
}

@Composable
private fun RelationshipCard(rel: Relationship, primary: Boolean) {
    val colors = if (primary) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else CardDefaults.cardColors()
    Card(Modifier.fillMaxWidth(), colors = colors) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.is_relation_of, rel.to.displayName, rel.from.displayName), style = MaterialTheme.typography.bodyMedium)
            rel.hindi?.let {
                Text(it.devanagari, style = if (primary) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium)
                Text(it.roman, style = MaterialTheme.typography.titleMedium)
            }
            Text(rel.english, style = if (rel.hindi == null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge)
            if (rel.hops.size > 1) {
                val chain = buildString {
                    append(rel.from.givenName)
                    rel.hops.forEach { hop -> append(" → ").append(hop.person.givenName) }
                }
                Text(chain, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("(${rel.description})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
