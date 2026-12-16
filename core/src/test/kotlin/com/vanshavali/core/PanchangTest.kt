package com.vanshavali.core

import com.vanshavali.core.calendar.Astro
import com.vanshavali.core.calendar.EventKind
import com.vanshavali.core.calendar.FamilyCalendar
import com.vanshavali.core.calendar.Observance
import com.vanshavali.core.calendar.Panchang
import com.vanshavali.core.calendar.QuestionKind
import com.vanshavali.core.calendar.TreeQuestions
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.HinduDate
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Paksha
import com.vanshavali.core.model.Person
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PanchangTest {

    private fun assertNear(expected: String, actualJd: Double, minutes: Long) {
        val diff = Duration.between(Instant.parse(expected), Astro.instantOf(actualJd)).abs()
        assertTrue(diff.toMinutes() <= minutes, "expected $expected, got ${Astro.instantOf(actualJd)}")
    }

    @Test
    fun newAndFullMoonsMatchEclipses() {
        // Solar eclipses happen at new moon, lunar eclipses at full moon.
        val guess = { s: String -> Astro.julianDay(Instant.parse(s)) + 1.5 }
        assertNear("2024-04-08T18:21:00Z", Astro.elongationCrossing(guess("2024-04-08T00:00:00Z"), 0.0), 10)
        assertNear("2025-09-21T19:54:00Z", Astro.elongationCrossing(guess("2025-09-21T00:00:00Z"), 0.0), 10)
        assertNear("2025-09-07T18:09:00Z", Astro.elongationCrossing(guess("2025-09-07T00:00:00Z"), 180.0), 10)
        assertNear("2026-03-03T11:38:00Z", Astro.elongationCrossing(guess("2026-03-03T00:00:00Z"), 180.0), 10)
    }

    @Test
    fun sunriseInDelhi() {
        // About 07:14 IST in mid-January and 05:23 IST in mid-June.
        val jan = Astro.sunrise(LocalDate.of(2025, 1, 15), 28.6139, 77.2090)
        val jun = Astro.sunrise(LocalDate.of(2025, 6, 15), 28.6139, 77.2090)
        assertTrue(Duration.between(Instant.parse("2025-01-15T01:44:00Z"), jan).abs().toMinutes() <= 4, "$jan")
        assertTrue(Duration.between(Instant.parse("2025-06-14T23:53:00Z"), jun).abs().toMinutes() <= 4, "$jun")
    }

    @Test
    fun festivalsFallOnTheRightDay() {
        val p = Panchang(LocalDate.of(2025, 1, 1), 365)
        // Ram Navami: Chaitra Shukla Navami.
        assertEquals(LocalDate.of(2025, 4, 6), p.next(HinduDate(1, Paksha.SHUKLA, 9), LocalDate.of(2025, 1, 1)))
        // Holi (dhulandi) morning: Phalguna Purnima at sunrise.
        assertEquals(HinduDate(12, Paksha.SHUKLA, 15), p.day(LocalDate.of(2025, 3, 14))!!.hindu)
        // Raksha Bandhan: Shravana Purnima, 9 August 2025.
        assertEquals(HinduDate(5, Paksha.SHUKLA, 15), p.day(LocalDate.of(2025, 8, 9))!!.hindu)
    }

    @Test
    fun pitruPakshaDates() {
        assertEquals(LocalDate.of(2025, 9, 7)..LocalDate.of(2025, 9, 21), FamilyCalendar.pitruPakshaDates(2025))
        val y2024 = FamilyCalendar.pitruPakshaDates(2024)!!
        assertEquals(LocalDate.of(2024, 10, 2), y2024.endInclusive) // Mahalaya / Sarva Pitru Amavasya
    }

    @Test
    fun adhikMaasIsDetected() {
        // 2023 had an adhik Shravana (18 July – 16 August), 2026 an adhik Jyeshtha (17 May – 15 June).
        val a = Panchang.dateOf(LocalDate.of(2023, 7, 25))
        assertEquals(5, a.hindu.month); assertTrue(a.adhik)
        val b = Panchang.dateOf(LocalDate.of(2026, 6, 1))
        assertEquals(3, b.hindu.month); assertTrue(b.adhik)
        val c = Panchang.dateOf(LocalDate.of(2026, 6, 25))
        assertEquals(3, c.hindu.month); assertTrue(!c.adhik)
    }

    @Test
    fun hinduDateCodes() {
        val d = HinduDate(6, Paksha.KRISHNA, 9)
        assertEquals("6K9", d.encode())
        assertEquals(d, HinduDate.decode("6K9"))
        assertEquals(7, d.purnimantaMonth) // Ashwin in North India
        assertEquals(d, HinduDate.fromPurnimanta(7, Paksha.KRISHNA, 9))
        assertEquals(null, HinduDate.decode("13K9"))
    }

    @Test
    fun familyCalendarEvents() {
        val dada = Person(1, "Ramesh", isLiving = false, deathYear = 2010, deathMonth = 9, deathDay = 30)
        val dadi = Person(2, "Kamla", isLiving = false, deathTithi = HinduDate(6, Paksha.KRISHNA, 9))
        val papa = Person(3, "Suresh", fatherId = 1, motherId = 2, birthYear = 1960, birthMonth = 9, birthDay = 10)
        val mummy = Person(4, "Sunita", birthMonth = 2, birthDay = 29)
        val g = FamilyGraph(listOf(dada, dadi, papa, mummy), listOf(Marriage(10, 3, 4, 1985, 9, 12)))
        val events = FamilyCalendar.upcoming(g, LocalDate.of(2025, 9, 1), days = 30)

        val birthday = events.single { it.kind == EventKind.BIRTHDAY }
        assertEquals(LocalDate.of(2025, 9, 10), birthday.date); assertEquals(65, birthday.years)
        val wedding = events.single { it.kind == EventKind.WEDDING_ANNIVERSARY }
        assertEquals(LocalDate.of(2025, 9, 12), wedding.date); assertEquals(40, wedding.years)
        assertEquals(LocalDate.of(2025, 9, 30), events.single { it.kind == EventKind.DEATH_ANNIVERSARY }.date)

        // Dadi's Navami shraddh in Pitru Paksha 2025 (Matri Navami, 15 September).
        val shraddh = events.filter { it.kind == EventKind.PITRU_PAKSHA_SHRADDH }
        assertTrue(shraddh.any { it.date == LocalDate.of(2025, 9, 15) && 2L in it.personIds }, "$shraddh")
        // Dada's tithi is worked out from his date of passing.
        val dadaTithi = FamilyCalendar.deathTithi(dada)
        assertNotNull(dadaTithi); assertTrue(dadaTithi.second)
        assertTrue(shraddh.any { 1L in it.personIds })

        // 29 February birthdays are remembered on 28 February in other years.
        val feb = FamilyCalendar.upcoming(g, LocalDate.of(2025, 2, 20), days = 15)
        assertEquals(LocalDate.of(2025, 2, 28), feb.single { it.kind == EventKind.BIRTHDAY }.date)
    }

    @Test
    fun aparahnaReadingForShraddh() {
        val p = Panchang(LocalDate.of(2025, 9, 1), 30)
        assertEquals(HinduDate(6, Paksha.KRISHNA, 15), p.day(LocalDate.of(2025, 9, 21), Observance.APARAHNA)!!.hindu)
    }

    @Test
    fun treeQuestionsStartNearMe() {
        val me = Person(1, "Anshu", fatherId = 2)
        val father = Person(2, "Suresh")
        val stranger = Person(3, "Far away")
        val g = FamilyGraph(listOf(me, father, stranger), emptyList())
        val q = TreeQuestions.all(g, meId = 1)
        assertEquals(TreeQuestion(1, QuestionKind.MOTHER), q.first())
        assertTrue(q.indexOfFirst { it.personId == 3L } > q.indexOfFirst { it.personId == 2L })
        assertEquals(1, TreeQuestions.forToday(g, 1, daySeed = 20000).size)
    }
}

private typealias TreeQuestion = com.vanshavali.core.calendar.TreeQuestion
