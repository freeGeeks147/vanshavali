package com.vanshavali.core

import com.vanshavali.core.SampleFamily.AJAY
import com.vanshavali.core.SampleFamily.AMIT
import com.vanshavali.core.SampleFamily.GEETA
import com.vanshavali.core.SampleFamily.HARIRAM
import com.vanshavali.core.SampleFamily.KAMLA
import com.vanshavali.core.SampleFamily.MAHESH
import com.vanshavali.core.SampleFamily.NEHA
import com.vanshavali.core.SampleFamily.POOJA
import com.vanshavali.core.SampleFamily.RAMPRASAD
import com.vanshavali.core.SampleFamily.REKHA
import com.vanshavali.core.SampleFamily.ROHIT
import com.vanshavali.core.SampleFamily.SUNITA
import com.vanshavali.core.SampleFamily.SURESH
import com.vanshavali.core.SampleFamily.VIKAS
import com.vanshavali.core.SampleFamily.VINOD
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.kinship.RelationshipFinder
import com.vanshavali.core.model.Person
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RelationshipTest {
    private val finder = RelationshipFinder(SampleFamily.graph())

    private fun hindi(from: Long, to: Long) = finder.find(from, to)!!.hindi!!.roman
    private fun code(from: Long, to: Long) = finder.find(from, to)!!.code

    @Test fun parentsAndGrandparents() {
        assertEquals("Pita", hindi(AMIT, SURESH))
        assertEquals("Dada", hindi(AMIT, RAMPRASAD))
        assertEquals("Dadi", hindi(AMIT, KAMLA))
        assertEquals("Nana", hindi(AMIT, HARIRAM))
        assertEquals("Pota", hindi(RAMPRASAD, ROHIT))
        assertEquals("Natin (Navasi)", hindi(RAMPRASAD, POOJA))
    }

    @Test fun unclesAndAuntsUseAge() {
        assertEquals("FB", code(AMIT, MAHESH))
        assertEquals("Chacha", hindi(AMIT, MAHESH))      // Mahesh is younger than Suresh
        assertEquals("Tau (Taya)", hindi(ROHIT, SURESH)) // Suresh is elder than Mahesh
        assertEquals("Chachi", hindi(AMIT, REKHA))
        assertEquals("Tai", hindi(ROHIT, SUNITA))
        assertEquals("Bua", hindi(AMIT, GEETA))
        assertEquals("Phupha", hindi(AMIT, VINOD))
        assertEquals("Mama", hindi(AMIT, AJAY))
    }

    @Test fun cousinsAndSiblings() {
        assertEquals("Chachera Bhai", hindi(AMIT, ROHIT))
        assertEquals("Phupheri Behen", hindi(AMIT, POOJA))
        assertEquals("Mamera Bhai", hindi(AMIT, VIKAS))
        assertEquals("Bada Bhai (Bhaiya)", hindi(NEHA, AMIT))
        assertEquals("Chhoti Behen", hindi(AMIT, NEHA))
    }

    @Test fun inLaws() {
        assertEquals("Devar", hindi(SUNITA, MAHESH))
        assertEquals("Jethani", hindi(REKHA, SUNITA))
        assertEquals("Saas", hindi(SUNITA, KAMLA))
        assertEquals("Bahu", hindi(KAMLA, SUNITA))
        assertEquals("Damad", hindi(KAMLA, VINOD))
        assertEquals("Nanad", hindi(SUNITA, GEETA))
        assertEquals("Sala", hindi(SURESH, AJAY))
        assertEquals("Samdhi", hindi(RAMPRASAD, HARIRAM).also { assertEquals("SWF", code(RAMPRASAD, HARIRAM)) })
    }

    @Test fun english() {
        assertEquals("paternal grandfather", finder.find(AMIT, RAMPRASAD)!!.english)
        assertEquals("first cousin", finder.find(AMIT, ROHIT)!!.english)
        assertEquals("aunt", finder.find(AMIT, REKHA)!!.english)
        assertEquals("nephew", finder.find(MAHESH, AMIT)!!.english)
        assertEquals("elder brother", finder.find(NEHA, AMIT)!!.english)
        // No common English word: falls back to the literal chain.
        val r = finder.find(VIKAS, POOJA)!!
        assertEquals(r.description, r.english)
    }

    @Test fun ageUnknownOffersBothTerms() {
        val g = FamilyGraph(
            listOf(
                Person(1, "Dada", gender = com.vanshavali.core.model.Gender.MALE),
                Person(2, "A", gender = com.vanshavali.core.model.Gender.MALE, fatherId = 1),
                Person(3, "B", gender = com.vanshavali.core.model.Gender.MALE, fatherId = 1),
                Person(4, "Child", fatherId = 2),
            ),
            emptyList(),
        )
        assertEquals("Chacha / Tau (Taya)", RelationshipFinder(g).find(4, 3)!!.hindi!!.roman)
    }

    @Test fun selfAndUnconnected() {
        assertEquals("", code(AMIT, AMIT))
        val g = FamilyGraph(listOf(Person(1, "A"), Person(2, "B")), emptyList())
        assertNull(RelationshipFinder(g).find(1, 2))
    }
}
