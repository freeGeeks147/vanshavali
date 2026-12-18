package com.vanshavali.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vanshavali.app.VanshavaliApp
import com.vanshavali.app.shagun.ShagunStore
import com.vanshavali.core.shagun.ShagunEntry
import com.vanshavali.core.shagun.ShagunWay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The household's private shagun register: who gave what, and what was given to them. */
@OptIn(ExperimentalCoroutinesApi::class)
class ShagunViewModel(app: Application) : AndroidViewModel(app) {

    private val store: StateFlow<ShagunStore> = (app as VanshavaliApp).activeShagun

    /** Null while loading. */
    val entries: StateFlow<List<ShagunEntry>?> = store.flatMapLatest { it.entries }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun add(way: ShagunWay, personName: String, personId: Long?, amount: Int, gift: String, occasion: String, date: LocalDate) {
        val s = store.value
        val entry = ShagunEntry(
            id = s.newId(), way = way, personName = personName.trim(), amount = amount.coerceAtLeast(0),
            gift = gift.trim(), occasion = occasion.trim(), date = date, personId = personId,
        )
        viewModelScope.launch { runCatching { s.add(entry) } }
    }

    fun delete(id: String) {
        val s = store.value
        viewModelScope.launch { runCatching { s.delete(id) } }
    }
}
