@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.vanshavali.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vanshavali.app.R
import com.vanshavali.app.care.Care
import com.vanshavali.app.care.CareAlerts
import com.vanshavali.app.ui.Share
import com.vanshavali.core.care.CheckIn
import com.vanshavali.core.care.CheckInState

private val FINE_GREEN = Color(0xFF2E7D32)

/** On the elder's own phone: one big button to tell the family "I'm fine". */
@Composable
fun ElderCheckInCard(care: Care, now: Long, onFine: () -> Unit, onHelp: () -> Unit, modifier: Modifier = Modifier) {
    val state = care.state(now)
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (state == CheckInState.HELP) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (state) {
                CheckInState.FINE -> {
                    Text(
                        stringResource(R.string.checkin_done, CareAlerts.timeText(care.lastOk ?: now)),
                        style = MaterialTheme.typography.titleMedium, color = FINE_GREEN, fontWeight = FontWeight.SemiBold,
                    )
                    Text(stringResource(R.string.checkin_done_sub), style = MaterialTheme.typography.bodyMedium)
                }
                CheckInState.HELP -> {
                    Text(
                        stringResource(R.string.checkin_help_told, CareAlerts.timeText(care.lastHelp ?: now)),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    )
                    Button(onClick = onFine, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text(stringResource(R.string.checkin_fine_now), fontSize = 18.sp)
                    }
                }
                else -> {
                    Text(stringResource(R.string.checkin_ask), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Button(
                        onClick = onFine,
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = FINE_GREEN),
                    ) { Text(stringResource(R.string.checkin_fine_button), fontSize = 22.sp, color = Color.White) }
                    OutlinedButton(
                        onClick = onHelp,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text(stringResource(R.string.checkin_help_button)) }
                }
            }
        }
    }
}

/** One line about an elder: fine today, not yet, no word, or asked for help. */
@Composable
fun checkInStatusText(care: Care, state: CheckInState): String = when (state) {
    CheckInState.FINE -> stringResource(R.string.checkin_status_fine, care.name, CareAlerts.timeText(care.lastOk ?: 0L))
    CheckInState.WAITING -> stringResource(R.string.checkin_status_waiting, care.name, CheckIn.clock(care.deadline))
    CheckInState.LATE -> stringResource(R.string.checkin_status_late, care.name)
    CheckInState.HELP -> stringResource(R.string.checkin_status_help, care.name, CareAlerts.timeText(care.lastHelp ?: 0L))
}

/** For relatives: how an elder is today, with a call button when something is wrong. */
@Composable
fun WatchedCareCard(care: Care, now: Long, phone: String?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val state = care.state(now)
    val context = LocalContext.current
    val worry = state == CheckInState.LATE || state == CheckInState.HELP
    Card(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when (state) {
                CheckInState.HELP -> MaterialTheme.colorScheme.errorContainer
                CheckInState.LATE -> MaterialTheme.colorScheme.tertiaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                checkInStatusText(care, state),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (worry) FontWeight.SemiBold else FontWeight.Normal,
                color = if (state == CheckInState.FINE) FINE_GREEN else MaterialTheme.colorScheme.onSurface,
            )
            if (worry && phone != null) {
                Spacer(Modifier.size(8.dp))
                FilledTonalButton(onClick = { Share.call(context, phone) }) {
                    Icon(Icons.Filled.Call, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text(stringResource(R.string.call))
                }
            }
        }
    }
}
