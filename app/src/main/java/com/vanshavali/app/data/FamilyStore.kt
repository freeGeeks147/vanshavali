package com.vanshavali.app.data

import com.vanshavali.core.edit.ChangeSet
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.applying
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Where a family tree lives: on this phone ([RoomFamilyStore]) or in a shared cloud family
 * (`FirestoreFamilyStore`). The screens don't know or care which.
 */
interface FamilyStore {
    /** Live view of the whole family; emits again after every change, local or remote. */
    val graph: Flow<FamilyGraph>

    /** The family as it is now. */
    suspend fun snapshot(): FamilyGraph

    /** Saves one user action. */
    suspend fun apply(changes: ChangeSet)
}

class RoomFamilyStore(private val dao: FamilyDao) : FamilyStore {

    override val graph: Flow<FamilyGraph> = combine(dao.observePersons(), dao.observeMarriages()) { persons, marriages ->
        FamilyGraph(persons.map { it.toModel() }, marriages.map { it.toModel() })
    }

    override suspend fun snapshot(): FamilyGraph =
        FamilyGraph(dao.allPersons().map { it.toModel() }, dao.allMarriages().map { it.toModel() })

    override suspend fun apply(changes: ChangeSet) {
        if (changes.isEmpty) return
        dao.apply(
            deletePersonIds = changes.deletePersonIds.toList(),
            deleteMarriageIds = changes.deleteMarriageIds.toList(),
            persons = changes.upsertPersons.map { it.toEntity() },
            marriages = changes.upsertMarriages.map { it.toEntity() },
        )
    }
}

/** A family held only in memory, such as the example family: changes last until the app closes. */
class MemoryFamilyStore(initial: FamilyGraph) : FamilyStore {
    private val state = kotlinx.coroutines.flow.MutableStateFlow(initial)
    override val graph: Flow<FamilyGraph> = state
    override suspend fun snapshot(): FamilyGraph = state.value
    override suspend fun apply(changes: ChangeSet) {
        state.value = state.value.applying(changes)
    }
}
