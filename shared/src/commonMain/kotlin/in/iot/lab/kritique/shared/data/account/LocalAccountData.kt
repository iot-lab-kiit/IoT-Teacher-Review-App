package `in`.iot.lab.kritique.shared.data.account

import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase

/**
 * Wipes what this device stored for signed-in use, on sign-out and account deletion (spec 0023,
 * storage privacy conventions): account bookmarks, review drafts and the faculty cache. Device
 * bookmarks imported from v1 stay for the next sign-in (spec 0020).
 */
internal class LocalAccountData(private val database: KritiqueDatabase) {
    /** Returns false if the wipe failed; the caller can retry. Nothing is half deleted. */
    fun clear(): Boolean = try {
        database.transaction {
            val queries = database.storageQueries
            queries.deleteSignedInBookmarks()
            queries.deleteAllDrafts()
            queries.deleteAllFaculty()
        }
        true
    } catch (_: Exception) {
        false
    }
}
