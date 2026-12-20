package com.vanshavali.app.ui

import android.app.Application
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vanshavali.app.R
import com.vanshavali.app.VanshavaliApp
import com.vanshavali.app.feed.Comment
import com.vanshavali.app.feed.FeedStore
import com.vanshavali.app.feed.Post
import com.vanshavali.app.feed.PostKind
import com.vanshavali.core.calendar.EventKind
import com.vanshavali.core.calendar.FamilyCalendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** The family's news page: posts, photos, reactions, comments, and today's birthdays. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModel(app: Application) : AndroidViewModel(app) {

    private val vanshavali = app as VanshavaliApp
    private val settings = vanshavali.settings

    private val feed: StateFlow<FeedStore?> = vanshavali.activeFeed

    /** False for a tree kept only on this phone: there is nobody to share news with yet. */
    val available: StateFlow<Boolean> = feed.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, feed.value != null)

    /** Newest first; null while loading. */
    val posts: StateFlow<List<Post>?> = feed.flatMapLatest<FeedStore?, List<Post>?> { store -> store?.posts ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val myUid: String get() = feed.value?.myUid.orEmpty()

    private fun seenKey(): String =
        "feed_seen_" + (if (vanshavali.exampleMode.value) "example" else vanshavali.cloud.activeFamilyId.value ?: "")

    private val lastSeen = MutableStateFlow(0L)

    /** Posts by others since the news page was last opened. */
    val unread: StateFlow<Int> = combine(posts, lastSeen, feed) { list, seen, store ->
        val mine = store?.myUid
        list.orEmpty().count { it.createdAt > seen && it.authorUid != mine }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val posting = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            feed.collect { lastSeen.value = settings.getLong(seenKey(), if (it == null) 0L else System.currentTimeMillis() - WEEK) }
        }
        // Birthdays, anniversaries and remembrance days get their post on the day.
        viewModelScope.launch {
            val today = flow { while (true) { emit(LocalDate.now()); delay(10 * 60_000L) } }.distinctUntilChanged()
            combine(feed, vanshavali.activeStore.flatMapLatest { it.graph }, today) { store, graph, date -> Triple(store, graph, date) }
                .collect { (store, graph, date) ->
                    if (store == null || graph.isEmpty()) return@collect
                    val events = withContext(Dispatchers.Default) { FamilyCalendar.upcoming(graph, date, 1) }
                    for (e in events.filter { it.date == date }) {
                        val kind = when (e.kind) {
                            EventKind.BIRTHDAY -> PostKind.BIRTHDAY
                            EventKind.WEDDING_ANNIVERSARY -> PostKind.WEDDING
                            EventKind.DEATH_ANNIVERSARY -> PostKind.REMEMBRANCE
                            else -> continue
                        }
                        val id = "${kind.name.lowercase()}-${e.personIds.joinToString("-")}-$date"
                        runCatching { store.dayPost(id, kind, e.personIds, e.years) }
                    }
                }
        }
    }

    /** The news page was looked at: nothing is new any more. */
    fun markSeen() {
        val now = System.currentTimeMillis()
        settings.edit().putLong(seenKey(), now).apply()
        lastSeen.value = now
    }

    fun comments(postId: String): Flow<List<Comment>> = feed.value?.comments(postId) ?: emptyFlow()

    /** Shares news with the family; [photo] is shrunk to a size that loads quickly on any phone. */
    fun post(text: String, photo: Uri?, authorName: String, onDone: () -> Unit) {
        val store = feed.value ?: return
        viewModelScope.launch {
            posting.value = true
            try {
                val bytes = photo?.let { withContext(Dispatchers.IO) { Photos.shrink(getApplication<Application>(), it) } }
                store.post(PostKind.NEWS, authorName, text.trim(), photo = bytes)
                onDone()
            } catch (e: Exception) {
                _messages.tryEmit(getApplication<Application>().getString(R.string.err_photo, ErrorText.of(getApplication<Application>(), e)))
            } finally {
                posting.value = false
            }
        }
    }

    /** Tapping the reaction you already gave takes it back. */
    fun react(post: Post, emoji: String) {
        val store = feed.value ?: return
        val mine = post.reactions[store.myUid]
        viewModelScope.launch { runCatching { store.react(post.id, if (mine == emoji) null else emoji) } }
    }

    fun comment(postId: String, text: String, authorName: String) {
        val store = feed.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch { runCatching { store.comment(postId, authorName, text.trim()) } }
    }

    fun deletePost(postId: String) {
        val store = feed.value ?: return
        viewModelScope.launch { runCatching { store.deletePost(postId) } }
    }

    fun deleteComment(postId: String, commentId: String) {
        val store = feed.value ?: return
        viewModelScope.launch { runCatching { store.deleteComment(postId, commentId) } }
    }

    private val photos = LruCache<String, ImageBitmap>(20)

    /** A post's photo, ready to show. */
    suspend fun photo(postId: String): ImageBitmap? {
        photos.get(postId)?.let { return it }
        val bytes = runCatching { feed.value?.photo(postId) }.getOrNull() ?: return null
        val image = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() } ?: return null
        photos.put(postId, image)
        return image
    }

    companion object {
        private const val WEEK = 7 * 24 * 3_600_000L
    }
}
