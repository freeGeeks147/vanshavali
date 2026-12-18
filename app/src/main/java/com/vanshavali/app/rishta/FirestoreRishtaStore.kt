package com.vanshavali.app.rishta

import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Matches in the cloud (see firestore.rules). Every member of the family sees who is looking;
 * suggestions are seen only by whoever wrote them and the profile's managers.
 *
 *  families/{fid}/rishta/{personId}                  managers [uid], education, work, city, height,
 *                                                    about, lookingFor, contactName, contactPhone,
 *                                                    hasPhoto, startedBy, startedByName, updatedAt
 *  families/{fid}/rishta/{personId}/photo/main       data: the JPEG (under 900 KB)
 *  families/{fid}/rishta/{personId}/suggestions/{id} authorUid, authorName, name, about, phone,
 *                                                    howKnown, status, createdAt
 */
class FirestoreRishtaStore(
    familyId: String,
    override val myUid: String,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : RishtaStore {

    private val rishta = db.collection("families").document(familyId).collection("rishta")

    override val profiles: Flow<List<RishtaProfile>> = callbackFlow {
        val registration = rishta.addSnapshotListener { snapshot, error ->
            if (error != null) trySend(emptyList())
            else if (snapshot != null) trySend(snapshot.documents.mapNotNull { it.toProfile() })
        }
        awaitClose { registration.remove() }
    }

    override fun suggestions(personId: Long, manager: Boolean): Flow<List<RishtaSuggestion>> = callbackFlow {
        val all = rishta.document(personId.toString()).collection("suggestions")
        // The rules let others list only their own suggestions, so ask only for those.
        val query = if (manager) all.orderBy("createdAt", Query.Direction.DESCENDING) else all.whereEqualTo("authorUid", myUid)
        val registration = query.addSnapshotListener { snapshot, _ ->
            trySend(snapshot?.documents.orEmpty().mapNotNull { it.toSuggestion() }.sortedByDescending { it.createdAt })
        }
        awaitClose { registration.remove() }
    }

    override suspend fun save(profile: RishtaProfile, photo: ByteArray?, removePhoto: Boolean) {
        val doc = rishta.document(profile.personId.toString())
        val existing = runCatching { doc.get().await() }.getOrNull()
        val hasPhoto = when {
            photo != null -> true
            removePhoto -> false
            else -> existing?.getBoolean("hasPhoto") == true
        }
        val fields = mapOf(
            "personId" to profile.personId,
            "education" to profile.education.take(200),
            "work" to profile.work.take(200),
            "city" to profile.city.take(100),
            "height" to profile.height.take(20),
            "about" to profile.about.take(1000),
            "lookingFor" to profile.lookingFor.take(1000),
            "contactName" to profile.contactName.take(100),
            "contactPhone" to profile.contactPhone.take(20),
            "hasPhoto" to hasPhoto,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        val batch = db.batch()
        if (existing?.exists() == true) {
            batch.update(doc, fields)
        } else {
            batch.set(doc, fields + mapOf("managers" to profile.managers.distinct(), "startedBy" to myUid, "startedByName" to profile.startedByName.take(100)))
        }
        val photoDoc = doc.collection("photo").document("main")
        if (photo != null) batch.set(photoDoc, mapOf("data" to Blob.fromBytes(photo), "authorUid" to myUid))
        else if (removePhoto) batch.delete(photoDoc)
        batch.commit()
    }

    override suspend fun stop(personId: Long) {
        val doc = rishta.document(personId.toString())
        runCatching {
            doc.collection("suggestions").get().await().documents.forEach { it.reference.delete() }
        }
        doc.collection("photo").document("main").delete()
        doc.delete()
    }

    override suspend fun suggest(personId: Long, suggestion: RishtaSuggestion) {
        rishta.document(personId.toString()).collection("suggestions").document().set(
            mapOf(
                "authorUid" to myUid,
                "authorName" to suggestion.authorName.take(100),
                "name" to suggestion.name.take(100),
                "about" to suggestion.about.take(1000),
                "phone" to suggestion.phone.take(20),
                "howKnown" to suggestion.howKnown.take(200),
                "status" to SuggestionStatus.NEW.name,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        )
    }

    override suspend fun setStatus(personId: Long, suggestionId: String, status: SuggestionStatus) {
        rishta.document(personId.toString()).collection("suggestions").document(suggestionId).update("status", status.name)
    }

    override suspend fun deleteSuggestion(personId: Long, suggestionId: String) {
        rishta.document(personId.toString()).collection("suggestions").document(suggestionId).delete()
    }

    override suspend fun photo(personId: Long): ByteArray? =
        rishta.document(personId.toString()).collection("photo").document("main").get().await().getBlob("data")?.toBytes()

    private fun DocumentSnapshot.toProfile(): RishtaProfile? {
        val personId = getLong("personId") ?: return null
        return RishtaProfile(
            personId = personId,
            managers = (get("managers") as? List<*>).orEmpty().filterIsInstance<String>(),
            education = getString("education").orEmpty(),
            work = getString("work").orEmpty(),
            city = getString("city").orEmpty(),
            height = getString("height").orEmpty(),
            about = getString("about").orEmpty(),
            lookingFor = getString("lookingFor").orEmpty(),
            contactName = getString("contactName").orEmpty(),
            contactPhone = getString("contactPhone").orEmpty(),
            hasPhoto = getBoolean("hasPhoto") == true,
            startedByName = getString("startedByName").orEmpty(),
        )
    }

    private fun DocumentSnapshot.toSuggestion(): RishtaSuggestion? {
        val author = getString("authorUid") ?: return null
        return RishtaSuggestion(
        id = id,
        authorUid = author,
        authorName = getString("authorName").orEmpty(),
        name = getString("name").orEmpty(),
        about = getString("about").orEmpty(),
        phone = getString("phone").orEmpty(),
        howKnown = getString("howKnown").orEmpty(),
        status = SuggestionStatus.entries.firstOrNull { it.name == getString("status") } ?: SuggestionStatus.NEW,
        createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: 0L,
        )
    }
}
