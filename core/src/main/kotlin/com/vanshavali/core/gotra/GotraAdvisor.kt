package com.vanshavali.core.gotra

import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.kinship.Relationship
import com.vanshavali.core.kinship.RelationshipFinder
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person

/** Which of a person's gotras an entry in [GotraProfile] is. */
enum class GotraRole { OWN, MOTHER, FATHERS_MOTHER, MOTHERS_MOTHER }

/** The four gotras commonly considered in marriage matching. */
data class GotraProfile(
    val own: String? = null,
    val mother: String? = null,
    val fathersMother: String? = null,
    val mothersMother: String? = null,
) {
    operator fun get(role: GotraRole): String? = when (role) {
        GotraRole.OWN -> own
        GotraRole.MOTHER -> mother
        GotraRole.FATHERS_MOTHER -> fathersMother
        GotraRole.MOTHERS_MOTHER -> mothersMother
    }
}

/**
 * Community customs differ. The app never decides for the family; it shows what each custom says.
 */
enum class GotraCustom(val roles: List<GotraRole>) {
    /** Avoid marrying within one's own gotra (sagotra). */
    SAME_GOTRA(listOf(GotraRole.OWN)),
    /** Avoid own, mother's and father's mother's (dadi's) gotra. */
    THREE_GOTRA(listOf(GotraRole.OWN, GotraRole.MOTHER, GotraRole.FATHERS_MOTHER)),
    /** Avoid own, mother's, dadi's and nani's gotra. */
    FOUR_GOTRA(listOf(GotraRole.OWN, GotraRole.MOTHER, GotraRole.FATHERS_MOTHER, GotraRole.MOTHERS_MOTHER)),
}

enum class Severity { OK, INFO, CAUTION, CONFLICT }
enum class Side { A, B }

sealed interface Finding {
    val severity: Severity

    /** Both have the same own gotra. */
    data class SameGotra(val gotra: String) : Finding {
        override val severity = Severity.CONFLICT
    }

    /** [side]'s own gotra equals the other person's [role] gotra, which [custom] says to avoid. */
    data class CrossGotra(val side: Side, val role: GotraRole, val gotra: String) : Finding {
        override val severity = Severity.CAUTION
    }

    /** A gotra needed for the check is not recorded. */
    data class Missing(val side: Side, val role: GotraRole) : Finding {
        override val severity = Severity.INFO
    }

    /**
     * Within sapinda limits as defined in Hindu Marriage Act 1955 s.3(f) (simplified: 5 generations
     * when the line of ascent starts through the father, 3 when it starts through the mother).
     */
    data class Sapinda(val commonAncestorIds: List<Long>, val lineal: Boolean) : Finding {
        override val severity = Severity.CONFLICT
    }

    /** Related by blood, but outside sapinda limits. */
    data class BloodRelated(val relationship: Relationship) : Finding {
        override val severity = Severity.INFO
    }

    data object NoIssues : Finding {
        override val severity = Severity.OK
    }
}

data class MatchReport(
    val profileA: GotraProfile,
    val profileB: GotraProfile,
    val custom: GotraCustom,
    val findings: List<Finding>,
) {
    val worst: Severity get() = findings.maxOfOrNull { it.severity } ?: Severity.OK
}

object GotraAdvisor {

    /** Own gotra if recorded, otherwise the gotra of the nearest paternal ancestor who has one. */
    fun effectiveGotra(graph: FamilyGraph, id: Long): String? =
        gotraSource(graph, id)?.gotra?.trim()

    /** The person whose recorded gotra [id] inherits (may be [id] itself). */
    fun gotraSource(graph: FamilyGraph, id: Long): Person? =
        graph.paternalLine(id).firstOrNull { !it.gotra.isNullOrBlank() }

    /** For a married woman: her husband's gotra (traditionally adopted after marriage). */
    fun marriedGotra(graph: FamilyGraph, id: Long): String? {
        val person = graph[id] ?: return null
        if (person.gender != Gender.FEMALE) return null
        val husband = graph.spouses(id).firstOrNull { it.gender == Gender.MALE } ?: return null
        return effectiveGotra(graph, husband.id)
    }

