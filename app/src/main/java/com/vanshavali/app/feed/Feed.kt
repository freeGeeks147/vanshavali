package com.vanshavali.app.feed

import com.vanshavali.core.graph.RelationKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** What a piece of family news is about. Everything but NEWS is written by the app itself. */
enum class PostKind {
    /** Something a relative wrote, with or without a photo. */
    NEWS,
    /** Someone added a relative to the tree: personIds = [new person, whose relative]. */
    ADDED,
    /** Someone joined the family: personIds = [the person they are in the tree]. */
    JOINED,
    /** Today is personIds[0]'s birthday. */
    BIRTHDAY,
    /** Today is the wedding anniversary of personIds[0] and personIds[1]. */
    WEDDING,
    /** Today the family remembers personIds[0], who has passed away. */
    REMEMBRANCE;

    val isDay: Boolean get() = this == BIRTHDAY || this == WEDDING || this == REMEMBRANCE
}

data class Post(
    val id: String,
    val kind: PostKind,
    val authorUid: String,
    val authorName: String,
    val text: String = "",
    val personIds: List<Long> = emptyList(),
    /** For ADDED: what the new person is to personIds[1]. */
    val relation: RelationKind? = null,
    /** For birthdays and anniversaries: how many years. */
    val years: Int? = null,
    val createdAt: Long,
    /** Who reacted with what: user id -> emoji. */
    val reactions: Map<String, String> = emptyMap(),
    val commentCount: Int = 0,
    val hasPhoto: Boolean = false,
)

data class Comment(
    val id: String,
    val authorUid: String,
    val authorName: String,
    val text: String,
    val createdAt: Long,
)

object Reactions {
    /** Pranam / aashirwad, love, smile, celebrate. */
    val ALL = listOf("🙏", "❤️", "😊", "🎉")
}

/** The family's news: read live, written by any member. */
interface FeedStore {
    /** The signed-in user (to know which reaction and posts are theirs). */
    val myUid: String

    /** Newest first. */
    val posts: Flow<List<Post>>

    /** Oldest first. */
    fun comments(postId: String): Flow<List<Comment>>

    suspend fun post(
        kind: PostKind,
        authorName: String,
        text: String = "",
        personIds: List<Long> = emptyList(),
        relation: RelationKind? = null,
        photo: ByteArray? = null,
    )

    /**
     * Today's birthday, anniversary or remembrance post. [id] is the same for everyone on the day,
     * so the first phone to open the app makes it and everyone's wishes go under the same post.
     */
    suspend fun dayPost(id: String, kind: PostKind, personIds: List<Long>, years: Int?)

    /** Sets (or with null, removes) this user's reaction. */
    suspend fun react(postId: String, emoji: String?)

    suspend fun comment(postId: String, authorName: String, text: String)

    suspend fun deletePost(postId: String)

    suspend fun deleteComment(postId: String, commentId: String)

    /** The photo of a post, as JPEG bytes. */
    suspend fun photo(postId: String): ByteArray?
}

/** A feed kept in memory: the example family's news, and tests. */
class MemoryFeedStore(
    override val myUid: String,
    posts: List<Post> = emptyList(),
    comments: Map<String, List<Comment>> = emptyMap(),
    private val clock: () -> Long = System::currentTimeMillis,
) : FeedStore {
    private val postState = MutableStateFlow(posts.sortedByDescending { it.createdAt })
    private val commentState = MutableStateFlow(comments)
    private val photos = mutableMapOf<String, ByteArray>()
    private var next = 0

    override val posts: Flow<List<Post>> = postState

    override fun comments(postId: String): Flow<List<Comment>> = commentState.map { it[postId].orEmpty() }

    override suspend fun post(kind: PostKind, authorName: String, text: String, personIds: List<Long>, relation: RelationKind?, photo: ByteArray?) {
        val id = "local-${next++}"
        if (photo != null) photos[id] = photo
        val post = Post(id, kind, myUid, authorName, text, personIds, relation, null, clock(), hasPhoto = photo != null)
        postState.value = listOf(post) + postState.value
    }

    override suspend fun dayPost(id: String, kind: PostKind, personIds: List<Long>, years: Int?) {
        if (postState.value.any { it.id == id }) return
        postState.value = listOf(Post(id, kind, myUid, "", personIds = personIds, years = years, createdAt = clock())) + postState.value
    }

    override suspend fun react(postId: String, emoji: String?) = update(postId) {
        it.copy(reactions = if (emoji == null) it.reactions - myUid else it.reactions + (myUid to emoji))
    }

    override suspend fun comment(postId: String, authorName: String, text: String) {
        val comment = Comment("c-${next++}", myUid, authorName, text, clock())
        commentState.value = commentState.value + (postId to commentState.value[postId].orEmpty() + comment)
        update(postId) { it.copy(commentCount = it.commentCount + 1) }
    }

    override suspend fun deletePost(postId: String) {
        postState.value = postState.value.filterNot { it.id == postId }
    }

    override suspend fun deleteComment(postId: String, commentId: String) {
        commentState.value = commentState.value + (postId to commentState.value[postId].orEmpty().filterNot { it.id == commentId })
        update(postId) { it.copy(commentCount = (it.commentCount - 1).coerceAtLeast(0)) }
    }

    override suspend fun photo(postId: String): ByteArray? = photos[postId]

    /** For the example: a picture that comes with a post. */
    fun putPhoto(postId: String, jpeg: ByteArray) { photos[postId] = jpeg }

    private fun update(postId: String, change: (Post) -> Post) {
        postState.value = postState.value.map { if (it.id == postId) change(it) else it }
    }
}
