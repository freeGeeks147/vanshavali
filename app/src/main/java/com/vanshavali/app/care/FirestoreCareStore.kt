package com.vanshavali.app.care

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * A family's daily check-ins in the cloud (see firestore.rules):
 *
 *  families/{familyId}/care/{personId}   personId, name, elderUid, deadline (minutes after midnight),
 *                                        watchers [uid], startedBy, startedByName,
 *                                        lastOk, lastHelp (the server's time), createdAt
 *
 * Only the elder can say "I'm fine" or ask for help, and the time written is the server's, so a
 * phone with a wrong clock cannot make it look as if they checked in.
 */
class FirestoreCareStore(
    private val familyId: String,
    override val myUid: String,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : CareStore {

    private val care = db.collection("families").document(familyId).collection("care")

    override val all: Flow<List<Care>> = callbackFlow {
        val registration = care.addSnapshotListener { snapshot, error ->
            if (error != null) trySend(emptyList())
            else if (snapshot != null) trySend(snapshot.documents.mapNotNull { it.toCare() })
        }
        awaitClose { registration.remove() }
    }

    override suspend fun start(personId: Long, name: String, elderUid: String, deadline: Int, watchers: List<String>, startedByName: String) {
        care.document(personId.toString()).set(
            mapOf(
                "personId" to personId,
                "name" to name.take(200),
                "elderUid" to elderUid,
                "deadline" to deadline,
                "watchers" to watchers.distinct().take(MAX_WATCHERS),
                "startedBy" to myUid,
                "startedByName" to startedByName.take(100),
                "lastOk" to null,
                "lastHelp" to null,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        )
    }

    override suspend fun stop(personId: Long) {
        care.document(personId.toString()).delete()
    }

    override suspend fun watch(personId: Long, on: Boolean) {
        care.document(personId.toString()).update("watchers", if (on) FieldValue.arrayUnion(myUid) else FieldValue.arrayRemove(myUid))
    }

    override suspend fun setDeadline(personId: Long, minutes: Int) {
        care.document(personId.toString()).update("deadline", minutes)
    }

    override suspend fun checkIn(personId: Long, help: Boolean) {
        // Waited for, so the button on the reminder can be sure it reached the family.
        care.document(personId.toString()).update(if (help) "lastHelp" else "lastOk", FieldValue.serverTimestamp()).await()
    }

    companion object {
        const val MAX_WATCHERS = 50

        fun DocumentSnapshot.toCare(): Care? {
            val personId = getLong("personId") ?: return null
            fun time(field: String) = getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            return Care(
                personId = personId,
                name = getString("name").orEmpty(),
                elderUid = getString("elderUid") ?: return null,
                deadline = (getLong("deadline") ?: 660L).toInt(),
                watchers = (get("watchers") as? List<*>).orEmpty().filterIsInstance<String>(),
                startedBy = getString("startedBy").orEmpty(),
                startedByName = getString("startedByName").orEmpty(),
                lastOk = time("lastOk"),
                lastHelp = time("lastHelp"),
            )
        }
    }
}
