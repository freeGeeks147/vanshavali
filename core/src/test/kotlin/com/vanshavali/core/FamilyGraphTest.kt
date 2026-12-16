package com.vanshavali.core

import com.vanshavali.core.SampleFamily.AMIT
import com.vanshavali.core.SampleFamily.GEETA
import com.vanshavali.core.SampleFamily.HARIRAM
import com.vanshavali.core.SampleFamily.KAMLA
import com.vanshavali.core.SampleFamily.MAHESH
import com.vanshavali.core.SampleFamily.NEHA
import com.vanshavali.core.SampleFamily.RAMPRASAD
import com.vanshavali.core.SampleFamily.SURESH
import com.vanshavali.core.SampleFamily.VINOD
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Marriage
import com.vanshavali.core.model.Person
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FamilyGraphTest {
    private val g = SampleFamily.graph()

    @Test fun basicQueries() {
        assertEquals(listOf(SURESH, MAHESH, GEETA), g.children(RAMPRASAD).map { it.id })
        assertEquals(listOf(NEHA), g.siblings(AMIT).map { it.id })
        assertEquals(listOf(VINOD), g.spouses(GEETA).map { it.id })
        assertEquals(setOf(SURESH, SampleFamily.SUNITA, RAMPRASAD, KAMLA, HARIRAM, SampleFamily.SAVITRI), g.ancestors(AMIT))
        assertEquals(RAMPRASAD, g.patrilinealRoot(AMIT)?.id)
        assertEquals(listOf(AMIT, SURESH, RAMPRASAD), g.paternalLine(AMIT).map { it.id })
        assertEquals(3, g.generationCount())
        assertTrue(g.isMarried(GEETA, VINOD))
    }

    @Test fun cycleDetection() {
        assertTrue(g.wouldCreateCycle(childId = RAMPRASAD, parentId = AMIT))
        assertFalse(g.wouldCreateCycle(childId = AMIT, parentId = VINOD))
    }

    @Test fun corruptDataDoesNotHang() {
        // A is B's father and B is A's father, plus a dangling id and a self-marriage.
        val bad = FamilyGraph(
            listOf(Person(1, "A", fatherId = 2), Person(2, "B", fatherId = 1, motherId = 99)),
            listOf(Marriage(1, 1, 1)),
        )
        assertEquals(setOf(2L), bad.ancestors(1))
        assertEquals(2, bad.paternalLine(1).size)
        assertTrue(bad.generationCount() >= 1)
        assertTrue(bad.marriages.isEmpty())
        assertTrue(bad.mother(2) == null)
    }

    @Test fun search() {
        assertEquals(listOf(AMIT), g.search("ami").map { it.id })
        assertEquals(listOf(RAMPRASAD), g.search("sikar").map { it.id })
        assertEquals(g.size, g.search("").size)
    }
}
