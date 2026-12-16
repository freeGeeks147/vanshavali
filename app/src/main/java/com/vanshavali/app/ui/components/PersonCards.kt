@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.vanshavali.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vanshavali.app.R
import com.vanshavali.app.ui.theme.genderTint
import com.vanshavali.core.model.Person

/** Round avatar with the person's initials, tinted by gender; greyed for those who have passed. */
@Composable
fun Initials(person: Person, size: Dp) {
    val initials = listOf(person.givenName, person.surname)
        .mapNotNull { it.trim().firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifEmpty { "?" }
    Box(
        modifier = Modifier.size(size).clip(CircleShape)
            .background(genderTint(person.gender, isSystemInDarkTheme()))
            .alpha(if (person.isLiving) 1f else 0.6f),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.36f).sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * One person in the family view: avatar, name and how they are related to the user.
 * The person in the middle ([big]) is larger and outlined.
 */
@Composable
fun PersonCard(
    person: Person,
    relation: String?,
    onClick: () -> Unit,
    big: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val late = !person.isLiving
    Surface(
        onClick = onClick,
        modifier = modifier.width(if (big) BIG_CARD else CARD).semantics { contentDescription = person.displayName },
        shape = RoundedCornerShape(18.dp),
        color = if (big) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = if (big) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        shadowElevation = if (big) 4.dp else 1.dp,
    ) {
        Column(
            Modifier.padding(horizontal = 8.dp, vertical = if (big) 14.dp else 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Initials(person, if (big) 64.dp else 46.dp)
            Text(
                (if (late) stringResource(R.string.late_prefix) + " " else "") + person.givenName,
                style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (person.surname.isNotBlank()) {
                Text(
                    person.surname,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (relation != null) {
                Text(
                    relation,
                    style = if (relation.length > 14) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

val CARD = 100.dp
val BIG_CARD = 132.dp
val LINK = 12.dp

/** An empty place in the family with a plus: "+ Father". */
@Composable
fun AddCard(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.width(CARD),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}

/** A short vertical line joining one row of the family to the next. */
@Composable
fun Connector(height: Dp = 22.dp) {
    Box(Modifier.width(2.dp).height(height).background(MaterialTheme.colorScheme.outline))
}

/** The short line between husband and wife. */
@Composable
fun CoupleLink() {
    Box(Modifier.width(LINK).height(2.dp).background(MaterialTheme.colorScheme.outline))
}
