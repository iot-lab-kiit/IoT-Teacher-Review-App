package `in`.iot.lab.kritique.shared.storage

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal expect fun withTemporaryStorageDatabase(block: (openDriver: () -> SqlDriver) -> Unit)

class StorageTest {
    @Test
    fun ac0010_1_roundTripsAllRecordsIncludingBlankFeedback() = withTemporaryStorageDatabase { openDriver ->
        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            queries.putFaculty("faculty-1", "Example Faculty")
            queries.putBookmark("faculty-1")
            queries.putDraft("draft-1", "faculty-1", "")

            assertEquals(
                Faculty_cache("faculty-1", "Example Faculty"),
                queries.findFaculty("faculty-1").executeAsOne(),
            )
            assertEquals("faculty-1", queries.findBookmark("faculty-1").executeAsOne())
            assertEquals(Review_draft("draft-1", "faculty-1", ""), queries.findDraft("draft-1").executeAsOne())
        }
    }

    @Test
    fun ac0010_2_updatesRecordsAndPreservesBookmarkAfterEviction() = withTemporaryStorageDatabase { openDriver ->
        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            assertNull(queries.findFaculty("faculty-1").executeAsOneOrNull())
            queries.putBookmark("faculty-1")
            queries.putBookmark("faculty-1")
            assertEquals("faculty-1", queries.findBookmark("faculty-1").executeAsOne())

            queries.putFaculty("faculty-1", "Initial Name")
            queries.putFaculty("faculty-1", "Updated Name")
            queries.putDraft("draft-1", "faculty-1", "Initial feedback")
            queries.putDraft("draft-1", "faculty-1", "Updated feedback")
            assertEquals(
                Faculty_cache("faculty-1", "Updated Name"),
                queries.findFaculty("faculty-1").executeAsOne(),
            )
            assertEquals(
                Review_draft("draft-1", "faculty-1", "Updated feedback"),
                queries.findDraft("draft-1").executeAsOne(),
            )

            queries.deleteFaculty("faculty-1")
            assertNull(queries.findFaculty("faculty-1").executeAsOneOrNull())
            assertEquals("faculty-1", queries.findBookmark("faculty-1").executeAsOne())
        }
    }

    @Test
    fun ac0010_3_preservesSchemaVersionAndRowsWhenReopened() = withTemporaryStorageDatabase { openDriver ->
        assertEquals(2L, KritiqueDatabase.Schema.version)
        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            queries.putFaculty("faculty-1", "Example Faculty")
            queries.putBookmark("faculty-1")
            queries.putDraft("draft-1", "faculty-1", "Saved feedback")
            assertEquals(2L, readUserVersion(driver))
        }

        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            assertEquals(2L, readUserVersion(driver))
            assertEquals(
                Faculty_cache("faculty-1", "Example Faculty"),
                queries.findFaculty("faculty-1").executeAsOne(),
            )
            assertEquals("faculty-1", queries.findBookmark("faculty-1").executeAsOne())
            assertEquals(
                Review_draft("draft-1", "faculty-1", "Saved feedback"),
                queries.findDraft("draft-1").executeAsOne(),
            )
        }
    }

    @Test
    fun ac0014_1_migratesVersionOneBookmarksAndPreservesOtherRecords() = withTemporaryStorageDatabase { openDriver ->
        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            queries.putFaculty("faculty-z", "Example Faculty")
            queries.putDraft("draft-1", "faculty-z", "Saved feedback")

            // Recreate the original v1 bookmark table and set the database's persisted version.
            driver.execute(null, "DROP TABLE bookmark", 0)
            driver.execute(null, "CREATE TABLE bookmark (faculty_id TEXT NOT NULL PRIMARY KEY)", 0)
            driver.execute(null, "INSERT INTO bookmark VALUES ('faculty-z'), ('faculty-a')", 0)
            driver.execute(null, "PRAGMA user_version = 1", 0)
            assertEquals(1L, readUserVersion(driver))
        }

        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            assertEquals(2L, readUserVersion(driver))
            assertEquals("faculty-z", queries.findBookmark("faculty-z").executeAsOne())
            assertEquals("faculty-a", queries.findBookmark("faculty-a").executeAsOne())
            assertEquals(listOf("faculty-z", "faculty-a"), queries.listAccountBookmarks("").executeAsList())
            assertTrue(queries.listAccountBookmarks("account-a").executeAsList().isEmpty())
            assertEquals(
                Faculty_cache("faculty-z", "Example Faculty"),
                queries.findFaculty("faculty-z").executeAsOne(),
            )
            assertEquals(
                Review_draft("draft-1", "faculty-z", "Saved feedback"),
                queries.findDraft("draft-1").executeAsOne(),
            )
        }
    }

    @Test
    fun ac0014_1_preservesOrderedAndIsolatedAccountMembership() = withTemporaryStorageDatabase { openDriver ->
        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            queries.putBookmark("faculty-z")
            queries.putAccountBookmark("account-a", "faculty-a", 1L)
            queries.putAccountBookmark("account-a", "faculty-z", 0L)
            queries.putAccountBookmark("account-b", "faculty-a", 0L)
        }

        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            assertEquals(listOf("faculty-z", "faculty-a"), queries.listAccountBookmarks("account-a").executeAsList())
            assertEquals(listOf("faculty-a"), queries.listAccountBookmarks("account-b").executeAsList())
            assertEquals(listOf("faculty-z"), queries.listAccountBookmarks("").executeAsList())
            assertNull(queries.findBookmark("faculty-a").executeAsOneOrNull())

            queries.deleteAccountBookmarks("account-a")
            assertTrue(queries.listAccountBookmarks("account-a").executeAsList().isEmpty())
            assertEquals(listOf("faculty-a"), queries.listAccountBookmarks("account-b").executeAsList())
            assertEquals(listOf("faculty-z"), queries.listAccountBookmarks("").executeAsList())
        }
    }

    private fun withDriver(openDriver: () -> SqlDriver, block: (SqlDriver) -> Unit) {
        val driver = openDriver()
        try {
            block(driver)
        } finally {
            driver.close()
        }
    }

    private fun readUserVersion(driver: SqlDriver): Long = driver.executeQuery(
        identifier = null,
        sql = "PRAGMA user_version",
        mapper = { cursor ->
            assertTrue(cursor.next().value)
            QueryResult.Value(assertNotNull(cursor.getLong(0)))
        },
        parameters = 0,
    ).value
}
