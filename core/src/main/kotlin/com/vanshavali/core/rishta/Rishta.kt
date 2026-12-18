package com.vanshavali.core.rishta

import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person

/** Whether someone can be shown as looking for a match. */
enum class RishtaEligibility { OK, NOT_FOUND, NOT_LIVING, NEEDS_BIRTH_YEAR, TOO_YOUNG, MARRIED }

/** A brother or sister in a biodata, and whether they are married. */
data class Sibling(val person: Person, val married: Boolean)

/** The family section of a marriage biodata, filled from the tree. */
data class BiodataFamily(
    val father: Person?,
    val mother: Person?,
    val dada: Person?,
    val dadi: Person?,
    val nana: Person?,
    val nani: Person?,
    val brothers: List<Sibling>,
    val sisters: List<Sibling>,
    /** Father's brothers and sisters, mother's brothers and sisters. */
    val chacha: List<Person>,
    val bua: List<Person>,
    val mama: List<Person>,
    val mausi: List<Person>,
)

object Rishta {
    /** The legal ages for marriage in India. */
    const val MIN_AGE_WOMAN = 18
    const val MIN_AGE_MAN = 21

    fun age(person: Person, year: Int): Int? = person.birthYear?.let { year - it }

    fun eligibility(graph: FamilyGraph, personId: Long, year: Int): RishtaEligibility {
        val p = graph[personId] ?: return RishtaEligibility.NOT_FOUND
        if (!p.isLiving) return RishtaEligibility.NOT_LIVING
        val age = age(p, year) ?: return RishtaEligibility.NEEDS_BIRTH_YEAR
        val min = if (p.gender == Gender.FEMALE) MIN_AGE_WOMAN else MIN_AGE_MAN
        if (age < min) return RishtaEligibility.TOO_YOUNG
        if (graph.spouses(personId).any { it.isLiving }) return RishtaEligibility.MARRIED
        return RishtaEligibility.OK
    }

    fun family(graph: FamilyGraph, personId: Long): BiodataFamily {
        val father = graph.father(personId)
        val mother = graph.mother(personId)
        fun sib(p: Person) = Sibling(p, graph.spouses(p.id).isNotEmpty())
        val siblings = graph.siblings(personId).sortedBy { it.birthYear ?: Int.MAX_VALUE }
        val fatherSiblings = father?.let { graph.siblings(it.id) }.orEmpty().sortedBy { it.birthYear ?: Int.MAX_VALUE }
        val motherSiblings = mother?.let { graph.siblings(it.id) }.orEmpty().sortedBy { it.birthYear ?: Int.MAX_VALUE }
        return BiodataFamily(
            father = father,
            mother = mother,
            dada = father?.let { graph.father(it.id) },
            dadi = father?.let { graph.mother(it.id) },
            nana = mother?.let { graph.father(it.id) },
            nani = mother?.let { graph.mother(it.id) },
            brothers = siblings.filter { it.gender == Gender.MALE }.map(::sib),
            sisters = siblings.filter { it.gender == Gender.FEMALE }.map(::sib),
            chacha = fatherSiblings.filter { it.gender == Gender.MALE },
            bua = fatherSiblings.filter { it.gender == Gender.FEMALE },
            mama = motherSiblings.filter { it.gender == Gender.MALE },
            mausi = motherSiblings.filter { it.gender == Gender.FEMALE },
        )
    }
}
