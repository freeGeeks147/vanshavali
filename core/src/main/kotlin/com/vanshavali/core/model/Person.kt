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
    /** Mobile number in international form (+919876543210). Lets the person join the family by signing in. */
    val phone: String? = null,
    /** Birthday (day and month), used for reminders; [birthYear] may still be unknown. */
    val birthMonth: Int? = null,
    val birthDay: Int? = null,
    /** Date of passing (day and month), for the yearly remembrance. */
    val deathMonth: Int? = null,
    val deathDay: Int? = null,
    /** Hindu date (tithi) of passing, for punyatithi and shraddh. */
    val deathTithi: HinduDate? = null,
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
    /** Wedding day and month, for anniversary reminders. */
    val marriageMonth: Int? = null,
    val marriageDay: Int? = null,
) {
    fun normalized(): Marriage =
        if (partner1Id <= partner2Id) this else copy(partner1Id = partner2Id, partner2Id = partner1Id)

    fun other(personId: Long): Long? = when (personId) {
        partner1Id -> partner2Id
        partner2Id -> partner1Id
        else -> null
    }
}

enum class Paksha { SHUKLA, KRISHNA }

/**
 * A date in the Hindu lunar calendar: [month] 1..12 counted from Chaitra (1) to Phalguna (12) in the
 * amanta reckoning (month ends at amavasya), [paksha], and [tithi] 1..15. Shukla 15 is Purnima,
 * Krishna 15 is Amavasya.
 */
@Serializable
data class HinduDate(val month: Int, val paksha: Paksha, val tithi: Int) {
    init {
        require(month in 1..12) { "month $month" }
        require(tithi in 1..15) { "tithi $tithi" }
    }

    /** Compact text form for storage: "6K9" = Bhadrapada Krishna Navami. */
    fun encode(): String = "$month${if (paksha == Paksha.SHUKLA) 'S' else 'K'}$tithi"

    /**
     * The month name under the purnimanta reckoning used in most of North India, where the dark
     * fortnight belongs to the next month: amanta Bhadrapada Krishna is purnimanta Ashwin Krishna.
     */
    val purnimantaMonth: Int get() = if (paksha == Paksha.KRISHNA) month % 12 + 1 else month

    companion object {
        fun decode(text: String?): HinduDate? {
            if (text.isNullOrBlank()) return null
            val m = Regex("""^(\d{1,2})([SK])(\d{1,2})$""").matchEntire(text.trim()) ?: return null
            return runCatching {
                HinduDate(m.groupValues[1].toInt(), if (m.groupValues[2] == "S") Paksha.SHUKLA else Paksha.KRISHNA, m.groupValues[3].toInt())
            }.getOrNull()
        }

        /** From a month in the purnimanta reckoning (as North Indian calendars print it). */
        fun fromPurnimanta(month: Int, paksha: Paksha, tithi: Int): HinduDate =
            HinduDate(if (paksha == Paksha.KRISHNA) (month + 10) % 12 + 1 else month, paksha, tithi)
    }
}
