package com.vanshavali.core.graph

import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person

enum class RelationKind(val gender: Gender?) {
    FATHER(Gender.MALE), MOTHER(Gender.FEMALE), SPOUSE(null),
    SON(Gender.MALE), DAUGHTER(Gender.FEMALE), BROTHER(Gender.MALE), SISTER(Gender.FEMALE);

    val isChild get() = this == SON || this == DAUGHTER
    val isSibling get() = this == BROTHER || this == SISTER
}

enum class LinkProblem { SAME_PERSON, WOULD_CREATE_CYCLE, ALREADY_MARRIED, NEEDS_A_PARENT, NOT_FOUND }

/** Rules for adding a new relative to someone, or linking two existing people. */
object Relatives {

    /** Sensible defaults for a new relative of [ofId]; the user can change any of them. */
    fun prefill(graph: FamilyGraph, ofId: Long, kind: RelationKind): Person {
        val of = graph[ofId] ?: return Person(givenName = "")
        val gender = kind.gender ?: of.gender.opposite()
        return when (kind) {
            // The father carries the line's gotra and surname.
            RelationKind.FATHER -> Person(
                givenName = "", surname = of.surname, gender = gender,
                gotra = of.gotra, nativePlace = of.nativePlace, kuldevta = of.kuldevta,
            )
            RelationKind.MOTHER, RelationKind.SPOUSE -> Person(givenName = "", gender = gender)
            // Children of a man inherit gotra from him automatically, so gotra stays blank.
            RelationKind.SON, RelationKind.DAUGHTER -> {
                val father = if (of.gender == Gender.FEMALE) singleSpouse(graph, ofId) else of
                Person(
                    givenName = "", gender = gender,
                    surname = father?.surname ?: "",
                    nativePlace = father?.nativePlace, kuldevta = father?.kuldevta,
                )
            }
            RelationKind.BROTHER, RelationKind.SISTER -> Person(
                givenName = "", gender = gender,
                surname = graph.father(ofId)?.surname ?: of.surname,
                // Inherited automatically when a father is recorded; otherwise copy it.
                gotra = if (graph.father(ofId) == null) of.gotra else null,
                nativePlace = of.nativePlace, kuldevta = of.kuldevta,
            )
        }
    }

    private fun singleSpouse(graph: FamilyGraph, id: Long): Person? = graph.spouses(id).singleOrNull()

    /**
     * Returns [child] with its parent fields set for being a child of [parentId]. If the parent
     * has exactly one spouse and the child's other parent is unknown, the spouse is filled in.
     */
    fun withParent(graph: FamilyGraph, parentId: Long, child: Person): Person {
        val parent = graph[parentId] ?: return child
        val asFather = when (parent.gender) {
            Gender.MALE -> true
            Gender.FEMALE -> false
            Gender.UNKNOWN -> child.fatherId == null || child.fatherId == parentId
        }
        var updated = if (asFather) child.copy(fatherId = parentId) else child.copy(motherId = parentId)
        val spouse = singleSpouse(graph, parentId)
        if (spouse != null && spouse.id != updated.id) {
            if (asFather && updated.motherId == null && spouse.gender != Gender.MALE) updated = updated.copy(motherId = spouse.id)
            if (!asFather && updated.fatherId == null && spouse.gender != Gender.FEMALE) updated = updated.copy(fatherId = spouse.id)
        }
        return updated
    }

    /** Returns [sibling] with the same recorded parents as [ofId]. */
    fun withSameParents(graph: FamilyGraph, ofId: Long, sibling: Person): Person {
        val of = graph[ofId] ?: return sibling
        return sibling.copy(fatherId = of.fatherId ?: sibling.fatherId, motherId = of.motherId ?: sibling.motherId)
    }

    /** Why [otherId] cannot be linked to [ofId] as [kind], or null if the link is fine. */
    fun validateLink(graph: FamilyGraph, ofId: Long, kind: RelationKind, otherId: Long): LinkProblem? {
        if (ofId !in graph || otherId !in graph) return LinkProblem.NOT_FOUND
        if (ofId == otherId) return LinkProblem.SAME_PERSON
        return when (kind) {
            RelationKind.FATHER, RelationKind.MOTHER ->
                if (graph.wouldCreateCycle(childId = ofId, parentId = otherId)) LinkProblem.WOULD_CREATE_CYCLE else null
            RelationKind.SON, RelationKind.DAUGHTER ->
                if (graph.wouldCreateCycle(childId = otherId, parentId = ofId)) LinkProblem.WOULD_CREATE_CYCLE else null
            RelationKind.SPOUSE ->
                if (graph.isMarried(ofId, otherId)) LinkProblem.ALREADY_MARRIED else null
            RelationKind.BROTHER, RelationKind.SISTER -> {
                val parents = graph.parents(ofId)
                when {
                    parents.isEmpty() -> LinkProblem.NEEDS_A_PARENT
                    parents.any { graph.wouldCreateCycle(childId = otherId, parentId = it.id) } -> LinkProblem.WOULD_CREATE_CYCLE
                    else -> null
                }
            }
        }
    }
}