    fun profile(graph: FamilyGraph, id: Long): GotraProfile {
        val father = graph.father(id)
        val mother = graph.mother(id)
        return GotraProfile(
            own = effectiveGotra(graph, id),
            mother = mother?.let { effectiveGotra(graph, it.id) },
            fathersMother = father?.let { graph.mother(it.id) }?.let { effectiveGotra(graph, it.id) },
            mothersMother = mother?.let { graph.mother(it.id) }?.let { effectiveGotra(graph, it.id) },
        )
    }

    /** Gotra-only check, usable for a prospective match who is not in the family tree. */
    fun checkProfiles(a: GotraProfile, b: GotraProfile, custom: GotraCustom): List<Finding> {
        val findings = mutableListOf<Finding>()
        for ((side, profile) in listOf(Side.A to a, Side.B to b)) {
            for (role in custom.roles) if (profile[role].isNullOrBlank()) findings += Finding.Missing(side, role)
        }
        if (GotraNames.same(a.own, b.own)) {
            findings += Finding.SameGotra(a.own!!)
        }
        val crossRoles = custom.roles - GotraRole.OWN
        for (role in crossRoles) {
            if (GotraNames.same(b.own, a[role])) findings += Finding.CrossGotra(Side.B, role, b.own!!)
            if (GotraNames.same(a.own, b[role])) findings += Finding.CrossGotra(Side.A, role, a.own!!)
        }
        return findings
    }

    fun check(graph: FamilyGraph, aId: Long, bId: Long, custom: GotraCustom): MatchReport {
        val pa = profile(graph, aId)
        val pb = profile(graph, bId)
        val findings = checkProfiles(pa, pb, custom).toMutableList()

        val sapinda = sapinda(graph, aId, bId)
        if (sapinda != null) {
            findings += sapinda
        } else {
            val rel = RelationshipFinder(graph).find(aId, bId)
            if (rel != null && rel.hops.isNotEmpty() && rel.isBloodRelation) findings += Finding.BloodRelated(rel)
        }
        if (findings.none { it.severity >= Severity.CAUTION }) findings += Finding.NoIssues
        return MatchReport(pa, pb, custom, findings.sortedByDescending { it.severity })
    }

    /**
     * Ancestors within sapinda limits of [id], with [id] itself counted as generation 1.
     * Simplification of HMA s.3(f): up to the 5th generation when the line of ascent starts through
     * the father, up to the 3rd when it starts through the mother.
     */
    fun sapindaAncestors(graph: FamilyGraph, id: Long): Set<Long> {
        val result = mutableSetOf<Long>()
        fun climb(startId: Long?, maxGeneration: Int) {
            if (startId == null) return
            var frontier = listOf(startId)
            var generation = 2
            val seen = mutableSetOf(id)
            while (frontier.isNotEmpty() && generation <= maxGeneration) {
                val next = mutableListOf<Long>()
                for (p in frontier) {
                    if (!seen.add(p)) continue
                    result += p
                    graph.parents(p).forEach { next += it.id }
                }
                frontier = next
                generation++
            }
        }
        climb(graph.father(id)?.id, maxGeneration = 5)
        climb(graph.mother(id)?.id, maxGeneration = 3)
        return result
    }

    fun sapinda(graph: FamilyGraph, aId: Long, bId: Long): Finding.Sapinda? {
        if (aId == bId) return null
        val sa = sapindaAncestors(graph, aId)
        val sb = sapindaAncestors(graph, bId)
        if (bId in sa || aId in sb) return Finding.Sapinda(emptyList(), lineal = true)
        val common = sa intersect sb
        if (common.isEmpty()) return null
        // Report only the nearest common ancestors (drop those who are ancestors of another common one).
        val nearest = common.filter { c -> common.none { other -> other != c && c in graph.ancestors(other) } }
        return Finding.Sapinda(nearest.sorted(), lineal = false)
    }
}
