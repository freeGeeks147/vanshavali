package com.vanshavali.app.data

import com.vanshavali.core.edit.Duplicates
import com.vanshavali.core.edit.EditResult
import com.vanshavali.core.edit.FamilyEditor
import com.vanshavali.core.graph.LinkProblem
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.io.FamilyBackup
import com.vanshavali.core.model.Person
import java.time.Instant

/** User actions on a family, whichever [FamilyStore] it lives in. The rules are in core's FamilyEditor. */
class FamilyRepository(private val store: FamilyStore) {

    private suspend fun editor() = FamilyEditor(store.snapshot())

    suspend fun addPerson(person: Person): Long {
        val done = editor().addPerson(person)
        store.apply(done.changes)
        return done.personId!!
    }

    suspend fun updatePerson(person: Person) = store.apply(editor().updatePerson(person))

    suspend fun deletePerson(id: Long) = store.apply(editor().deletePerson(id))

    suspend fun addRelative(ofId: Long, kind: RelationKind, draft: Person, placeholderFatherName: String): Long {
        val done = editor().addRelative(ofId, kind, draft, placeholderFatherName)
        store.apply(done.changes)
        return done.personId!!
    }

    /** Links two existing people. Returns why it was refused, or null on success. */
    suspend fun link(ofId: Long, kind: RelationKind, otherId: Long): LinkProblem? =
        when (val result = editor().link(ofId, kind, otherId)) {
            is EditResult.Refused -> result.problem
            is EditResult.Done -> { store.apply(result.changes); null }
        }

    suspend fun unlink(a: Long, b: Long) = store.apply(editor().unlink(a, b))

    suspend fun setWeddingDate(marriageId: Long, year: Int?, month: Int?, day: Int?) =
        store.apply(editor().setWeddingDate(marriageId, year, month, day))

    /** [dropId] was entered twice: it becomes [keepId] (and so do their parents, spouse, ...). */
    suspend fun merge(keepId: Long, dropId: Long) {
        val graph = store.snapshot()
        store.apply(FamilyEditor(graph).merge(Duplicates.plan(graph, keepId, dropId)))
    }

    suspend fun exportBackup(): FamilyBackup {
        val graph = store.snapshot()
        return FamilyBackup(exportedAt = Instant.now().toString(), persons = graph.people, marriages = graph.marriages)
    }

    suspend fun importBackup(backup: FamilyBackup, replaceExisting: Boolean) =
        store.apply(editor().importBackup(backup, replaceExisting))
}
