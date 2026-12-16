package com.vanshavali.core

import com.vanshavali.core.SampleFamily.AMIT
import com.vanshavali.core.SampleFamily.NEHA
import com.vanshavali.core.SampleFamily.POOJA
import com.vanshavali.core.SampleFamily.RAMPRASAD
import com.vanshavali.core.SampleFamily.ROHIT
import com.vanshavali.core.SampleFamily.SUNITA
import com.vanshavali.core.SampleFamily.VIKAS
import com.vanshavali.core.gotra.Finding
import com.vanshavali.core.gotra.GotraAdvisor
import com.vanshavali.core.gotra.GotraCustom
import com.vanshavali.core.gotra.GotraNames
import com.vanshavali.core.gotra.GotraProfile
import com.vanshavali.core.gotra.GotraRole
import com.vanshavali.core.gotra.Severity
import com.vanshavali.core.gotra.Side
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GotraTest {
    private val g = SampleFamily.graph()

    @Test fun inheritance() {
        assertEquals("Kashyap", GotraAdvisor.effectiveGotra(g, AMIT))
        assertEquals(RAMPRASAD, GotraAdvisor.gotraSource(g, AMIT)?.id)
        assertEquals("Vashishth", GotraAdvisor.effectiveGotra(g, SUNITA))
        assertEquals("Kashyap", GotraAdvisor.marriedGotra(g, SUNITA))
        assertNull(GotraAdvisor.marriedGotra(g, AMIT))
        assertEquals(
            GotraProfile(own = "Kashyap", mother = "Vashishth", fathersMother = "Bharadwaj", mothersMother = "Gautam"),
            GotraAdvisor.profile(g, AMIT),
        )
    }

    @Test fun spellingVariants() {
        assertTrue(GotraNames.same("Bharadwaj", "Bhardwaj"))
        assertTrue(GotraNames.same("Bharadwaj", "bharadvaja"))
        assertTrue(GotraNames.same("Kashyap", "कश्यप"))
        assertTrue(GotraNames.same("Kashyapa", "Kasyap"))
        assertTrue(GotraNames.same("Vashishtha", "Vasisht"))
        assertTrue(GotraNames.same("Gautam", "Gotam"))
        assertFalse(GotraNames.same("Garg", "Gargya"))
        assertFalse(GotraNames.same("Kashyap", "Kaushik"))
        assertFalse(GotraNames.same(null, null))
        assertFalse(GotraNames.same("", ""))
        assertEquals(listOf("Kashyap", "Katyayan"), GotraNames.suggest("ka").take(2))
    }

    @Test fun customsAreAppliedAsChosen() {
        val amit = GotraAdvisor.profile(g, AMIT)
        val bride = GotraProfile(own = "Bhardwaj", mother = "Garg", fathersMother = "Atri", mothersMother = "Kutsa")

        val same = GotraAdvisor.checkProfiles(amit, bride, GotraCustom.SAME_GOTRA)
        assertTrue(same.none { it.severity >= Severity.CAUTION })

        // Bride's gotra is Amit's dadi's gotra: avoided under the 3- and 4-gotra customs.
        val four = GotraAdvisor.checkProfiles(amit, bride, GotraCustom.FOUR_GOTRA)
        assertEquals(listOf(Finding.CrossGotra(Side.B, GotraRole.FATHERS_MOTHER, "Bhardwaj")), four.filterIsInstance<Finding.CrossGotra>())
    }

    @Test fun missingDataIsReported() {
        val findings = GotraAdvisor.checkProfiles(GotraProfile(own = "Garg"), GotraProfile(), GotraCustom.THREE_GOTRA)
        assertTrue(Finding.Missing(Side.B, GotraRole.OWN) in findings)
        assertTrue(Finding.Missing(Side.A, GotraRole.MOTHER) in findings)
        assertTrue(findings.none { it is Finding.SameGotra })
    }

    @Test fun cousinsAreFlagged() {
        val paternal = GotraAdvisor.check(g, AMIT, ROHIT, GotraCustom.SAME_GOTRA)
        assertTrue(paternal.findings.any { it is Finding.SameGotra })
        assertEquals(listOf(RAMPRASAD, SampleFamily.KAMLA), paternal.findings.filterIsInstance<Finding.Sapinda>().single().commonAncestorIds)

        // Different gotras, but still within sapinda limits (father's sister's daughter, mother's brother's son).
        assertEquals(Severity.CONFLICT, GotraAdvisor.check(g, AMIT, POOJA, GotraCustom.SAME_GOTRA).worst)
        assertNotNull(GotraAdvisor.sapinda(g, AMIT, VIKAS))
        assertNotNull(GotraAdvisor.sapinda(g, AMIT, NEHA))
        assertTrue(GotraAdvisor.sapinda(g, AMIT, RAMPRASAD)!!.lineal)
    }

    @Test fun unrelatedPeopleWithDifferentGotraAreFine() {
        val g2 = FamilyGraph(
            SampleFamily.persons + Person(100, "Kiran", "Joshi", Gender.FEMALE, 1980, gotra = "Atri"),
            SampleFamily.marriages,
        )
        val report = GotraAdvisor.check(g2, AMIT, 100, GotraCustom.SAME_GOTRA)
        assertEquals(Severity.OK, report.worst)
        assertTrue(Finding.NoIssues in report.findings)
    }

    /** Two people descended through fathers only from a common ancestor [generationsUp] steps above each. */
    private fun cousins(generationsUp: Int): Pair<FamilyGraph, Pair<Long, Long>> {
        val people = mutableListOf(Person(1, "Root", gender = Gender.MALE))
        var a = 1L
        var b = 1L
        var next = 2L
        repeat(generationsUp) {
            people += Person(next, "A$it", gender = Gender.MALE, fatherId = a); a = next++
            people += Person(next, "B$it", gender = Gender.MALE, fatherId = b); b = next++
        }
        return FamilyGraph(people, emptyList()) to (a to b)
    }

    @Test fun sapindaLimitThroughFather() {
        // Common ancestor 4 steps up = 5th generation counting self as 1st: inside the limit.
        val (g4, pair4) = cousins(4)
        assertNotNull(GotraAdvisor.sapinda(g4, pair4.first, pair4.second))
        // 5 steps up = 6th generation: outside, but still reported as a blood relation.
        val (g5, pair5) = cousins(5)
        assertNull(GotraAdvisor.sapinda(g5, pair5.first, pair5.second))
        val report = GotraAdvisor.check(g5, pair5.first, pair5.second, GotraCustom.SAME_GOTRA)
        assertTrue(report.findings.any { it is Finding.BloodRelated })
    }

    @Test fun sapindaLimitThroughMother() {
        // X's daughter M is A's mother; X's son S is B's father: X is A's 3rd generation -> within.
        val people = listOf(
            Person(1, "X", gender = Gender.MALE),
            Person(2, "M", gender = Gender.FEMALE, fatherId = 1),
            Person(3, "S", gender = Gender.MALE, fatherId = 1),
            Person(4, "A", motherId = 2),
            Person(5, "B", fatherId = 3),
            // One generation further through the mother: X is the 4th generation of D -> outside.
            Person(6, "M2", gender = Gender.FEMALE, fatherId = 3),
            Person(7, "C", gender = Gender.FEMALE, motherId = 6),
            Person(8, "D", motherId = 7),
        )
        val g = FamilyGraph(people, emptyList())
        assertNotNull(GotraAdvisor.sapinda(g, 4, 5))
        assertNull(GotraAdvisor.sapinda(g, 8, 4))
    }
}
