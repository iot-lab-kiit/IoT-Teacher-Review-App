package `in`.iot.lab.kritique.shared.data.bookmark

import `in`.iot.lab.kritique.shared.data.faculty.FacultyRepository
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase

/**
 * Moves device-scoped bookmarks (imported from the v1 app, spec 0012) into the signed-in account
 * (spec 0020). Each ID must resolve in v2 first. A saved ID leaves the device, so another account
 * that signs in later doesn't get it.
 */
internal class DeviceBookmarkMerger(
    private val faculty: FacultyRepository,
    database: KritiqueDatabase,
) {
    private val queries = database.storageQueries

    /**
     * Merges oldest first, so the newest legacy bookmark ends up at the front. An ID v2 doesn't
     * know (404) stays on the device, unshown, for a later attempt after the ID cutover (BE#71).
     * Any other failure stops the merge and leaves the remaining IDs for the next attempt.
     * Returns how many were merged.
     */
    suspend fun mergeInto(repository: BookmarkRepository): V2Result<Int> {
        var merged = 0
        for (id in queries.listAccountBookmarks("").executeAsList().asReversed()) {
            when (val outcome = mergeOne(repository, id)) {
                is V2Result.Failure -> return outcome
                is V2Result.Success -> if (outcome.value) merged++
            }
        }
        return V2Result.Success(merged)
    }

    private suspend fun mergeOne(repository: BookmarkRepository, id: String): V2Result<Boolean> =
        when (val resolved = faculty.getFaculty(id)) {
            is V2Result.Failure ->
                if (resolved.error == AppError.NotFound) V2Result.Success(false) else resolved
            is V2Result.Success -> when (val saved = repository.saveBookmark(id)) {
                is V2Result.Failure -> saved
                is V2Result.Success -> {
                    queries.deleteDeviceBookmark(id)
                    V2Result.Success(true)
                }
            }
        }
}
