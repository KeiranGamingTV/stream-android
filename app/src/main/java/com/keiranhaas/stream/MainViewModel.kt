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

    private var job: Job? = null

    init {
        resolve()
    }

    fun resolve() {
        job?.cancel()
        job = viewModelScope.launch {
            _state.value = UiState.Loading("Finding a working site…")
            adBlocker.load()
            val url = resolver.resolve { _state.value = UiState.Loading(it) }
            _state.value = if (url != null) {
                UiState.Ready(url)
            } else {
                UiState.Failed(
                    "No working site was found.\n" +
                        resolver.report.toList().takeLast(14).joinToString("\n")
                )
            }
            adBlocker.refreshIfStale()
        }
    }

    fun onSiteError() {
        _state.value = UiState.Failed("The site failed to load.")
    }
}