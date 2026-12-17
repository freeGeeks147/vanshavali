package com.vanshavali.app.feed

import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.vanshavali.core.graph.RelationKind
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * A family's news in the cloud. Only members can read or write it (see firestore.rules):
 *
 *  families/{familyId}/feed/{postId}                  kind, authorUid, authorName, text, personIds,
 *                                                     relation, years, createdAt, reactions {uid: emoji},
 *                                                     commentCount, hasPhoto
 *  families/{familyId}/feed/{postId}/comments/{id}    authorUid, authorName, text, createdAt
 *  families/{familyId}/feed/{postId}/photo/main       data: the JPEG (kept small, under 900 KB)
 *
 * Photos are kept in the database itself, so no paid storage plan is needed.
 */
class FirestoreFeedStore(
    familyId: String,
    override val myUid: String,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : FeedStore {

    private val feed = db.collection("families").document(familyId).collection("feed")

    override val posts: Flow<List<Post>> = callbackFlow {
        val registration = feed.orderBy("createdAt", Query.Direction.DESCENDING).limit(LIMIT)
            .addSnapshotListener { snapshot, error ->
                if (error != null) trySend(emptyList())
                else if (snapshot != null) trySend(snapshot.documents.mapNotNull { it.toPost() })
            }
        awaitClose { registration.remove() }
    }

    override fun comments(postId: String): Flow<List<Comment>> = callbackFlow {
        val registration = feed.document(postId).collection("comments").orderBy("createdAt").limit(LIMIT)
            .addSnapshotListener { snapshot, _ ->
                trySend(snapshot?.documents.orEmpty().mapNotNull { it.toComment() })
            }
        awaitClose { registration.remove() }
    }

    override suspend fun post(kind: PostKind, authorName: String, text: String, personIds: List<Long>, relation: RelationKind?, photo: ByteArray?) {
        val doc = feed.document()
        val batch = db.batch().set(
            doc,
            mapOf(
                "kind" to kind.name,
                "authorUid" to myUid,
                "authorName" to authorName.take(100),
                "text" to text.take(MAX_TEXT),
                "personIds" to personIds,
                "relation" to relation?.name,
                "years" to null,
                "createdAt" to FieldValue.serverTimestamp(),
                "reactions" to emptyMap<String, String>(),
                "commentCount" to 0,
                "hasPhoto" to (photo != null),
            ),
        )
        if (photo != null) batch.set(doc.collection("photo").document("main"), mapOf("data" to Blob.fromBytes(photo), "authorUid" to myUid))
        // Not awaited: without internet the post shows straight away and is sent later.
        batch.commit()
    }

    override suspend fun dayPost(id: String, kind: PostKind, personIds: List<Long>, years: Int?) {
        val doc = feed.document(id)
        // Already made by another relative's phone today?
        if (runCatching { doc.get(Source.SERVER).await().exists() }.getOrDefault(true)) return
        runCatching {
            doc.set(
                mapOf(
                    "kind" to kind.name,
                    "authorUid" to myUid,
                    "authorName" to "",
                    "text" to "",
                    "personIds" to personIds,
                    "relation" to null,
                    "years" to years,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "reactions" to emptyMap<String, String>(),
                    "commentCount" to 0,
                    "hasPhoto" to false,
                ),
            ).await()
        }
    }

    override suspend fun react(postId: String, emoji: String?) {
        feed.document(postId).update(FieldPath.of("reactions", myUid), emoji ?: FieldValue.delete())
    }

    override suspend fun comment(postId: String, authorName: String, text: String) {
        val post = feed.document(postId)
        db.batch()
            .set(
                post.collection("comments").document(),
                mapOf("authorUid" to myUid, "authorName" to authorName.take(100), "text" to text.take(MAX_COMMENT), "createdAt" to FieldValue.serverTimestamp()),
            )
            .update(post, "commentCount", FieldValue.increment(1))
            .commit()
    }

    override suspend fun deletePost(postId: String) {
        val post = feed.document(postId)
        runCatching { post.collection("photo").document("main").delete() }
        post.delete()
    }

    override suspend fun deleteComment(postId: String, commentId: String) {
        val post = feed.document(postId)
        db.batch()
            .delete(post.collection("comments").document(commentId))
            .update(post, "commentCount", FieldValue.increment(-1))
            .commit()
    }

    override suspend fun photo(postId: String): ByteArray? =
        feed.document(postId).collection("photo").document("main").get().await().getBlob("data")?.toBytes()

    private fun DocumentSnapshot.toPost(): Post? {
        val kind = PostKind.entries.firstOrNull { it.name == getString("kind") } ?: return null
        val created = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        @Suppress("UNCHECKED_CAST")
        val reactions = (get("reactions") as? Map<String, Any?>).orEmpty().mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
        return Post(
            id = id,
            kind = kind,
            authorUid = getString("authorUid").orEmpty(),
            authorName = getString("authorName").orEmpty(),
            text = getString("text").orEmpty(),
            personIds = (get("personIds") as? List<*>).orEmpty().mapNotNull { (it as? Number)?.toLong() },
            relation = RelationKind.entries.firstOrNull { it.name == getString("relation") },
            years = getLong("years")?.toInt(),
            createdAt = created,
            reactions = reactions,
            commentCount = (getLong("commentCount") ?: 0L).toInt().coerceAtLeast(0),
            hasPhoto = getBoolean("hasPhoto") == true,
        )
    }

    private fun DocumentSnapshot.toComment(): Comment? {
        val created = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        return Comment(id, getString("authorUid").orEmpty(), getString("authorName").orEmpty(), getString("text").orEmpty(), created)
    }

    companion object {
        private const val LIMIT = 100L
        const val MAX_TEXT = 2000
        const val MAX_COMMENT = 1000
    }
}
