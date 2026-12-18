package `in`.iot.lab.kritique.shared.presentation.faculty

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import `in`.iot.lab.kritique.shared.data.faculty.FacultyRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** Faculty directory and search. A blank query lists everyone; otherwise it searches. */
class FacultyListViewModel internal constructor(private val repository: FacultyRepository) : ViewModel() {
    private val mutableQuery = MutableStateFlow("")
    val query: StateFlow<String> = mutableQuery.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val faculty: Flow<PagingData<FacultyUi>> = mutableQuery
        .map(String::trim)
        .distinctUntilChanged()
        .flatMapLatest { query ->
            repository.pagedFaculty(query.ifEmpty { null }).map { page -> page.map { it.toUi() } }
        }
        .cachedIn(viewModelScope)

    fun onQueryChange(query: String) {
        mutableQuery.value = query
    }
}
