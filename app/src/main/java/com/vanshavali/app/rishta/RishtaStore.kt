package com.vanshavali.app.rishta

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Someone in the family looking for a match. [managers] (whoever started it, usually a parent,
 * and the person themselves when they use the app) see the suggestions relatives send.
 */
data class RishtaProfile(
    val personId: Long,
    val managers: List<String>,
    val education: String = "",
    val work: String = "",
    val city: String = "",
    val height: String = "",
    val about: String = "",
    val lookingFor: String = "",
    val contactName: String = "",
    val contactPhone: String = "",
    val hasPhoto: Boolean = false,
    val startedByName: String = "",
)

enum class SuggestionStatus { NEW, INTERESTED, NOT_SUITABLE }

/** A match a relative suggests. Only they and the profile's managers can see it. */
data class RishtaSuggestion(
    val id: String,
    val authorUid: String,
    val authorName: String,
    val name: String,
    val about: String,
    val phone: String = "",
    val howKnown: String = "",
    val status: SuggestionStatus = SuggestionStatus.NEW,
    val createdAt: Long = 0,
)

interface RishtaStore {
    val myUid: String
    val profiles: Flow<List<RishtaProfile>>

    /** Suggestions for [personId] this user may see: all of them for a manager, else their own. */
    fun suggestions(personId: Long, manager: Boolean): Flow<List<RishtaSuggestion>>

    /** Starts or updates a profile. A new [photo] (JPEG) replaces the old one; [removePhoto] drops it. */
    suspend fun save(profile: RishtaProfile, photo: ByteArray?, removePhoto: Boolean = false)
    suspend fun stop(personId: Long)
    suspend fun suggest(personId: Long, suggestion: RishtaSuggestion)
    suspend fun setStatus(personId: Long, suggestionId: String, status: SuggestionStatus)
    suspend fun deleteSuggestion(personId: Long, suggestionId: String)
    suspend fun photo(personId: Long): ByteArray?
}

class MemoryRishtaStore(
    override val myUid: String,
    profiles: List<RishtaProfile> = emptyList(),
    suggestions: Map<Long, List<RishtaSuggestion>> = emptyMap(),
    private val clock: () -> Long = System::currentTimeMillis,
) : RishtaStore {
    private val profileState = MutableStateFlow(profiles)
    private val suggestionState = MutableStateFlow(suggestions)
    private val photos = mutableMapOf<Long, ByteArray>()
    private var next = 0

    override val profiles: Flow<List<RishtaProfile>> = profileState

    override fun suggestions(personId: Long, manager: Boolean): Flow<List<RishtaSuggestion>> = suggestionState.map { all ->
        all[personId].orEmpty().filter { manager || it.authorUid == myUid }.sortedByDescending { it.createdAt }
    }

    override suspend fun save(profile: RishtaProfile, photo: ByteArray?, removePhoto: Boolean) {
        if (photo != null) photos[profile.personId] = photo
        if (removePhoto) photos.remove(profile.personId)
        val saved = profile.copy(hasPhoto = profile.personId in photos)
        profileState.value = profileState.value.filterNot { it.personId == profile.personId } + saved
    }

    override suspend fun stop(personId: Long) {
        profileState.value = profileState.value.filterNot { it.personId == personId }
        suggestionState.value = suggestionState.value - personId
        photos.remove(personId)
    }

    override suspend fun suggest(personId: Long, suggestion: RishtaSuggestion) {
        val s = suggestion.copy(id = "s-${next++}", authorUid = myUid, createdAt = clock())
        suggestionState.value = suggestionState.value + (personId to suggestionState.value[personId].orEmpty() + s)
    }

    override suspend fun setStatus(personId: Long, suggestionId: String, status: SuggestionStatus) {
        suggestionState.value = suggestionState.value + (personId to suggestionState.value[personId].orEmpty().map {
            if (it.id == suggestionId) it.copy(status = status) else it
        })
    }

    override suspend fun deleteSuggestion(personId: Long, suggestionId: String) {
        suggestionState.value = suggestionState.value + (personId to suggestionState.value[personId].orEmpty().filterNot { it.id == suggestionId })
    }

    override suspend fun photo(personId: Long): ByteArray? = photos[personId]

    fun putPhoto(personId: Long, jpeg: ByteArray) { photos[personId] = jpeg }
}
