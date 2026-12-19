package `in`.iot.lab.kritique.shared.data.review

import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase

/** What the review form holds before it's sent. Blank feedback is a valid draft. */
internal data class ReviewDraft(val rating: Double?, val feedback: String)

/**
 * Review drafts in app-private storage (spec 0022). A new review's draft is keyed by its faculty
 * member and an edit's by its review, so an edit never restores into a new review. Drafts are
 * best effort: a storage failure loses the draft but never blocks the form.
 */
internal class ReviewDraftStore(database: KritiqueDatabase) {
    private val queries = database.storageQueries

    fun read(key: String): ReviewDraft? = attempt {
        queries.findDraft(key).executeAsOneOrNull()?.let { ReviewDraft(it.rating, it.feedback) }
    }

    fun save(key: String, facultyId: String, draft: ReviewDraft) {
        attempt { queries.saveDraft(key, facultyId, draft.feedback, draft.rating) }
    }

    fun delete(key: String) {
        attempt { queries.deleteDraft(key) }
    }

    private fun <T> attempt(block: () -> T): T? = try {
        block()
    } catch (_: Exception) {
        null
    }

    companion object {
        fun newReviewKey(facultyId: String) = "new:$facultyId"

        fun editKey(reviewId: String) = "edit:$reviewId"
    }
}
