package com.vanshavali.app.ui

import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vanshavali.app.R
import com.vanshavali.app.VanshavaliApp
import com.vanshavali.app.cloud.Member
import com.vanshavali.app.rishta.Biodata
import com.vanshavali.app.rishta.RishtaProfile
import com.vanshavali.app.rishta.RishtaStore
import com.vanshavali.app.rishta.RishtaSuggestion
import com.vanshavali.app.rishta.SuggestionStatus
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Person
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Matches through the family: who is looking, their biodata, and relatives' suggestions. */
@OptIn(ExperimentalCoroutinesApi::class)
class RishtaViewModel(app: Application) : AndroidViewModel(app) {

    private val vanshavali = app as VanshavaliApp
    private val store: StateFlow<RishtaStore?> = vanshavali.activeRishta

    val available: StateFlow<Boolean> = store.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, store.value != null)

    val profiles: StateFlow<List<RishtaProfile>> = store.flatMapLatest { it?.profiles ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val members: StateFlow<List<Member>> = vanshavali.activeMembers

    val myUid: String get() = store.value?.myUid.orEmpty()

    val saving = MutableStateFlow(false)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()
    private fun say(id: Int, vararg args: Any) { _messages.tryEmit(getApplication<Application>().getString(id, *args)) }

    fun isManager(profile: RishtaProfile): Boolean = myUid in profile.managers

    fun suggestions(profile: RishtaProfile): Flow<List<RishtaSuggestion>> =
        store.value?.suggestions(profile.personId, isManager(profile)) ?: emptyFlow()

    /**
     * Starts or changes [profile]. A new profile is managed by this user and, when they use the
     * app, the person themselves and their parents.
     */
    fun save(profile: RishtaProfile, graph: FamilyGraph, myName: String, photo: Uri?, removePhoto: Boolean, onDone: () -> Unit) {
        val s = store.value ?: return
        viewModelScope.launch {
            saving.value = true
            try {
                val existing = profiles.value.firstOrNull { it.personId == profile.personId }
                val full = if (existing != null) profile.copy(managers = existing.managers) else {
                    val close = setOf(profile.personId) + graph.parents(profile.personId).map { it.id }
                    profile.copy(
                        managers = (listOf(s.myUid) + members.value.filter { it.personId in close }.map { it.uid }).distinct(),
                        startedByName = myName,
                    )
                }
                val bytes = photo?.let { withContext(Dispatchers.IO) { Photos.shrink(getApplication<Application>(), it) } }
                s.save(full, bytes, removePhoto)
                photos.remove(profile.personId)
                onDone()
            } catch (e: Exception) {
                say(R.string.err_photo, ErrorText.of(getApplication<Application>(), e))
            } finally {
                saving.value = false
            }
        }
    }

    fun stop(personId: Long) {
        val s = store.value ?: return
        viewModelScope.launch { runCatching { s.stop(personId) } }
    }

    fun suggest(personId: Long, name: String, about: String, phone: String, howKnown: String, myName: String) {
        val s = store.value ?: return
        viewModelScope.launch {
            runCatching {
                s.suggest(personId, RishtaSuggestion("", s.myUid, myName, name.trim(), about.trim(), phone.trim(), howKnown.trim()))
            }.onSuccess { say(R.string.rishta_suggestion_sent) }
        }
    }

    fun setStatus(personId: Long, suggestionId: String, status: SuggestionStatus) {
        val s = store.value ?: return
        viewModelScope.launch { runCatching { s.setStatus(personId, suggestionId, status) } }
    }

    fun deleteSuggestion(personId: Long, suggestionId: String) {
        val s = store.value ?: return
        viewModelScope.launch { runCatching { s.deleteSuggestion(personId, suggestionId) } }
    }

    private val photos = LruCache<Long, ImageBitmap>(10)
    private val photoBytes = LruCache<Long, ByteArray>(10)

    suspend fun photo(profile: RishtaProfile): ImageBitmap? {
        if (!profile.hasPhoto) return null
        photos.get(profile.personId)?.let { return it }
        val bytes = photoBytes(profile) ?: return null
        val image = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() } ?: return null
        photos.put(profile.personId, image)
        return image
    }

    private suspend fun photoBytes(profile: RishtaProfile): ByteArray? {
        if (!profile.hasPhoto) return null
        photoBytes.get(profile.personId)?.let { return it }
        val bytes = runCatching { store.value?.photo(profile.personId) }.getOrNull() ?: return null
        photoBytes.put(profile.personId, bytes)
        return bytes
    }

    /** Makes the biodata picture and opens WhatsApp (or the share sheet) with it. */
    fun shareBiodata(context: Context, graph: FamilyGraph, person: Person, profile: RishtaProfile) {
        viewModelScope.launch {
            val photo = photoBytes(profile)
            runCatching { Biodata.share(context, graph, person, profile, photo) }
                .onFailure { say(R.string.err_photo, ErrorText.of(getApplication<Application>(), it)) }
        }
    }
}
