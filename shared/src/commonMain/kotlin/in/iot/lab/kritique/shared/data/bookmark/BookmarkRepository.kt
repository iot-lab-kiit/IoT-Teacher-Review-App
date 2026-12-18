package `in`.iot.lab.kritique.shared.data.bookmark

import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.TokenSession
import `in`.iot.lab.kritique.shared.network.V2Client
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import io.ktor.http.HttpMethod
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.coroutineContext

/** Owned by one active sign-in. The native owner supplies its account ID and session together. */
internal class BookmarkRepository(
    client: V2Client,
    private val database: KritiqueDatabase,
    private val accountId: String,
    session: TokenSession,
) {
    init {
        require(accountId.isNotBlank())
    }

    private val sessionClient = client.forSession(session)
    private val operations = Mutex()
    private var active = true
    private var cleanupComplete = false
    private val mutableBookmarkIds = MutableStateFlow(readConfirmed())
    val bookmarkIds: StateFlow<List<String>> = mutableBookmarkIds.asStateFlow()

    suspend fun saveBookmark(facultyId: String): V2Result<Unit> = mutate(facultyId, save = true)

    suspend fun deleteBookmark(facultyId: String): V2Result<Unit> = mutate(facultyId, save = false)

    suspend fun refresh(): V2Result<Unit> = operations.withLock {
        coroutineContext.ensureActive()
        if (!active) return@withLock V2Result.Failure(AppError.Unauthorized)

        when (val result = readRemoteMembership()) {
            is V2Result.Failure -> result
            is V2Result.Success -> {
                coroutineContext.ensureActive()
                replaceConfirmed(result.value)
            }
        }
    }

    /** Revoke this repository and retry deletion if an earlier cleanup failed. */
    suspend fun clear(): V2Result<Unit> = operations.withLock {
        coroutineContext.ensureActive()
        active = false
        mutableBookmarkIds.value = emptyList()
        if (cleanupComplete) return@withLock V2Result.Success(Unit)

        val result = replaceConfirmed(emptyList())
        cleanupComplete = result is V2Result.Success
        result
    }

    private suspend fun mutate(facultyId: String, save: Boolean): V2Result<Unit> = operations.withLock {
        coroutineContext.ensureActive()
        require(facultyId.isNotBlank())
        if (!active) return@withLock V2Result.Failure(AppError.Unauthorized)

        val before = mutableBookmarkIds.value
        val proposed = when {
            !save -> before - facultyId
            facultyId in before -> before
            else -> listOf(facultyId) + before
        }
        mutableBookmarkIds.value = proposed

        var confirmed = false
        try {
            val method = if (save) HttpMethod.Put else HttpMethod.Delete
            val result = sessionClient.requestNoContent(method, bookmarkPath + facultyId)
            if (result is V2Result.Success) {
                coroutineContext.ensureActive()
                val stored = replaceConfirmed(proposed)
                confirmed = stored is V2Result.Success
                stored
            } else {
                result
            }
        } finally {
            if (!confirmed) mutableBookmarkIds.value = before
        }
    }

    private suspend fun readRemoteMembership(): V2Result<List<String>> {
        val ids = linkedSetOf<String>()
        val seenCursors = mutableSetOf<String>()
        var cursor: String? = null
        do {
            val result = readRemotePage(cursor, seenCursors)
            if (result is V2Result.Failure) return result

            val page = (result as V2Result.Success).value
            ids.addAll(page.ids)
            cursor = page.nextCursor
            cursor?.let { seenCursors.add(it) }
        } while (cursor != null)
        return V2Result.Success(ids.toList())
    }

    private suspend fun readRemotePage(cursor: String?, seenCursors: Set<String>): V2Result<BookmarkPage> {
        val query = buildMap {
            put("limit", BOOKMARK_PAGE_SIZE.toString())
            cursor?.let { put("cursor", it) }
        }
        return when (
            val result = sessionClient.requestResource<BookmarkPageDto>(
                HttpMethod.Get,
                bookmarkPath,
                query,
            )
        ) {
            is V2Result.Success -> result.value.toPage(seenCursors)
            is V2Result.Failure -> result
        }
    }

    private fun readConfirmed(): List<String> = try {
        database.storageQueries.listAccountBookmarks(accountId).executeAsList()
    } catch (_: Exception) {
        error("Bookmark cache could not be read")
    }

    private suspend fun replaceConfirmed(ids: List<String>): V2Result<Unit> = try {
        val queries = database.storageQueries
        val context = coroutineContext
        database.transaction {
            context.ensureActive()
            queries.deleteAccountBookmarks(accountId)
            ids.forEachIndexed { index, id ->
                queries.putAccountBookmark(accountId, id, index.toLong())
            }
            context.ensureActive()
        }
        mutableBookmarkIds.value = ids
        V2Result.Success(Unit)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        V2Result.Failure(AppError.Unknown(IllegalStateException("Bookmark cache could not be updated")))
    }

    private companion object {
        val bookmarkPath = listOf("v2", "me", "bookmarks")
        const val BOOKMARK_PAGE_SIZE = 50
    }
}

@Serializable
private data class BookmarkDto(val facultyId: String)

@Serializable
private data class BookmarkPageDto(
    val items: List<BookmarkDto>,
    val nextCursor: JsonElement,
) {
    fun toPage(seenCursors: Set<String>): V2Result<BookmarkPage> {
        val next = (nextCursor as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content
        val validNext = next != null && next.isNotEmpty() && next !in seenCursors
        val ids = items.map(BookmarkDto::facultyId)
        return if ((nextCursor == JsonNull || validNext) && ids.all(String::isNotBlank)) {
            V2Result.Success(BookmarkPage(ids, next))
        } else {
            V2Result.Failure(AppError.Unknown(IllegalStateException("Invalid bookmark page")))
        }
    }
}

private class BookmarkPage(val ids: List<String>, val nextCursor: String?)
