package com.vanshavali.app.shagun

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.vanshavali.core.shagun.ShagunEntry
import com.vanshavali.core.shagun.ShagunWay
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import java.time.LocalDate
import java.util.UUID

/** This household's shagun register. It is private: no relative can see it. */
interface ShagunStore {
    val entries: Flow<List<ShagunEntry>>
    suspend fun add(entry: ShagunEntry)
    suspend fun delete(id: String)

    /** A new id for an entry about to be added. */
    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(20)
}

class MemoryShagunStore(initial: List<ShagunEntry> = emptyList()) : ShagunStore {
    private val state = MutableStateFlow(initial)
    override val entries: Flow<List<ShagunEntry>> = state
    override suspend fun add(entry: ShagunEntry) {
        state.value = state.value.filterNot { it.id == entry.id } + entry.copy(createdAt = entry.createdAt.takeIf { it > 0 } ?: System.currentTimeMillis())
    }
    override suspend fun delete(id: String) {
        state.value = state.value.filterNot { it.id == id }
    }
}

/**
 * The register in the cloud, under the user's own account (see firestore.rules):
 *
 *  users/{uid}/shagun/{id}   way (RECEIVED | GAVE), personName, personId, amount, gift, occasion,
 *                            date (yyyy-mm-dd), createdAt
 */
class FirestoreShagunStore(uid: String, db: FirebaseFirestore = FirebaseFirestore.getInstance()) : ShagunStore {
    private val shagun = db.collection("users").document(uid).collection("shagun")

    override val entries: Flow<List<ShagunEntry>> = callbackFlow {
        val registration = shagun.orderBy("date", Query.Direction.DESCENDING).limit(LIMIT)
            .addSnapshotListener { snapshot, error ->
                if (error != null) trySend(emptyList())
                else if (snapshot != null) trySend(snapshot.documents.mapNotNull { it.toEntry() })
            }
        awaitClose { registration.remove() }
    }

    override suspend fun add(entry: ShagunEntry) {
        // Not awaited: without internet the entry shows at once and is sent later.
        shagun.document(entry.id).set(
            mapOf(
                "way" to entry.way.name,
                "personName" to entry.personName.take(100),
                "personId" to entry.personId,
                "amount" to entry.amount,
                "gift" to entry.gift.take(200),
                "occasion" to entry.occasion.take(100),
                "date" to entry.date.toString(),
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        )
    }

    override suspend fun delete(id: String) {
        shagun.document(id).delete()
    }

    private fun DocumentSnapshot.toEntry(): ShagunEntry? {
        val way = ShagunWay.entries.firstOrNull { it.name == getString("way") } ?: return null
        val date = runCatching { LocalDate.parse(getString("date")) }.getOrNull() ?: return null
        return ShagunEntry(
            id = id,
            way = way,
            personName = getString("personName").orEmpty(),
            amount = (getLong("amount") ?: 0L).toInt(),
            gift = getString("gift").orEmpty(),
            occasion = getString("occasion").orEmpty(),
            date = date,
            personId = getLong("personId"),
            createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: 0L,
        )
    }

    companion object {
        private const val LIMIT = 2000L
    }
}
