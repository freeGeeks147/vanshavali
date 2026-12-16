package com.vanshavali.app.ui.components

import android.content.res.Resources
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vanshavali.app.R
import com.vanshavali.app.ui.Share
import com.vanshavali.app.ui.screens.relationText
import com.vanshavali.core.calendar.EventKind
import com.vanshavali.core.calendar.FamilyEvent
import com.vanshavali.core.calendar.QuestionKind
import com.vanshavali.core.calendar.TreeQuestion
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.kinship.Relationship
import com.vanshavali.core.model.Gender
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** "Suresh turns 65", "Remembering Ramesh (15 years)", ... Also used by the morning notification. */
fun eventTitle(res: Resources, event: FamilyEvent, graph: FamilyGraph): String {
    val people = event.personIds.mapNotNull { graph[it] }
    val first = people.firstOrNull()?.displayName ?: ""
    return when (event.kind) {
        EventKind.BIRTHDAY -> event.years?.let { res.getString(R.string.ev_birthday_years, first, it) }
            ?: res.getString(R.string.ev_birthday, first)
        EventKind.WEDDING_ANNIVERSARY -> {
            val second = people.getOrNull(1)?.displayName ?: ""
            event.years?.let { res.getString(R.string.ev_anniversary_years, first, second, it) }
                ?: res.getString(R.string.ev_anniversary, first, second)
        }
        EventKind.DEATH_ANNIVERSARY -> event.years?.let { res.getString(R.string.ev_remembrance_years, first, it) }
            ?: res.getString(R.string.ev_remembrance, first)
        EventKind.PUNYATITHI -> res.getString(R.string.ev_punyatithi, first)
        EventKind.PITRU_PAKSHA_SHRADDH -> res.getString(R.string.ev_shraddh, people.joinToString(", ") { it.displayName })
    }
}

fun eventEmoji(kind: EventKind) = when (kind) {
    EventKind.BIRTHDAY -> "🎂"
    EventKind.WEDDING_ANNIVERSARY -> "💍"
    EventKind.DEATH_ANNIVERSARY, EventKind.PUNYATITHI -> "🪔"
    EventKind.PITRU_PAKSHA_SHRADDH -> "🙏"
}

@Composable
fun relativeDay(date: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(today, date)) {
    0L -> stringResource(R.string.today)
    1L -> stringResource(R.string.tomorrow)
    in 2L..6L -> stringResource(R.string.in_days, ChronoUnit.DAYS.between(today, date).toInt()) + " · " + shortDate(date)
    else -> shortDate(date)
}

/** One line of the family calendar, with a button to send wishes where that makes sense. */
@Composable
fun EventRow(
    event: FamilyEvent,
    graph: FamilyGraph,
    today: LocalDate,
    purnimanta: Boolean,
    relations: Map<Long, Relationship>,
    onOpenPerson: (Long) -> Unit,
) {
    val context = LocalContext.current
    val people = event.personIds.mapNotNull { graph[it] }
    if (people.isEmpty()) return
    val first = people.first()
    val names = people.joinToString(", ") { it.displayName }
    val title = eventTitle(context.resources, event, graph)
    val details = buildList {
        add(relativeDay(event.date, today))
        event.tithi?.let {
            val label = hinduDateLabel(it, purnimanta)
            add(if (event.tithiEstimated) stringResource(R.string.tithi_estimated, label) else label)
        }
        if (people.size == 1) relations[first.id]?.let { add(relationText(it)) }
    }.joinToString(" · ")

    ListItem(
        modifier = Modifier.clickable { onOpenPerson(first.id) },
        leadingContent = { Text(eventEmoji(event.kind), fontSize = 28.sp) },
        headlineContent = { Text(title) },
        supportingContent = { Text(details) },
        trailingContent = {
            when (event.kind) {
                EventKind.BIRTHDAY -> {
                    val text = stringResource(R.string.wish_birthday, first.givenName)
                    TextButton(onClick = { Share.whatsApp(context, first.phone, text) }) { Text(stringResource(R.string.wish)) }
                }
                EventKind.WEDDING_ANNIVERSARY -> {
                    val text = stringResource(R.string.wish_anniversary, first.givenName, people.getOrNull(1)?.givenName ?: "")
                    val phone = people.firstNotNullOfOrNull { it.phone }
                    TextButton(onClick = { Share.whatsApp(context, phone, text) }) { Text(stringResource(R.string.wish)) }
                }
                else -> {
                    val text = stringResource(R.string.share_remembrance, names)
                    TextButton(onClick = { Share.whatsApp(context, null, text) }) { Text(stringResource(R.string.share)) }
                }
            }
        },
    )
}

/** Today's small question that grows the tree. */
@Composable
fun QuestionCard(
    question: TreeQuestion,
    graph: FamilyGraph,
    onAnswer: () -> Unit,
) {
    val context = LocalContext.current
    val person = graph[question.personId] ?: return
    val name = person.displayName
    val text = when (question.kind) {
        QuestionKind.FATHER -> stringResource(R.string.q_father, name)
        QuestionKind.MOTHER -> stringResource(R.string.q_mother, name)
        QuestionKind.BIRTHDAY -> stringResource(R.string.q_birthday, name)
        QuestionKind.DEATH_TITHI -> stringResource(R.string.q_death_tithi, name)
        QuestionKind.NATIVE_PLACE -> stringResource(R.string.q_native_place, name)
        QuestionKind.SPOUSE -> stringResource(
            if (person.gender == Gender.FEMALE) R.string.q_husband else R.string.q_wife, name,
        )
    }
    val ask = stringResource(R.string.ask_family_text, text)
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.question_of_the_day), style = MaterialTheme.typography.labelLarge)
            Text(text, style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onAnswer) { Text(stringResource(R.string.answer)) }
                TextButton(onClick = { Share.whatsApp(context, null, ask) }) { Text(stringResource(R.string.ask_family)) }
            }
        }
    }
}

/** For a question that is answered by adding a relative: which one. */
fun TreeQuestion.relationToAdd(): RelationKind? = when (kind) {
    QuestionKind.FATHER -> RelationKind.FATHER
    QuestionKind.MOTHER -> RelationKind.MOTHER
    QuestionKind.SPOUSE -> RelationKind.SPOUSE
    else -> null
}
