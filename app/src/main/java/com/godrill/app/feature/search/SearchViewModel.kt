package com.godrill.app.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.godrill.app.core.datastore.SettingsDataSource
import com.godrill.app.data.repository.QuestionRepository
import com.godrill.app.domain.model.Question
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val questionRepository: QuestionRepository,
    private val settingsDataSource: SettingsDataSource,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _results = MutableStateFlow<List<Question>>(emptyList())
    val results: StateFlow<List<Question>> = _results.asStateFlow()

    val history: StateFlow<List<String>> = settingsDataSource.settingsFlow
        .map { it.searchHistory }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            _query
                .debounce(300)
                .distinctUntilChanged()
                .collect { kw ->
                    _results.value = questionRepository.searchQuestions(kw)
                }
        }
    }

    fun onQueryChange(value: String) {
        _query.value = value
    }

    fun recordHistory(keyword: String) {
        viewModelScope.launch { settingsDataSource.addSearchHistory(keyword) }
    }

    fun clearHistory() {
        viewModelScope.launch { settingsDataSource.clearSearchHistory() }
    }
}
