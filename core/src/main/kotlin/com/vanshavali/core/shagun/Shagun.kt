package com.vanshavali.core.shagun

import java.time.LocalDate

/** Whether this household received the gift (at its own function) or gave it (at someone else's). */
enum class ShagunWay { RECEIVED, GAVE }

/**
 * One gift in the shagun register (lena-dena): at [occasion] on [date], [personName] gave this
 * household [amount] rupees and/or [gift] (RECEIVED), or this household gave it to them (GAVE).
 */
data class ShagunEntry(
    val id: String,
    val way: ShagunWay,
    val personName: String,
    val amount: Int = 0,
    val gift: String = "",
    val occasion: String,
    val date: LocalDate,
    /** The person in the family tree, when they were picked from it. */
    val personId: Long? = null,
    val createdAt: Long = 0,
)

/** Everything given and received with one person or family, newest first. */
data class ShagunLedger(
    val name: String,
    val personId: Long?,
    val received: Int,
    val gave: Int,
    val entries: List<ShagunEntry>,
)

/** One function (a wedding, a mundan...) and its gifts, newest first. */
data class ShagunOccasion(
    val occasion: String,
    val date: LocalDate,
    val received: Int,
    val gave: Int,
    val entries: List<ShagunEntry>,
)

object Shagun {
    const val MAX_AMOUNT = 100_000_000

    /** "Sharma ji", "sharma JI" and "Sharma-ji" are the same person. */
    fun key(name: String): String {
        val words = name.lowercase().split(Regex("[\\s\\-.,]+")).filter { it.isNotBlank() }
        val trimmed = if (words.size > 1 && words.last() in HONORIFICS) words.dropLast(1) else words
        return trimmed.joinToString(" ")
    }

    private val HONORIFICS = setOf("ji", "जी", "sahab", "saheb", "साहब")

    private fun newestFirst(entries: List<ShagunEntry>) =
        entries.sortedWith(compareByDescending<ShagunEntry> { it.date }.thenByDescending { it.createdAt })

    private fun ShagunEntry.groupKey(): String = personId?.let { "#$it" } ?: key(personName)

    /** One line per person: who has given what, and what was given to them. Latest first. */
    fun byPerson(entries: List<ShagunEntry>): List<ShagunLedger> =
        newestFirst(entries).groupBy { it.groupKey() }.values.map { list ->
            ShagunLedger(
                name = list.first().personName,
                personId = list.first().personId,
                received = list.filter { it.way == ShagunWay.RECEIVED }.sumOf { it.amount },
                gave = list.filter { it.way == ShagunWay.GAVE }.sumOf { it.amount },
                entries = list,
            )
        }

    /** One line per function. Latest first. */
    fun byOccasion(entries: List<ShagunEntry>): List<ShagunOccasion> =
        newestFirst(entries).groupBy { key(it.occasion) }.values.map { list ->
            ShagunOccasion(
                occasion = list.first().occasion,
                date = list.first().date,
                received = list.filter { it.way == ShagunWay.RECEIVED }.sumOf { it.amount },
                gave = list.filter { it.way == ShagunWay.GAVE }.sumOf { it.amount },
                entries = list,
            )
        }

    /** What has passed between this household and [name] (or the tree's [personId]), newest first. */
    fun history(entries: List<ShagunEntry>, name: String, personId: Long?): List<ShagunEntry> {
        val k = key(name)
        if (personId == null && k.isEmpty()) return emptyList()
        return newestFirst(entries.filter { e ->
            (personId != null && e.personId == personId) || (k.isNotEmpty() && key(e.personName) == k)
        })
    }

    /** Names already in the register that start like [typed], for quick entry. */
    fun suggestNames(entries: List<ShagunEntry>, typed: String, limit: Int = 5): List<String> {
        val k = key(typed)
        if (k.isEmpty()) return emptyList()
        return newestFirst(entries).map { it.personName }.distinctBy { key(it) }
            .filter { key(it).startsWith(k) || key(it).split(" ").any { w -> w.startsWith(k) } }
            .filter { key(it) != k }
            .take(limit)
    }

    /** "₹1,23,500": rupees grouped the Indian way. */
    fun rupees(amount: Int): String {
        val digits = kotlin.math.abs(amount).toString()
        val grouped = if (digits.length <= 3) digits else {
            val head = digits.dropLast(3)
            head.reversed().chunked(2).joinToString(",").reversed() + "," + digits.takeLast(3)
        }
        return (if (amount < 0) "-₹" else "₹") + grouped
    }
}
