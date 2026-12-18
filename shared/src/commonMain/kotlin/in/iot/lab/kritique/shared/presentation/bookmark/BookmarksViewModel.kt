package `in`.iot.lab.kritique.shared.presentation.bookmark

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import `in`.iot.lab.kritique.shared.data.bookmark.BookmarkRepository
import `in`.iot.lab.kritique.shared.data.bookmark.BookmarkSessionOpener
import `in`.iot.lab.kritique.shared.data.bookmark.DeviceBookmarkMerger
import `in`.iot.lab.kritique.shared.data.bookmark.LegacyBookmarkImporter
import `in`.iot.lab.kritique.shared.data.faculty.FacultyDetail
import `in`.iot.lab.kritique.shared.data.faculty.FacultyDetailRepository
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.presentation.ScreenError
import `in`.iot.lab.kritique.shared.presentation.faculty.FacultyUi
import `in`.iot.lab.kritique.shared.presentation.faculty.toUi
import `in`.iot.lab.kritique.shared.presentation.toScreenError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One bookmarked faculty member. [faculty] is null until its details have loaded. */
data class BookmarkItemUi(val facultyId: String, val faculty: FacultyUi?)

data class BookmarksState(
    val items: List<BookmarkItemUi> = emptyList(),
    val isLoading: Boolean = true,
    /** The latest load or change failed. Items still show the last confirmed list. */
    val error: ScreenError? = null,
)

/**
 * The signed-in account's bookmarks (spec 0020). On start it imports the v1 Android list once
 * (spec 0012), merges device bookmarks into the account, then refreshes from v2. Create one per
 * sign-in: the platform drops it when the session ends.
 */
class BookmarksViewModel internal constructor(
    private val sessions: BookmarkSessionOpener,
    private val merger: DeviceBookmarkMerger,
    private val detail: FacultyDetailRepository,
    private val legacyImporter: LegacyBookmarkImporter?,
) : ViewModel() {
    private val repository = MutableStateFlow<BookmarkRepository?>(null)
    private val status = MutableStateFlow(Status(loading = true, error = null))
    private val details = MutableStateFlow<Map<String, FacultyUi>>(emptyMap())
    private val requestedDetails = mutableSetOf<String>()
    private var loadJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ids: StateFlow<List<String>> = repository
        .flatMapLatest { it?.bookmarkIds ?: flowOf(emptyList()) }
        .onEach(::loadDetails)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** For the bookmark icon on other screens. */
    val bookmarkIds: StateFlow<Set<String>> = ids
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val state: StateFlow<BookmarksState> = combine(ids, details, status) { ids, details, status ->
        BookmarksState(ids.map { BookmarkItemUi(it, details[it]) }, status.loading, status.error)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, BookmarksState())

    init {
        load()
    }

    fun retry() {
        if (loadJob?.isActive != true) load()
    }

    fun toggle(facultyId: String) = change(facultyId) { repository ->
        if (facultyId in repository.bookmarkIds.value) {
            repository.deleteBookmark(facultyId)
        } else {
            repository.saveBookmark(facultyId)
        }
    }

    fun remove(facultyId: String) = change(facultyId) { it.deleteBookmark(facultyId) }

    private fun change(facultyId: String, action: suspend (BookmarkRepository) -> V2Result<Unit>) {
        val current = repository.value ?: return
        require(facultyId.isNotBlank())
        viewModelScope.launch {
            val result = action(current)
            status.update { it.copy(error = (result as? V2Result.Failure)?.error?.toScreenError()) }
        }
    }

    private fun load() {
        loadJob = viewModelScope.launch {
            status.value = Status(loading = true, error = null)
            val error = openAndSync()
            // Details that failed with nothing cached are fetched again.
            requestedDetails.retainAll(details.value.keys)
            loadDetails(ids.value)
            status.value = Status(loading = false, error = error)
        }
    }

    private suspend fun openAndSync(): ScreenError? {
        // A failed import leaves the v1 list in place; the next start retries it.
        legacyImporter?.run()
        val opened = repository.value?.let { V2Result.Success(it) } ?: sessions.open()
        val current = when (opened) {
            is V2Result.Failure -> return opened.error.toScreenError()
            is V2Result.Success -> opened.value.also { repository.value = it }
        }
        val merged = merger.mergeInto(current)
        val refreshed = current.refresh()
        val failure = merged as? V2Result.Failure ?: refreshed as? V2Result.Failure
        return failure?.error?.toScreenError()
    }

    private fun loadDetails(ids: List<String>) {
        ids.filter(requestedDetails::add).forEach { id ->
            viewModelScope.launch {
                detail.faculty(id).collect { result ->
                    if (result is FacultyDetail.Content) details.update { it + (id to result.faculty.toUi()) }
                }
            }
        }
    }

    private data class Status(val loading: Boolean, val error: ScreenError?)
}
