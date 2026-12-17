package com.vanshavali.app.ui

import com.vanshavali.app.R
import com.vanshavali.app.VanshavaliApp
import com.vanshavali.app.cloud.FirestoreFamilyStore
import com.vanshavali.app.cloud.JoinRequest
import com.vanshavali.app.feed.PostKind
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.join.JoinPlanner
import com.vanshavali.core.model.Person
import kotlinx.coroutines.MainScope

/**
 * The last part of joining a family, shared by "scanned a QR code in person" and "my request was
 * accepted": the user's own tree comes along and is joined to the family at the right place.
 */
class Joiner(private val app: VanshavaliApp) {
    private val cloud = app.cloud

    /**
     * Brings the user's own tree into [familyId] ([family] is its tree), joined where they said:
     * [qrPersonId] is their [relation] (null: "that is me"). Returns who the user is in the
     * family, or null when the QR person is not in the family any more.
     */
    suspend fun bringMyFamily(
        familyId: String,
        family: FamilyGraph,
        qrPersonId: Long,
        relation: RelationKind?,
        myId: Long?,
        newMe: Person,
    ): Long? {
        val uid = cloud.user.value?.uid ?: return null
        val example = app.exampleMode.value
        val sameFamily = !example && cloud.activeFamilyId.value == familyId
        val mine = when {
            sameFamily -> family
            example -> FamilyGraph.EMPTY
            else -> app.activeStore.value.snapshot()
        }
        val me = myId.takeIf { !example }?.takeIf { it in mine }
        val plan = JoinPlanner.plan(
            family = family,
            qrPersonId = qrPersonId,
            relation = relation,
            mine = mine,
            myId = me,
            newMe = newMe,
            sameFamily = sameFamily,
            placeholderFatherName = app.getString(R.string.placeholder_father, family[qrPersonId]?.givenName ?: ""),
        ) ?: return null
        FirestoreFamilyStore(familyId, uid, MainScope(), onError = { app.cloudErrors.tryEmit(it) }, myPhone = cloud.myPhone)
            .apply(plan.changes)
        return plan.meId
    }

    /** Opens the family just joined, remembering who the user is there, and tells the family. */
    suspend fun finish(familyId: String, meId: Long?, myName: String?, announce: Boolean) {
        if (meId != null) {
            runCatching { cloud.setMyPersonId(familyId, meId) }
            app.settings.edit().putLong(VanshavaliApp.KEY_ME, meId).apply()
            if (cloud.profile.value?.name.isNullOrBlank() && myName != null) runCatching { cloud.saveName(myName) }
        }
        if (announce && meId != null) {
            runCatching { app.feedOf(familyId)?.post(PostKind.JOINED, myName.orEmpty(), personIds = listOf(meId)) }
        }
        app.setExampleMode(false)
        cloud.selectFamily(familyId)
    }

    /**
     * Looks at the families this user asked to join. Accepted ones are joined now (their own
     * tree comes along). Returns the names of families joined and of families that said no.
     */
    suspend fun checkRequests(myId: Long?): RequestNews {
        val joined = mutableListOf<String>()
        val declined = mutableListOf<String>()
        for (familyId in cloud.pendingRequests()) {
            val asked = runCatching { cloud.myRequest(familyId) }
            if (asked.isFailure) continue
            val request = asked.getOrNull()
            when (request?.status) {
                null -> cloud.forgetRequest(familyId)
                JoinRequest.STATUS_DECLINED -> {
                    declined += request.personName
                    cloud.forgetRequest(familyId)
                    runCatching { cloud.cancelRequest(familyId) }
                }
                JoinRequest.STATUS_ACCEPTED -> {
                    if (!runCatching { cloud.isMember(familyId) }.getOrDefault(false)) continue
                    cloud.rememberFamily(familyId)
                    val family = cloud.fetchFamily(familyId)
                    val newMe = Person(givenName = request.name, surname = request.surname, gender = request.gender)
                    val meId = if (request.personId in family) {
                        bringMyFamily(familyId, family, request.personId, request.relation, myId, newMe)
                    } else null
                    finish(familyId, meId, request.displayName, announce = true)
                    cloud.forgetRequest(familyId)
                    runCatching { cloud.cancelRequest(familyId) }
                    joined += cloud.familyName(familyId)
                }
            }
        }
        return RequestNews(joined, declined)
    }
}

data class RequestNews(val joined: List<String>, val declined: List<String>)
