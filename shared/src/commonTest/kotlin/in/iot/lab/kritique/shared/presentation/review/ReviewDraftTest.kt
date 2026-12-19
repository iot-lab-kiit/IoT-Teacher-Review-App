package `in`.iot.lab.kritique.shared.presentation.review

import app.cash.sqldelight.db.SqlDriver
import `in`.iot.lab.kritique.shared.data.faculty.facultyJsonHeaders
import `in`.iot.lab.kritique.shared.data.review.ReviewDraftStore
import `in`.iot.lab.kritique.shared.data.review.ReviewRepository
import `in`.iot.lab.kritique.shared.network.openApiErrorExample
import `in`.iot.lab.kritique.shared.network.withMockV2Client
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import `in`.iot.lab.kritique.shared.storage.rewindDraftsToSchemaFour
import `in`.iot.lab.kritique.shared.storage.withTemporaryStorageDatabase
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewDraftTest {
    private var failWrites = false

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    // AC-0022-1: a draft, blank or not, survives the process ending.
    @Test
    fun ac0022_1_draftSurvivesProcessDeath() = withTemporaryStorageDatabase { open ->
        runTest {
            withForm(open) { form, _ ->
                form.startCreate(FACULTY)
                assertNull(form.state.value.draft)
                form.updateDraft(null, "")
                form.updateDraft(4.0, "Half written")
            }
            // A new connection and ViewModel, as after process death.
            withForm(open) { form, _ ->
                form.startCreate(FACULTY)
                assertEquals(DraftValues(4.0, "Half written"), form.state.value.draft)
                form.updateDraft(null, "")
            }
            withForm(open) { form, _ ->
                form.startCreate(FACULTY)
                assertEquals(DraftValues(null, ""), form.state.value.draft)
            }
        }
    }

    // AC-0022-2: a successful submit clears the draft; a failed one keeps it.
    @Test
    fun ac0022_2_successfulSubmitClearsTheDraft() = withTemporaryStorageDatabase { open ->
        runTest {
            withForm(open) { form, _ ->
                form.startCreate(FACULTY)
                form.updateDraft(4.0, "Clear explanations.")
                failWrites = true
                form.submit(4.0, "Clear explanations.")
                advanceUntilIdle()
                assertIs<ReviewSubmitState.Failed>(form.state.value.submit)
            }
            withForm(open) { form, database ->
                form.startCreate(FACULTY)
                assertEquals(DraftValues(4.0, "Clear explanations."), form.state.value.draft)

                failWrites = false
                form.submit(4.0, "Clear explanations.")
                advanceUntilIdle()
                assertIs<ReviewSubmitState.Done>(form.state.value.submit)
                val key = ReviewDraftStore.newReviewKey(FACULTY)
                assertNull(database.storageQueries.findDraft(key).executeAsOneOrNull())
            }
            withForm(open) { form, _ ->
                form.startCreate(FACULTY)
                assertNull(form.state.value.draft)
            }
        }
    }

    // AC-0022-3: an edit's draft is kept apart from a new review's, and discard drops it.
    @Test
    fun ac0022_3_editDraftsAreSeparateAndDiscardDropsThem() = withTemporaryStorageDatabase { open ->
        runTest {
            val original = EditingReview("demo-own-review", FACULTY, 3.0, "Original feedback.")
            withForm(open) { form, _ ->
                form.startEdit(original)
                form.updateDraft(5.0, "Changed my mind.")
            }
            withForm(open) { form, _ ->
                form.startCreate(FACULTY)
                assertNull(form.state.value.draft)

                form.startEdit(original)
                assertEquals(original, form.state.value.editing)
                assertEquals(DraftValues(5.0, "Changed my mind."), form.state.value.draft)

                form.discard()
                form.startEdit(original)
                assertNull(form.state.value.draft)
            }
        }
    }

    // AC-0022-4: a schema 4 database keeps its drafts through the migration, without a rating.
    @Test
    fun ac0022_4_schemaFourDraftsSurviveTheMigration() = withTemporaryStorageDatabase { open ->
        runTest {
            withForm(open) { _, database ->
                database.storageQueries.putDraft(ReviewDraftStore.newReviewKey(FACULTY), FACULTY, "Saved before")
            }
            val driver = open()
            try {
                rewindDraftsToSchemaFour(driver)
                driver.execute(null, "PRAGMA user_version = 4", 0)
            } finally {
                driver.close()
            }
            withForm(open) { form, _ ->
                form.startCreate(FACULTY)
                assertEquals(DraftValues(null, "Saved before"), form.state.value.draft)
                form.updateDraft(2.5, "Saved after")
                form.startCreate(FACULTY)
                assertEquals(DraftValues(2.5, "Saved after"), form.state.value.draft)
            }
        }
    }

    private suspend fun TestScope.withForm(
        open: () -> SqlDriver,
        block: suspend TestScope.(ReviewFormViewModel, KritiqueDatabase) -> Unit,
    ) {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        withMockV2Client(handler = {
            if (failWrites) {
                respond(
                    openApiErrorExample("INTERNAL", "Try later."),
                    HttpStatusCode.InternalServerError,
                    facultyJsonHeaders,
                )
            } else {
                respond(createdReview, HttpStatusCode.Created, facultyJsonHeaders)
            }
        }) { client ->
            val driver = open()
            try {
                val database = KritiqueDatabase(driver)
                block(ReviewFormViewModel(ReviewRepository(client), ReviewDraftStore(database)), database)
            } finally {
                driver.close()
            }
        }
    }

    private companion object {
        const val FACULTY = "demo-faculty"
        val createdReview = """
            {"id":"new-review","facultyId":"$FACULTY","author":{"id":"demo-account","anonName":"Quiet Finch"},
             "rating":4.0,"feedback":"Clear explanations.","createdAt":"2026-01-15T10:20:30Z",
             "updatedAt":"2026-01-15T10:20:30Z","status":"published","isMine":true,"replyCount":0,
             "upvotes":0,"downvotes":0,"myVote":0}
        """.trimIndent()
    }
}
