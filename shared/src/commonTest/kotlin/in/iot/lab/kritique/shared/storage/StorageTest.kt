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
                nameOnly("faculty-1", "Example Faculty"),
                queries.findFaculty("faculty-1").executeAsOne(),
            )
            assertEquals("faculty-1", queries.findBookmark("faculty-1").executeAsOne())
            assertEquals(Review_draft("draft-1", "faculty-1", "", null), queries.findDraft("draft-1").executeAsOne())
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
                nameOnly("faculty-1", "Updated Name"),
                queries.findFaculty("faculty-1").executeAsOne(),
            )
            assertEquals(
                Review_draft("draft-1", "faculty-1", "Updated feedback", null),
                queries.findDraft("draft-1").executeAsOne(),
            )

            queries.deleteFaculty("faculty-1")
            assertNull(queries.findFaculty("faculty-1").executeAsOneOrNull())
            assertEquals("faculty-1", queries.findBookmark("faculty-1").executeAsOne())
        }
    }

    @Test
    fun ac0010_3_preservesSchemaVersionAndRowsWhenReopened() = withTemporaryStorageDatabase { openDriver ->
        assertEquals(5L, KritiqueDatabase.Schema.version)
        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            queries.putFaculty("faculty-1", "Example Faculty")
            queries.putBookmark("faculty-1")
            queries.putDraft("draft-1", "faculty-1", "Saved feedback")
            assertEquals(5L, readUserVersion(driver))
        }

        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            assertEquals(5L, readUserVersion(driver))
            assertEquals(
                nameOnly("faculty-1", "Example Faculty"),
                queries.findFaculty("faculty-1").executeAsOne(),
            )
            assertEquals("faculty-1", queries.findBookmark("faculty-1").executeAsOne())
            assertEquals(
                Review_draft("draft-1", "faculty-1", "Saved feedback", null),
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

            // Recreate the original v1 tables and set the database's persisted version.
            driver.execute(null, "DROP TABLE faculty_cache", 0)
            driver.execute(
                null,
                "CREATE TABLE faculty_cache (faculty_id TEXT NOT NULL PRIMARY KEY, display_name TEXT NOT NULL)",
                0,
            )
            driver.execute(null, "INSERT INTO faculty_cache VALUES ('faculty-z', 'Example Faculty')", 0)
            driver.execute(null, "DROP TABLE bookmark", 0)
            driver.execute(null, "CREATE TABLE bookmark (faculty_id TEXT NOT NULL PRIMARY KEY)", 0)
            driver.execute(null, "INSERT INTO bookmark VALUES ('faculty-z'), ('faculty-a')", 0)
            driver.execute(null, "DROP TABLE legacy_import", 0)
            rewindDraftsToSchemaFour(driver)
            driver.execute(null, "PRAGMA user_version = 1", 0)
            assertEquals(1L, readUserVersion(driver))
        }

        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            assertEquals(5L, readUserVersion(driver))
            assertEquals("faculty-z", queries.findBookmark("faculty-z").executeAsOne())
            assertEquals("faculty-a", queries.findBookmark("faculty-a").executeAsOne())
            assertEquals(listOf("faculty-z", "faculty-a"), queries.listAccountBookmarks("").executeAsList())
            assertTrue(queries.listAccountBookmarks("account-a").executeAsList().isEmpty())
            assertEquals(
                nameOnly("faculty-z", "Example Faculty"),
                queries.findFaculty("faculty-z").executeAsOne(),
            )
            assertEquals(
                Review_draft("draft-1", "faculty-z", "Saved feedback", null),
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

    @Test
    fun ac0018_6_migratesVersionTwoFacultyRowsWithoutDetail() = withTemporaryStorageDatabase { openDriver ->
        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            queries.putAccountBookmark("account-a", "faculty-1", 0L)

            // Recreate the version 2 faculty table and set the database's persisted version.
            driver.execute(null, "DROP TABLE faculty_cache", 0)
            driver.execute(
                null,
                "CREATE TABLE faculty_cache (faculty_id TEXT NOT NULL PRIMARY KEY, display_name TEXT NOT NULL)",
                0,
            )
            driver.execute(null, "INSERT INTO faculty_cache VALUES ('faculty-1', 'Example Faculty')", 0)
            driver.execute(null, "DROP TABLE legacy_import", 0)
            rewindDraftsToSchemaFour(driver)
            driver.execute(null, "PRAGMA user_version = 2", 0)
        }

        withDriver(openDriver) { driver ->
            val queries = KritiqueDatabase(driver).storageQueries
            assertEquals(5L, readUserVersion(driver))
            assertEquals(nameOnly("faculty-1", "Example Faculty"), queries.findFaculty("faculty-1").executeAsOne())
            // A name-only row is not offline detail until a fetch stores the rating.
            assertNull(queries.findFacultyDetail("faculty-1").executeAsOneOrNull())
            assertEquals(listOf("faculty-1"), queries.listAccountBookmarks("account-a").executeAsList())

            queries.putFacultyDetail(
                faculty_id = "faculty-1",
                display_name = "Example Faculty",
                department = null,
                photo_url = null,
                experience = null,
                avg_rating = 4.5,
                total_ratings = 2L,
                has_criteria = 0L,
                teaching = null,
                grading = null,
                attendance = null,
                approachability = null,
            )
            assertEquals(4.5, queries.findFacultyDetail("faculty-1").executeAsOne().avg_rating)
        }
    }

    private fun nameOnly(id: String, name: String) =
        Faculty_cache(id, name, null, null, null, null, null, 0L, null, null, null, null)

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

/** Recreates the review_draft table without the schema 5 rating column, keeping its rows. */
internal fun rewindDraftsToSchemaFour(driver: SqlDriver) {
    driver.execute(null, "ALTER TABLE review_draft RENAME TO review_draft_v5", 0)
    driver.execute(
        null,
        "CREATE TABLE review_draft (draft_id TEXT NOT NULL PRIMARY KEY, faculty_id TEXT NOT NULL, " +
            "feedback TEXT NOT NULL)",
        0,
    )
    driver.execute(
        null,
        "INSERT INTO review_draft SELECT draft_id, faculty_id, feedback FROM review_draft_v5",
        0,
    )
    driver.execute(null, "DROP TABLE review_draft_v5", 0)
}
