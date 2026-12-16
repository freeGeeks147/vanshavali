package com.vanshavali.core.calendar

import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.HinduDate
import com.vanshavali.core.model.Paksha
import com.vanshavali.core.model.Person
import java.time.LocalDate
import java.time.MonthDay

enum class EventKind {
    BIRTHDAY,
    WEDDING_ANNIVERSARY,
    /** Yearly remembrance on the English date of passing. */
    DEATH_ANNIVERSARY,
    /** Yearly punyatithi / barsi on the Hindu date (tithi) of passing. */
    PUNYATITHI,
    /** The ancestor's shraddh day within Pitru Paksha. */
    PITRU_PAKSHA_SHRADDH,
}

/**
 * Something to remember on [date]. [personIds] are the person (or the couple, for an anniversary).
 * [years]: age turned, years married, or years since passing, when the year is known.
 * [tithi] is the Hindu date the event follows, and [tithiEstimated] is true when it was worked out
 * from the English date of passing rather than recorded by the family.
 */
data class FamilyEvent(
    val date: LocalDate,
    val kind: EventKind,
    val personIds: List<Long>,
    val years: Int? = null,
    val tithi: HinduDate? = null,
    val tithiEstimated: Boolean = false,
)

object FamilyCalendar {

    /** True when the tithi of passing is recorded or can be worked out. */
    fun deathTithiKnown(person: Person): Boolean =
        person.deathTithi != null || (person.deathYear != null && person.deathMonth != null && person.deathDay != null)

    /** The Hindu date of passing: as recorded, or worked out from the full English date. */
    fun deathTithi(person: Person): Pair<HinduDate, Boolean>? {
        person.deathTithi?.let { return it to false }
        val y = person.deathYear ?: return null
        val m = person.deathMonth ?: return null
        val d = person.deathDay ?: return null
        val date = runCatching { LocalDate.of(y, m, d) }.getOrNull() ?: return null
        return Panchang.dateOf(date, Observance.SUNRISE).hindu to true
    }

    /**
     * Events from [from] for [days] days, in date order. [panchang] must cover that range;
     * pass one to share it between calls.
     */
    fun upcoming(
        graph: FamilyGraph,
        from: LocalDate,
        days: Int = 30,
        panchang: Panchang = Panchang(from, days),
    ): List<FamilyEvent> {
        val until = from.plusDays(days - 1L)
        val events = ArrayList<FamilyEvent>()

        fun yearlyDates(month: Int?, day: Int?): List<LocalDate> {
            if (month == null || day == null) return emptyList()
            val md = runCatching { MonthDay.of(month, day) }.getOrNull() ?: return emptyList()
            return (from.year..until.year).map { year ->
                // 29 February is remembered on 28 February in other years.
                if (md.isValidYear(year)) md.atYear(year) else LocalDate.of(year, 2, 28)
            }.filter { !it.isBefore(from) && !it.isAfter(until) }
        }

        for (p in graph.people) {
            if (p.isLiving) {
                yearlyDates(p.birthMonth, p.birthDay).forEach { date ->
                    events += FamilyEvent(date, EventKind.BIRTHDAY, listOf(p.id), years = p.birthYear?.let { date.year - it }?.takeIf { it > 0 })
                }
            } else {
                yearlyDates(p.deathMonth, p.deathDay).forEach { date ->
                    events += FamilyEvent(date, EventKind.DEATH_ANNIVERSARY, listOf(p.id), years = p.deathYear?.let { date.year - it }?.takeIf { it > 0 })
                }
                val (tithi, estimated) = deathTithi(p) ?: continue
                panchang.occurrences(tithi, Observance.APARAHNA)
                    .filter { !it.isBefore(from) && !it.isAfter(until) }
                    .forEach { date ->
                        events += FamilyEvent(date, EventKind.PUNYATITHI, listOf(p.id), tithi = tithi, tithiEstimated = estimated)
                    }
            }
        }

        for (m in graph.marriages) {
            val a = graph[m.partner1Id] ?: continue
            val b = graph[m.partner2Id] ?: continue
            if (!a.isLiving || !b.isLiving) continue
            yearlyDates(m.marriageMonth, m.marriageDay).forEach { date ->
                events += FamilyEvent(date, EventKind.WEDDING_ANNIVERSARY, listOf(a.id, b.id), years = m.marriageYear?.let { date.year - it }?.takeIf { it > 0 })
            }
        }

        events += pitruPaksha(graph, panchang, from, until)
        return events.sortedWith(compareBy({ it.date }, { it.kind.ordinal }))
    }

    /**
     * Shraddh days in Pitru Paksha for everyone who has passed away: on the tithi of their passing
     * (either paksha), Purnima on the full-moon day before the fortnight, and those whose tithi is
     * not known on Sarva Pitru Amavasya.
     */
    fun pitruPaksha(graph: FamilyGraph, panchang: Panchang, from: LocalDate, until: LocalDate): List<FamilyEvent> {
        val month = Panchang.PITRU_PAKSHA_MONTH
        val byDay = LinkedHashMap<HinduDate, MutableList<Long>>()
        for (p in graph.people.filter { !it.isLiving }) {
            val tithi = deathTithi(p)?.first
            val day = when {
                tithi == null -> HinduDate(month, Paksha.KRISHNA, 15)
                tithi.paksha == Paksha.SHUKLA && tithi.tithi == 15 -> HinduDate(month, Paksha.SHUKLA, 15)
                else -> HinduDate(month, Paksha.KRISHNA, tithi.tithi)
            }
            byDay.getOrPut(day) { mutableListOf() } += p.id
        }
        return byDay.flatMap { (day, ids) ->
            panchang.occurrences(day, Observance.APARAHNA)
                .filter { !it.isBefore(from) && !it.isAfter(until) }
                .map { FamilyEvent(it, EventKind.PITRU_PAKSHA_SHRADDH, ids, tithi = day) }
        }
    }

    /** The dates of Pitru Paksha (Purnima shraddh to Sarva Pitru Amavasya) starting in [year]. */
    fun pitruPakshaDates(year: Int): ClosedRange<LocalDate>? {
        val from = LocalDate.of(year, 8, 1)
        val panchang = Panchang(from, 75)
        val start = panchang.next(HinduDate(Panchang.PITRU_PAKSHA_MONTH, Paksha.SHUKLA, 15), from, Observance.APARAHNA) ?: return null
        val end = panchang.next(HinduDate(Panchang.PITRU_PAKSHA_MONTH, Paksha.KRISHNA, 15), start, Observance.APARAHNA) ?: return null
        return start..end
    }
}
