package com.vanshavali.core

import com.vanshavali.core.care.CheckIn
import com.vanshavali.core.care.CheckInState
import com.vanshavali.core.rishta.Rishta
import com.vanshavali.core.rishta.RishtaEligibility
import com.vanshavali.core.sample.ExampleFamilies as X
import com.vanshavali.core.shagun.Shagun
import com.vanshavali.core.shagun.ShagunEntry
import com.vanshavali.core.shagun.ShagunWay.GAVE
import com.vanshavali.core.shagun.ShagunWay.RECEIVED
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class DailyLifeTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `check-in states through the day`() {
        val eleven = 11 * 60
        // Nothing yet this morning.
        assertEquals(CheckInState.WAITING, CheckIn.state(at("2026-12-17T08:00"), null, eleven, at("2026-12-18T09:00"), zone))
        assertEquals(CheckInState.LATE, CheckIn.state(at("2026-12-17T08:00"), null, eleven, at("2026-12-18T11:00"), zone))
        assertEquals(CheckInState.LATE, CheckIn.state(null, null, eleven, at("2026-12-18T15:00"), zone))
        // Said fine this morning.
        assertEquals(CheckInState.FINE, CheckIn.state(at("2026-12-18T08:42"), null, eleven, at("2026-12-18T23:59"), zone))
        // Fine just before midnight yesterday does not count for today.
        assertEquals(CheckInState.WAITING, CheckIn.state(at("2026-12-17T23:59"), null, eleven, at("2026-12-18T00:30"), zone))
        // Asked for help: shown until they say they are fine, for a day at most.
        assertEquals(CheckInState.HELP, CheckIn.state(at("2026-12-18T08:00"), at("2026-12-18T10:12"), eleven, at("2026-12-18T10:30"), zone))
        assertEquals(CheckInState.FINE, CheckIn.state(at("2026-12-18T10:40"), at("2026-12-18T10:12"), eleven, at("2026-12-18T12:00"), zone))
        assertEquals(CheckInState.LATE, CheckIn.state(at("2026-12-17T08:00"), at("2026-12-17T09:00"), eleven, at("2026-12-18T12:00"), zone))
        assertEquals(9 * 60, CheckIn.reminderAt(eleven))
        assertEquals(7 * 60, CheckIn.reminderAt(9 * 60))
        assertEquals("09:30", CheckIn.clock(570))
    }

    private fun e(id: String, way: com.vanshavali.core.shagun.ShagunWay, name: String, amount: Int, occasion: String, date: String, personId: Long? = null) =
        ShagunEntry(id, way, name, amount, occasion = occasion, date = LocalDate.parse(date), personId = personId)

    @Test
    fun `shagun register groups by person and occasion`() {
        val entries = listOf(
            e("1", RECEIVED, "Sharma ji", 2100, "Riya's wedding", "2025-03-02"),
            e("2", RECEIVED, "Verma family", 1100, "Riya's wedding", "2025-03-02"),
            e("3", GAVE, "sharma JI", 1100, "Rohit's wedding", "2023-11-20"),
            e("4", GAVE, "Sharma", 501, "Griha pravesh", "2026-01-10"),
            e("5", RECEIVED, "Mahesh Sharma", 5100, "Riya's wedding", "2025-03-02", personId = 7),
            e("6", GAVE, "Mahesh chacha", 2100, "Rohit's wedding", "2023-11-20", personId = 7),
        )
        val people = Shagun.byPerson(entries)
        val sharma = people.single { it.name == "Sharma" }
        assertEquals(listOf("4", "1", "3"), sharma.entries.map { it.id })
        assertEquals(2100, sharma.received)
        assertEquals(1601, sharma.gave)
        // Picked from the tree: the same person even when typed differently.
        val mahesh = people.single { it.personId == 7L }
        assertEquals(5100, mahesh.received); assertEquals(2100, mahesh.gave)

        val riya = Shagun.byOccasion(entries).single { it.occasion == "Riya's wedding" }
        assertEquals(3, riya.entries.size); assertEquals(8300, riya.received)

        assertEquals(listOf("4", "1", "3"), Shagun.history(entries, "Sharma Ji", null).map { it.id })
        assertEquals(listOf("5", "6"), Shagun.history(entries, "", 7).map { it.id })
        assertEquals(listOf("Sharma"), Shagun.suggestNames(entries, "shar").filter { Shagun.key(it) == "sharma" })
        assertEquals("₹1,23,500", Shagun.rupees(123500))
        assertEquals("₹501", Shagun.rupees(501))
        assertEquals("₹10,00,000", Shagun.rupees(1000000))
    }

    @Test
    fun `who can look for a match, and the biodata family`() {
        val g = X.graph
        assertEquals(RishtaEligibility.OK, Rishta.eligibility(g, X.ROHIT, 2026))       // 26, unmarried
        assertEquals(RishtaEligibility.MARRIED, Rishta.eligibility(g, X.AMIT, 2026))
        assertEquals(RishtaEligibility.OK, Rishta.eligibility(g, X.KABIR, 2026))
        assertEquals(RishtaEligibility.TOO_YOUNG, Rishta.eligibility(g, X.KABIR, 2025))
        assertEquals(RishtaEligibility.OK, Rishta.eligibility(g, X.RIYA, 2026))        // woman, 21
        assertEquals(RishtaEligibility.TOO_YOUNG, Rishta.eligibility(g, X.ADITI, 2026)) // 16
        assertEquals(RishtaEligibility.NOT_LIVING, Rishta.eligibility(g, X.RAMESH, 2026))
        // Kamla's husband has passed away: she is not "married" to a living person.
        assertEquals(RishtaEligibility.OK, Rishta.eligibility(g, X.KAMLA, 2026))

        val f = Rishta.family(g, X.ROHIT)
        assertEquals("Mahesh", f.father?.givenName)
        assertEquals("Rekha", f.mother?.givenName)
        assertEquals("Ramesh", f.dada?.givenName)
        assertEquals("Kamla", f.dadi?.givenName)
        assertEquals("Shyam", f.nana?.givenName)
        assertEquals(listOf("Sneha"), f.sisters.map { it.person.givenName })
        assertEquals(listOf("Suresh"), f.chacha.map { it.givenName })
        assertEquals(listOf("Geeta"), f.bua.map { it.givenName })
        assertEquals(listOf("Alok"), f.mama.map { it.givenName })
        val amitSiblings = Rishta.family(g, X.NEHA).brothers
        assertEquals(listOf("Amit" to true), amitSiblings.map { it.person.givenName to it.married })
    }
}
