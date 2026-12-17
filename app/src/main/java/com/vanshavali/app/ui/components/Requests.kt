package com.vanshavali.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vanshavali.app.R
import com.vanshavali.app.cloud.JoinRequest
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person

/** "Rohan Gupta wants to join. Brother of Riya Gupta. [Accept] [Decline]" */
@Composable
fun JoinRequestCard(request: JoinRequest, onAccept: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Initials(Person(givenName = request.name, surname = request.surname, gender = request.gender), 44.dp)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(
                        stringResource(R.string.request_title, request.displayName),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    )
                    Text(requestClaim(request), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text(
                stringResource(R.string.request_hint),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onAccept, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.accept)) }
                OutlinedButton(onClick = onDecline, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.decline)) }
            }
        }
    }
}

/** What the person asking says they are: "Son of Suresh Sharma". */
@Composable
fun requestClaim(request: JoinRequest): String {
    val g = request.gender
    fun by(male: Int, female: Int, other: Int) = when (g) { Gender.MALE -> male; Gender.FEMALE -> female; Gender.UNKNOWN -> other }
    val id = when (request.relation) {
        null -> R.string.claim_is
        // They said "X is my father": so they are X's son or daughter.
        RelationKind.FATHER, RelationKind.MOTHER -> by(R.string.claim_son_of, R.string.claim_daughter_of, R.string.claim_child_of)
        RelationKind.SON, RelationKind.DAUGHTER -> by(R.string.claim_father_of, R.string.claim_mother_of, R.string.claim_parent_of)
        RelationKind.BROTHER, RelationKind.SISTER -> by(R.string.claim_brother_of, R.string.claim_sister_of, R.string.claim_sibling_of)
        RelationKind.SPOUSE -> by(R.string.claim_husband_of, R.string.claim_wife_of, R.string.claim_spouse_of)
    }
    return stringResource(id, request.personName)
}

/** Shown to someone who asked to join and is waiting. */
@Composable
fun WaitingCard(onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.waiting_for_approval), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel_request)) }
        }
    }
}
