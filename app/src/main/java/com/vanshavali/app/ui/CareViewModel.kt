package com.vanshavali.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vanshavali.app.R
import com.vanshavali.app.VanshavaliApp
import com.vanshavali.app.care.Care
import com.vanshavali.app.care.CareStore
import com.vanshavali.app.cloud.Member
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Person
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The elders' daily check-in: "I'm fine" on their phone, a word to the family when it's missing. */
@OptIn(ExperimentalCoroutinesApi::class)
class CareViewModel(app: Application) : AndroidViewModel(app) {

    private val vanshavali = app as VanshavaliApp
    private val store: StateFlow<CareStore?> = vanshavali.activeCare

    /** False for a tree kept only on this phone: nobody else would hear. */
    val available: StateFlow<Boolean> = store.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, store.value != null)

    val cares: StateFlow<List<Care>> = store.flatMapLatest { it?.all ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val members: StateFlow<List<Member>> = vanshavali.activeMembers

    val myUid: String get() = store.value?.myUid.orEmpty()

    /** Moves on every minute, so "not yet" turns into "no check-in" on time. */
    val now: StateFlow<Long> = flow { while (true) { emit(System.currentTimeMillis()); delay(30_000L) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, System.currentTimeMillis())

    /** The check-in this user does themselves. */
    val mine: StateFlow<List<Care>> = combine(cares, store) { list, s -> list.filter { it.elderUid == s?.myUid } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The elders this user keeps an eye on. */
    val watching: StateFlow<List<Care>> = combine(cares, store) { list, s -> list.filter { s != null && s.myUid in it.watchers && it.elderUid != s.myUid } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private fun say(id: Int, vararg args: Any) { _messages.tryEmit(getApplication<Application>().getString(id, *args)) }

    /** The app user who is [personId] in the tree, if they use the app. */
    fun memberOf(personId: Long): Member? = members.value.firstOrNull { it.personId == personId }

    /** Starts the check-in. Their children, grandchildren and spouse who use the app are told too. */
    fun start(person: Person, deadline: Int, graph: FamilyGraph, myName: String) {
        val s = store.value ?: return
        val elder = memberOf(person.id)?.uid ?: return
        val close = graph.descendants(person.id) + graph.spouses(person.id).map { it.id }
        val watchers = (listOf(s.myUid) + members.value.filter { it.personId in close }.map { it.uid })
            .filter { it != elder }.distinct()
        viewModelScope.launch {
            runCatching { s.start(person.id, person.displayName, elder, deadline, watchers, myName) }
                .onSuccess { say(R.string.checkin_started, person.givenName) }
        }
    }

    fun stop(personId: Long) {
        val s = store.value ?: return
        viewModelScope.launch { runCatching { s.stop(personId) } }
    }

    fun watch(personId: Long, on: Boolean) {
        val s = store.value ?: return
        viewModelScope.launch { runCatching { s.watch(personId, on) } }
    }

    fun setDeadline(personId: Long, minutes: Int) {
        val s = store.value ?: return
        viewModelScope.launch { runCatching { s.setDeadline(personId, minutes) } }
    }

    /** "I'm fine" or, with [help], "I need help". */
    fun checkIn(personId: Long, help: Boolean) {
        val s = store.value ?: return
        viewModelScope.launch {
            runCatching { s.checkIn(personId, help) }
                .onSuccess { say(if (help) R.string.checkin_help_sent else R.string.checkin_fine_sent) }
                .onFailure { say(R.string.checkin_offline) }
        }
    }
}
