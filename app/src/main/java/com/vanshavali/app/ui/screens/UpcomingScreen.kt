package com.vanshavali.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.ui.FamilyViewModel
import com.vanshavali.app.ui.components.EventRow
import com.vanshavali.app.ui.components.SectionTitle
import com.vanshavali.app.ui.components.relativeDay

/** The family calendar for the coming weeks: birthdays, anniversaries, punyatithis and shraddh. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingScreen(vm: FamilyViewModel, onBack: () -> Unit, onOpenPerson: (Long) -> Unit) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val purnimanta by vm.purnimanta.collectAsStateWithLifecycle()
    val relations by vm.relationsToMe.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.upcoming)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        val g = graph
        val t = today
        if (g == null || t == null) {
            Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            t.pitruPaksha?.let { range -> item { PitruPakshaBanner(range, t.date) } }
            if (t.events.isEmpty()) {
                item { Text(stringResource(R.string.no_upcoming), Modifier.padding(24.dp)) }
            }
            t.events.groupBy { it.date }.forEach { (date, events) ->
                item(key = "h$date") { SectionTitle(relativeDay(date, t.date)) }
                items(events, key = { "${it.date}-${it.kind}-${it.personIds}" }) { e ->
                    EventRow(e, g, t.date, purnimanta, relations, onOpenPerson)
                }
            }
            item {
                Text(
                    stringResource(R.string.tithi_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}
