package com.keiranhaas.stream

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface UiState {
    data class Loading(val status: String) : UiState
    data class Ready(val url: String) : UiState
    data class Failed(val message: String) : UiState
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    val adBlocker = AdBlocker(app)
    private val resolver = SiteResolver(app)

    private val _state = MutableStateFlow<UiState>(UiState.Loading("Finding a working site…"))
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var siteList: List<String> = emptyList()
    private var siteIndex = 0
    private var job: Job? = null

    init {
        resolve()
    }

    fun resolve() {
        job?.cancel()
        job = viewModelScope.launch {
            _state.value = UiState.Loading("Finding a working site…")
            adBlocker.load()
            val list = resolver.resolveAll { _state.value = UiState.Loading(it) }
            siteList = list
            siteIndex = 0
            _state.value = if (list.isNotEmpty()) {
                UiState.Ready(list[0])
            } else {
                UiState.Failed("No working site was found. Check your connection and try again.")
            }
            adBlocker.refreshIfStale()
        }
    }

    fun onSiteError() {
        siteIndex++
        _state.value = if (siteIndex < siteList.size) {
            UiState.Ready(siteList[siteIndex])
        } else {
            UiState.Failed("No working site was found. Check your connection and try again.")
        }
    }
}