package com.vanshavali.app.cloud

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.vanshavali.app.data.FamilyStore
import com.vanshavali.core.edit.ChangeSet
import com.vanshavali.core.graph.FamilyGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn

/**
 * A family tree shared in the cloud: `families/{familyId}/persons` and `.../marriages`.
 *
 * Firestore keeps a copy on the phone, so the tree opens and can be edited without internet;
 * edits are sent when the phone is back online, and other members' edits arrive live.
 */
class FirestoreFamilyStore(
    familyId: String,
    private val uid: String,
    scope: CoroutineScope,
    private val onError: (Exception) -> Unit,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : FamilyStore {

    private val family = db.collection("families").document(familyId)
    private val persons = family.collection("persons")
    private val marriages = family.collection("marriages")

    private fun documents(name: String): Flow<List<DocumentSnapshot>> = callbackFlow {
        val registration = family.collection(name).addSnapshotListener { snapshot, error ->
            if (error != null) {
                onError(error)
                trySend(emptyList())
            } else if (snapshot != null) {
                trySend(snapshot.documents)
            }
        }
        awaitClose { registration.remove() }
    }

    override val graph: Flow<FamilyGraph> = combine(
        documents("persons").map { docs -> docs.mapNotNull { it.toPerson() } },
        documents("marriages").map { docs -> docs.mapNotNull { it.toMarriage() } },
    ) { p, m -> FamilyGraph(p, m) }
        .shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    override suspend fun snapshot(): FamilyGraph = graph.first()

    override suspend fun apply(changes: ChangeSet) {
        // A batch holds at most 500 writes; each chunk is saved all-or-nothing.
        for (chunk in changes.chunked(450)) {
            val batch = db.batch()
            chunk.deleteMarriageIds.forEach { batch.delete(marriages.document(it.toString())) }
            chunk.deletePersonIds.forEach { batch.delete(persons.document(it.toString())) }
            chunk.upsertPersons.forEach { batch.set(persons.document(it.id.toString()), it.toFirestore(uid)) }
            chunk.upsertMarriages.forEach { batch.set(marriages.document(it.id.toString()), it.toFirestore(uid)) }
            // Not awaited: offline, the commit only completes once back online, but the phone's
            // copy (and so the screen) is updated straight away.
            batch.commit().addOnFailureListener { onError(it) }
        }
    }
}
