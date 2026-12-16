package com.vanshavali.app.cloud

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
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
    private val familyId: String,
    private val uid: String,
    scope: CoroutineScope,
    private val onError: (Exception) -> Unit,
    /** The signed-in user's own number: no invite is made for it. */
    private val myPhone: String? = null,
    private val familyName: () -> String? = { null },
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : FamilyStore {

    /** The latest tree seen, to know whose phone number an edit changes or removes. */
    @Volatile private var latest: FamilyGraph = FamilyGraph.EMPTY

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
    ) { p, m -> FamilyGraph(p, m).also { latest = it } }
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
            // Whoever has a mobile number is invited: when they sign in with it, they join this
            // family automatically, already linked to their own place in the tree.
            for (p in chunk.upsertPersons) {
                val phone = p.phone ?: continue
                if (p.isLiving && phone != myPhone) batch.set(phoneInvite(phone), phoneInviteData(phone, p.id, p.displayName))
            }
            // Not awaited: offline, the commit only completes once back online, but the phone's
            // copy (and so the screen) is updated straight away.
            batch.commit().addOnFailureListener { onError(it) }
        }
        // Withdraw invites for numbers that were removed or changed. Done separately from the
        // batch because deleting an invite that doesn't exist is refused by the rules.
        val before = latest
        val stale = changes.deletePersonIds.mapNotNull { before[it]?.phone } +
            changes.upsertPersons.mapNotNull { p -> before[p.id]?.phone?.takeIf { old -> old != p.phone } }
        stale.distinct().forEach { phone -> phoneInvite(phone).delete() }
    }

    private fun phoneInvite(phone: String) = db.collection("phoneInvites").document("${phone}_$familyId")

    private fun phoneInviteData(phone: String, personId: Long, personName: String) = mapOf(
        "phone" to phone,
        "familyId" to familyId,
        "familyName" to (familyName() ?: ""),
        "personId" to personId,
        "personName" to personName,
        "role" to "editor",
        "invitedBy" to uid,
        "createdAt" to FieldValue.serverTimestamp(),
    )
}
