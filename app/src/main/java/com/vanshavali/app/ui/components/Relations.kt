package com.vanshavali.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.vanshavali.app.R
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.kinship.Relationship
import com.vanshavali.core.model.Gender

@Composable
fun relationLabel(kind: RelationKind): String = stringResource(
    when (kind) {
        RelationKind.FATHER -> R.string.rel_father
        RelationKind.MOTHER -> R.string.rel_mother
        RelationKind.SPOUSE -> R.string.rel_spouse
        RelationKind.SON -> R.string.rel_son
        RelationKind.DAUGHTER -> R.string.rel_daughter
        RelationKind.BROTHER -> R.string.rel_brother
        RelationKind.SISTER -> R.string.rel_sister
    },
)

/** "Husband" or "Wife" for the spouse of someone of [gender]. */
@Composable
fun spouseLabel(ofGender: Gender): String = stringResource(
    when (ofGender) {
        Gender.MALE -> R.string.rel_wife
        Gender.FEMALE -> R.string.rel_husband
        Gender.UNKNOWN -> R.string.rel_spouse
    },
)

@Composable
fun inHindi(): Boolean = LocalConfiguration.current.locales[0].language == "hi"

/** "Chacha (father's brother)" style text for how someone is related to the user. */
@Composable
fun relationText(relation: Relationship): String {
    val hindi = relation.hindi
    return when {
        hindi != null && inHindi() -> hindi.devanagari
        hindi != null -> "${hindi.roman} (${relation.english})"
        else -> relation.english
    }
}

/** Just the word: "Chacha" / "चाचा", or the English when there is no Hindi word. */
@Composable
fun relationWord(relation: Relationship): String {
    val hindi = relation.hindi
    return when {
        hindi != null && inHindi() -> hindi.devanagari
        hindi != null -> hindi.roman.substringBefore(" (")
        // Short enough for a card: "great-grandfather" rather than "paternal great-grandfather".
        // A break is allowed after the hyphen, so "great-grandfather" never splits inside a word.
        else -> relation.english.removePrefix("paternal ").removePrefix("maternal ").replace("-", "-\u200B")
    }
}
