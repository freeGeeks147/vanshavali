package com.vanshavali.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class Gender { MALE, FEMALE, UNKNOWN }

/**
 * One member of the family.
 *
 * Parents are stored directly on the child ([fatherId], [motherId]), so a person can never
 * have two fathers. Marriages are stored separately in [Marriage].
 *
 * Gotra convention used across the app:
 *  - [gotra] is the person's *birth* gotra (the gotra of the father's line).
 *  - It may be left blank; it is then inherited from the nearest paternal ancestor who has one
 *    (see `GotraAdvisor.effectiveGotra`). So it usually needs to be typed only once, on the
 *    eldest known male ancestor.
 *  - A married woman's "married gotra" is derived from her husband and never stored twice.
 */
@Serializable
data class Person(
    val id: Long = 0,
    val givenName: String,
    val surname: String = "",
    val gender: Gender = Gender.UNKNOWN,
    val birthYear: Int? = null,
    val deathYear: Int? = null,
    val isLiving: Boolean = true,
    val fatherId: Long? = null,
    val motherId: Long? = null,
    val gotra: String? = null,
    /** Mool gaon / native village or town of the family line. */
    val nativePlace: String? = null,
    /** Kuldevta / kuldevi (family deity). */
    val kuldevta: String? = null,
    val notes: String? = null,
) {
    val displayName: String
        get() = listOf(givenName, surname).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "?" }

    /** "1950 – 2010", "b. 1985", "d. 1990", or "" when nothing is known. */
    val lifeSpan: String
        get() = when {
            birthYear != null && deathYear != null -> "$birthYear – $deathYear"
            birthYear != null && !isLiving -> "$birthYear – ?"
            birthYear != null -> "b. $birthYear"
            deathYear != null -> "d. $deathYear"
            else -> ""
        }
}

/** A marriage between two people. Stored with partner1Id < partner2Id (see [normalized]). */
@Serializable
data class Marriage(
    val id: Long = 0,
    val partner1Id: Long,
    val partner2Id: Long,
    val marriageYear: Int? = null,
) {
    fun normalized(): Marriage =
        if (partner1Id <= partner2Id) this else copy(partner1Id = partner2Id, partner2Id = partner1Id)

    fun other(personId: Long): Long? = when (personId) {
        partner1Id -> partner2Id
        partner2Id -> partner1Id
        else -> null
    }
}
