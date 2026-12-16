package com.vanshavali.core.join

import com.vanshavali.core.edit.ChangeSet
import com.vanshavali.core.edit.Duplicates
import com.vanshavali.core.edit.EditResult
import com.vanshavali.core.edit.FamilyEditor
import com.vanshavali.core.edit.Ids
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.graph.Relatives
import com.vanshavali.core.graph.applying
import com.vanshavali.core.io.FamilyBackup
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person

/** What scanning a relative's QR code changes in the family joined, and who "me" is there. */
data class JoinPlan(val changes: ChangeSet, val meId: Long)

/**
 * Someone scans the QR code of [qrPersonId] in a shared family and says how that person is
 * related to them. Their own tree comes along (with new ids) and is joined at that point; people
 * entered on both sides (the same father, the same mother, ...) are merged into one.
 */
object JoinPlanner {

    /**
     * @param family the tree of the family being joined.
     * @param relation "the QR person is my [relation]"; null means "the QR person is me".
     * @param mine the scanner's own tree, or the same [family] when [sameFamily].
     * @param myId who the scanner is in [mine], if known.
     * @param newMe the scanner, when [myId] is unknown and [relation] is not null.
     */
    fun plan(
        family: FamilyGraph,
        qrPersonId: Long,
        relation: RelationKind?,
        mine: FamilyGraph,
        myId: Long?,
        newMe: Person?,
        sameFamily: Boolean = false,
        placeholderFatherName: String = "",
        newId: () -> Long = Ids::random,
    ): JoinPlan? {
        if (qrPersonId !in family) return null
        var changes = ChangeSet.EMPTY
        var graph = family
        var me: Long?

        fun step(c: ChangeSet) {
            changes = changes.then(c)
            graph = graph.applying(c)
        }
        fun editor() = FamilyEditor(graph, newId)

        if (sameFamily) {
            me = myId?.takeIf { it in family }
        } else {
            val (imported, ids) = editor().importWithIds(FamilyBackup(persons = mine.people, marriages = mine.marriages))
            step(imported)
            me = myId?.let { ids[it] }
        }
        if (me == null && relation != null) {
            val draft = newMe ?: return null
            val added = editor().addPerson(draft)
            step(added.changes)
            me = added.personId
        }
        val q = qrPersonId
        if (me == null || me == q) return JoinPlan(changes, q)

        // Merges [drop] into [keep] (and everyone who then must also be the same), and follows "me".
        fun merge(keep: Long, drop: Long) {
            val plan = Duplicates.plan(graph, keep, drop)
            step(editor().merge(plan))
            var x: Long = me!!
            while (x in plan) x = plan.getValue(x)
            me = x
        }
        fun apply(result: EditResult) {
            if (result is EditResult.Done) step(result.changes)
        }

        val meNow = me!!
        when (relation) {
            null -> merge(keep = q, drop = meNow)

            RelationKind.FATHER, RelationKind.MOTHER -> {
                val father = relation == RelationKind.FATHER
                val existing = if (father) graph.father(meNow) else graph.mother(meNow)
                val sameNamedChild = graph.children(q).firstOrNull { Duplicates.sameName(it, graph[meNow]!!) }
                when {
                    existing != null -> merge(keep = q, drop = existing.id)
                    sameNamedChild != null -> merge(keep = sameNamedChild.id, drop = meNow)
                    else -> {
                        apply(editor().link(meNow, relation, q))
                        // The QR person's spouse is my other parent: merge with the one I had.
                        val other = if (father) graph.mother(meNow) else graph.father(meNow)
                        val spouse = graph.spouses(q).singleOrNull()
                        if (other != null && spouse != null && other.id != spouse.id) merge(keep = spouse.id, drop = other.id)
                        else if (other == null && spouse != null) {
                            val p = graph[meNow]!!
                            step(ChangeSet(upsertPersons = listOf(if (father) p.copy(motherId = spouse.id) else p.copy(fatherId = spouse.id))))
                        }
                    }
                }
            }

            RelationKind.SPOUSE -> {
                val mySpouse = graph.spouses(meNow).singleOrNull()
                val theirs = graph.spouses(q).singleOrNull()
                when {
                    graph.isMarried(meNow, q) -> Unit
                    mySpouse != null -> merge(keep = q, drop = mySpouse.id)
                    theirs != null && Duplicates.sameName(theirs, graph[meNow]!!) -> merge(keep = theirs.id, drop = meNow)
                    else -> step(editor().marry(meNow, q))
                }
            }

            RelationKind.SON, RelationKind.DAUGHTER -> {
                val mePerson = graph[meNow]!!
                val asFather = when (mePerson.gender) {
                    Gender.MALE -> true
                    Gender.FEMALE -> false
                    Gender.UNKNOWN -> graph.father(q) == null
                }
                val theirParent = if (asFather) graph.father(q) else graph.mother(q)
                val mySameNamed = graph.children(meNow).firstOrNull { Duplicates.sameName(it, graph[q]!!) }
                when {
                    theirParent != null && theirParent.id != meNow -> merge(keep = theirParent.id, drop = meNow)
                    mySameNamed != null -> merge(keep = q, drop = mySameNamed.id)
                    else -> apply(editor().link(meNow, relation, q))
                }
            }

            RelationKind.BROTHER, RelationKind.SISTER -> {
                val mePerson = graph[meNow]!!
                val qPerson = graph[q]!!
                val qParents = graph.parents(q)
                val myParents = graph.parents(meNow)
                val meAmongTheirs = qParents.flatMap { graph.children(it.id) }
                    .firstOrNull { it.id != q && it.id != meNow && Duplicates.sameName(it, mePerson) }
                val qAmongMine = myParents.flatMap { graph.children(it.id) }
                    .firstOrNull { it.id != meNow && it.id != q && Duplicates.sameName(it, qPerson) }
                when {
                    meAmongTheirs != null -> merge(keep = meAmongTheirs.id, drop = meNow)
                    qAmongMine != null -> merge(keep = q, drop = qAmongMine.id)
                    qParents.isNotEmpty() && myParents.isNotEmpty() -> {
                        val f = graph.father(q)
                        val mf = graph.father(meNow)
                        if (f != null && mf != null) merge(keep = f.id, drop = mf.id)
                        val m = graph.mother(q)
                        val mm = graph.mother(me!!)
                        if (m != null && mm != null) merge(keep = m.id, drop = mm.id)
                        // Fill in a parent known only on one side.
                        val now = graph[me!!]!!
                        val filled = Relatives.withSameParents(graph, q, now)
                        if (filled != now) step(ChangeSet(upsertPersons = listOf(filled)))
                    }
                    qParents.isNotEmpty() -> step(ChangeSet(upsertPersons = listOf(Relatives.withSameParents(graph, q, mePerson))))
                    myParents.isNotEmpty() -> step(ChangeSet(upsertPersons = listOf(Relatives.withSameParents(graph, meNow, qPerson))))
                    else -> {
                        // Siblings are linked through a parent: add their father, name unknown.
                        val fatherId = FamilyEditor(graph, newId).addPerson(
                            Person(givenName = placeholderFatherName, surname = qPerson.surname, gender = Gender.MALE),
                        )
                        step(fatherId.changes)
                        val fid = fatherId.personId!!
                        step(ChangeSet(upsertPersons = listOf(qPerson.copy(fatherId = fid), mePerson.copy(fatherId = fid))))
                    }
                }
            }
        }
        return JoinPlan(changes, me!!)
    }
}
