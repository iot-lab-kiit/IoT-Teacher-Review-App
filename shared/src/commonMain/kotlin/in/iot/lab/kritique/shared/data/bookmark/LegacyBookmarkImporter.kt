package `in`.iot.lab.kritique.shared.data.bookmark

import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What the legacy store holds under its bookmark key. */
internal sealed interface LegacyBookmarkSnapshot {
    data object Missing : LegacyBookmarkSnapshot

    /** The key holds something other than a string. */
    data object WrongType : LegacyBookmarkSnapshot

    data class Present(val json: String) : LegacyBookmarkSnapshot
}

/** The platform's legacy bookmark store. Implementations must not log what they read. */
internal interface LegacyBookmarkSource {
    fun read(): LegacyBookmarkSnapshot

    /** Remove only the bookmark key. Returns false when the removal wasn't persisted. */
    fun remove(): Boolean
}

internal enum class LegacyImportResult {
    /** No legacy key exists. Nothing was recorded, so a later attempt can still import. */
    NoSource,

    /** Rows were committed and the legacy key was removed. */
    Imported,

    /** An earlier attempt committed. Any cleanup it left pending is now done. */
    AlreadyImported,

    /** The legacy value is unreadable. It stays in place and nothing was recorded. */
    InvalidSource,

    /** The transaction rolled back. The legacy value stays in place for a retry. */
    StorageFailed,

    /** Rows are committed but the legacy key is still present. The next attempt only retries cleanup. */
    CleanupPending,
}

/**
 * One-time import of the legacy Android bookmark list into device-scoped membership rows
 * (spec 0012). Rows use the empty account ID and aren't tied to any sign-in; who may see them is
 * decided at cutover (#217). Callers must stop legacy writers before the first attempt.
 */
internal class LegacyBookmarkImporter(
    private val database: KritiqueDatabase,
    private val source: LegacyBookmarkSource,
) {
    private val attempts = Mutex()

    suspend fun run(): LegacyImportResult = attempts.withLock {
        when (readMarker()) {
            Marker.Unreadable -> LegacyImportResult.StorageFailed
            Marker.Absent -> importFresh()
            Marker.CleanupPending -> cleanUp(LegacyImportResult.AlreadyImported)
            Marker.Done -> LegacyImportResult.AlreadyImported
        }
    }

    private fun importFresh(): LegacyImportResult {
        val outcome = when (val snapshot = source.read()) {
            LegacyBookmarkSnapshot.Missing -> LegacyImportResult.NoSource
            LegacyBookmarkSnapshot.WrongType -> LegacyImportResult.InvalidSource
            is LegacyBookmarkSnapshot.Present ->
                parseLegacyBookmarkIds(snapshot.json)?.let(::commit) ?: LegacyImportResult.InvalidSource
        }
        return if (outcome == LegacyImportResult.Imported) cleanUp(outcome) else outcome
    }

    private fun commit(ids: List<String>): LegacyImportResult = try {
        database.transaction {
            val queries = database.storageQueries
            val start = queries.nextDeviceBookmarkPosition().executeAsOne()
            ids.forEachIndexed { index, id -> queries.importDeviceBookmark(id, start + index) }
            queries.putLegacyImport(SOURCE)
        }
        LegacyImportResult.Imported
    } catch (_: Exception) {
        LegacyImportResult.StorageFailed
    }

    private fun cleanUp(success: LegacyImportResult): LegacyImportResult {
        val removed = try {
            source.remove()
        } catch (_: Exception) {
            false
        }
        if (!removed) return LegacyImportResult.CleanupPending
        return try {
            database.storageQueries.markLegacyImportCleanedUp(SOURCE)
            success
        } catch (_: Exception) {
            // Removing an absent key succeeds, so the next attempt can finish this.
            LegacyImportResult.CleanupPending
        }
    }

    private fun readMarker(): Marker = try {
        when (database.storageQueries.findLegacyImport(SOURCE).executeAsOneOrNull()) {
            null -> Marker.Absent
            0L -> Marker.CleanupPending
            else -> Marker.Done
        }
    } catch (_: Exception) {
        Marker.Unreadable
    }

    private enum class Marker { Absent, CleanupPending, Done, Unreadable }

    private companion object {
        const val SOURCE = "android_bookmarks"
    }
}

/**
 * Distinct bookmark IDs in saved order (newest first), or null when any entry lacks a nonblank
 * string `_id`. IDs are kept exactly as stored.
 */
internal fun parseLegacyBookmarkIds(json: String): List<String>? {
    val entries = try {
        Json.parseToJsonElement(json) as? JsonArray
    } catch (_: SerializationException) {
        null
    }
    val ids = entries?.map { entry ->
        val id = (entry as? JsonObject)?.get("_id") as? JsonPrimitive
        id?.takeIf { it.isString && it.content.isNotBlank() }?.content
    }
    return if (ids == null || null in ids) null else ids.filterNotNull().distinct()
}
