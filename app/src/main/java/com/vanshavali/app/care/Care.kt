package com.vanshavali.app.care

import com.vanshavali.core.care.CheckIn
import com.vanshavali.core.care.CheckInState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.ZoneId

/**
 * The daily check-in of one elder ([personId] in the tree, signed in as [elderUid]). [watchers]
 * are the relatives told when the elder has not said "I'm fine" by [deadline] (minutes after
 * midnight) or has asked for help.
 */
data class Care(
    val personId: Long,
    val name: String,
    val elderUid: String,
    val deadline: Int,
    val watchers: List<String>,
    val startedBy: String,
    val startedByName: String,
    val lastOk: Long? = null,
    val lastHelp: Long? = null,
) {
    fun state(now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): CheckInState =
        CheckIn.state(lastOk, lastHelp, deadline, now, zone)

    /** The elder, whoever started it, and the family's editors may change the time or stop it. */
    fun canManage(uid: String, canEdit: Boolean): Boolean = canEdit || uid == elderUid || uid == startedBy
}

/** The check-ins of one family: read live, changed by its members. */
interface CareStore {
    val myUid: String
    val all: Flow<List<Care>>

    suspend fun start(personId: Long, name: String, elderUid: String, deadline: Int, watchers: List<String>, startedByName: String)
    suspend fun stop(personId: Long)
    /** Adds or removes this user from the people told about [personId]. */
    suspend fun watch(personId: Long, on: Boolean)
    suspend fun setDeadline(personId: Long, minutes: Int)
    /** The elder says "I'm fine" or, with [help], asks for help. */
    suspend fun checkIn(personId: Long, help: Boolean)
}

/** Check-ins kept in memory: the example family, and tests. */
class MemoryCareStore(
    override val myUid: String,
    initial: List<Care> = emptyList(),
    private val clock: () -> Long = System::currentTimeMillis,
) : CareStore {
    private val state = MutableStateFlow(initial)
    override val all: Flow<List<Care>> = state

    override suspend fun start(personId: Long, name: String, elderUid: String, deadline: Int, watchers: List<String>, startedByName: String) {
        state.value = state.value.filterNot { it.personId == personId } +
            Care(personId, name, elderUid, deadline, watchers.distinct(), myUid, startedByName)
    }

    override suspend fun stop(personId: Long) {
        state.value = state.value.filterNot { it.personId == personId }
    }

    override suspend fun watch(personId: Long, on: Boolean) = update(personId) {
        it.copy(watchers = if (on) (it.watchers + myUid).distinct() else it.watchers - myUid)
    }

    override suspend fun setDeadline(personId: Long, minutes: Int) = update(personId) { it.copy(deadline = minutes) }

    override suspend fun checkIn(personId: Long, help: Boolean) = update(personId) {
        if (help) it.copy(lastHelp = clock()) else it.copy(lastOk = clock())
    }

    private fun update(personId: Long, change: (Care) -> Care) {
        state.value = state.value.map { if (it.personId == personId) change(it) else it }
    }
}
