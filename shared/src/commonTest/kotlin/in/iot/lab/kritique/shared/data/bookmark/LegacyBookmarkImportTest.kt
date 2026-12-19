package `in`.iot.lab.kritique.shared.data.bookmark

import app.cash.sqldelight.db.SqlDriver
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import `in`.iot.lab.kritique.shared.storage.rewindDraftsToSchemaFour
import `in`.iot.lab.kritique.shared.storage.withTemporaryStorageDatabase
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LegacyBookmarkImportTest {
    @Test
    fun ac0012_1_importsEachDistinctIdOnceAndKeepsExistingRows() = withTemporaryStorageDatabase { open ->
        runTest {
            val source = FakeLegacySource(LEGACY_LIST)
            withLegacyDatabase(open) { _, database ->
                val queries = database.storageQueries
                queries.putBookmark("faculty-a")
                queries.putAccountBookmark("account-a", "faculty-z", 0L)

                assertEquals(LegacyImportResult.Imported, LegacyBookmarkImporter(database, source).run())

                assertEquals(listOf("faculty-a", "faculty-b", "faculty-c"), deviceIds(database))
                assertEquals(listOf("faculty-z"), queries.listAccountBookmarks("account-a").executeAsList())
                assertNull(source.value)
            }
        }
    }

    @Test
    fun ac0012_2_invalidInputLeavesSourceAndRowsAndRecordsNothing() = withTemporaryStorageDatabase { open ->
        runTest {
            withLegacyDatabase(open) { _, database ->
                database.storageQueries.putBookmark("faculty-a")
                val invalid = listOf(
                    "not json",
                    "{}",
                    """[{"name":"No id"}]""",
                    """[{"_id":"faculty-b"},{"_id":" "}]""",
                    """[{"_id":5}]""",
                    """["faculty-b"]""",
                )
                for (json in invalid) {
                    val source = FakeLegacySource(json)
                    val result = LegacyBookmarkImporter(database, source).run()
                    assertEquals(LegacyImportResult.InvalidSource, result, json)
                    assertEquals(json, source.value)
                    assertEquals(0, source.removeCalls)
                }
                val wrongType = FakeLegacySource(null, wrongType = true)
                assertEquals(LegacyImportResult.InvalidSource, LegacyBookmarkImporter(database, wrongType).run())
                val missing = FakeLegacySource(null)
                assertEquals(LegacyImportResult.NoSource, LegacyBookmarkImporter(database, missing).run())
                assertEquals(listOf("faculty-a"), deviceIds(database))

                // Nothing was recorded, so valid input still imports.
                val valid = FakeLegacySource("[]")
                assertEquals(LegacyImportResult.Imported, LegacyBookmarkImporter(database, valid).run())
                assertEquals(listOf("faculty-a"), deviceIds(database))
            }
        }
    }

    @Test
    fun ac0012_2_writeFailureRollsBackAndRetryConverges() = withTemporaryStorageDatabase { open ->
        runTest {
            val source = FakeLegacySource(LEGACY_LIST)
            withLegacyDatabase(open) { driver, database ->
                database.storageQueries.putBookmark("faculty-a")
                // Fail on the last legacy ID, after earlier rows in the same transaction were written.
                driver.execute(
                    null,
                    "CREATE TRIGGER fail_import BEFORE INSERT ON bookmark " +
                        "WHEN NEW.faculty_id = 'faculty-c' BEGIN SELECT RAISE(ABORT, 'injected'); END",
                    0,
                )

                assertEquals(LegacyImportResult.StorageFailed, LegacyBookmarkImporter(database, source).run())

                assertEquals(listOf("faculty-a"), deviceIds(database))
                assertNull(database.storageQueries.findLegacyImport(SOURCE_ID).executeAsOneOrNull())
                assertEquals(LEGACY_LIST, source.value)
                assertEquals(0, source.removeCalls)
            }

            // Reopen as after a restart, with the transient failure gone.
            withLegacyDatabase(open) { driver, database ->
                driver.execute(null, "DROP TRIGGER fail_import", 0)
                assertEquals(LegacyImportResult.Imported, LegacyBookmarkImporter(database, source).run())
                assertEquals(listOf("faculty-a", "faculty-b", "faculty-c"), deviceIds(database))
            }
        }
    }

    @Test
    fun ac0012_3_interruptedCleanupFinishesWithoutReimporting() = withTemporaryStorageDatabase { open ->
        runTest {
            val source = FakeLegacySource(LEGACY_LIST, removeFails = true)
            withLegacyDatabase(open) { driver, database ->
                assertEquals(LegacyImportResult.CleanupPending, LegacyBookmarkImporter(database, source).run())
                assertEquals(LEGACY_LIST, source.value)
                assertEquals(listOf("faculty-b", "faculty-a", "faculty-c"), deviceIds(database))

                // The user removes a bookmark after the commit.
                driver.execute(null, "DELETE FROM bookmark WHERE account_id = '' AND faculty_id = 'faculty-a'", 0)
            }

            source.removeFails = false
            withLegacyDatabase(open) { _, database ->
                val importer = LegacyBookmarkImporter(database, source)
                assertEquals(LegacyImportResult.AlreadyImported, importer.run())
                assertNull(source.value)
                assertEquals(listOf("faculty-b", "faculty-c"), deviceIds(database))

                assertEquals(LegacyImportResult.AlreadyImported, importer.run())
                assertEquals(2, source.removeCalls)
            }
        }
    }

    @Test
    fun ac0012_4_schemaThreeDatabaseMigratesAndThenImports() = withTemporaryStorageDatabase { open ->
        runTest {
            withLegacyDatabase(open) { driver, database ->
                database.storageQueries.putBookmark("faculty-a")
                database.storageQueries.putAccountBookmark("account-a", "faculty-z", 0L)
                driver.execute(null, "DROP TABLE legacy_import", 0)
                rewindDraftsToSchemaFour(driver)
                driver.execute(null, "PRAGMA user_version = 3", 0)
            }

            val source = FakeLegacySource(LEGACY_LIST, removeFails = true)
            withLegacyDatabase(open) { _, database ->
                assertEquals(listOf("faculty-a"), deviceIds(database))
                assertEquals(
                    listOf("faculty-z"),
                    database.storageQueries.listAccountBookmarks("account-a").executeAsList(),
                )
                assertEquals(LegacyImportResult.CleanupPending, LegacyBookmarkImporter(database, source).run())
            }

            source.removeFails = false
            withLegacyDatabase(open) { _, database ->
                assertEquals(LegacyImportResult.AlreadyImported, LegacyBookmarkImporter(database, source).run())
                assertNull(source.value)
                assertEquals(listOf("faculty-a", "faculty-b", "faculty-c"), deviceIds(database))
            }
        }
    }

    @Test
    fun parserKeepsExactIdsAndFirstOccurrenceOrder() {
        assertEquals(
            listOf(" Faculty-B", "faculty-a"),
            parseLegacyBookmarkIds("""[{"_id":" Faculty-B","name":"B"},{"_id":"faculty-a"},{"_id":" Faculty-B"}]"""),
        )
        assertEquals(emptyList(), parseLegacyBookmarkIds("[]"))
        assertNull(parseLegacyBookmarkIds("""[{"_id":null}]"""))
    }

    private fun deviceIds(database: KritiqueDatabase) =
        database.storageQueries.listAccountBookmarks("").executeAsList()

    private class FakeLegacySource(
        var value: String?,
        private val wrongType: Boolean = false,
        var removeFails: Boolean = false,
    ) : LegacyBookmarkSource {
        var removeCalls = 0

        override fun read(): LegacyBookmarkSnapshot = when {
            wrongType -> LegacyBookmarkSnapshot.WrongType
            value == null -> LegacyBookmarkSnapshot.Missing
            else -> LegacyBookmarkSnapshot.Present(value!!)
        }

        override fun remove(): Boolean {
            removeCalls++
            if (removeFails) return false
            value = null
            return true
        }
    }

    private companion object {
        const val SOURCE_ID = "android_bookmarks"
        const val LEGACY_LIST =
            """[{"_id":"faculty-b","name":"B"},{"_id":"faculty-a"},{"_id":"faculty-b"},{"_id":"faculty-c"}]"""
    }
}

private suspend fun withLegacyDatabase(
    open: () -> SqlDriver,
    block: suspend (SqlDriver, KritiqueDatabase) -> Unit,
) {
    val driver = open()
    try {
        block(driver, KritiqueDatabase(driver))
    } finally {
        driver.close()
    }
}
