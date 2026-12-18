package `in`.iot.lab.kritique.shared.data.bookmark

import android.content.SharedPreferences
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import `in`.iot.lab.kritique.shared.storage.withTemporaryStorageDatabase
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AndroidLegacyBookmarkSourceTest {
    @Test
    fun readsTheLegacyKeyByType() {
        val preferences = FakePreferences()
        val source = AndroidLegacyBookmarkSource(preferences)
        assertEquals(LegacyBookmarkSnapshot.Missing, source.read())

        preferences.values[AndroidLegacyBookmarkSource.KEY] = """[{"_id":"faculty-a"}]"""
        assertEquals(LegacyBookmarkSnapshot.Present("""[{"_id":"faculty-a"}]"""), source.read())

        preferences.values[AndroidLegacyBookmarkSource.KEY] = setOf("faculty-a")
        assertEquals(LegacyBookmarkSnapshot.WrongType, source.read())
    }

    @Test
    fun removesOnlyTheBookmarkKeyAndReportsCommitFailure() {
        val preferences = FakePreferences()
        preferences.values[AndroidLegacyBookmarkSource.KEY] = "[]"
        preferences.values["other"] = "kept"
        val source = AndroidLegacyBookmarkSource(preferences)

        preferences.commitSucceeds = false
        assertFalse(source.remove())
        assertEquals("[]", preferences.values[AndroidLegacyBookmarkSource.KEY])

        preferences.commitSucceeds = true
        assertTrue(source.remove())
        assertEquals(mapOf<String, Any?>("other" to "kept"), preferences.values)
    }

    @Test
    fun importsLegacyPreferencesIntoDeviceRows() = withTemporaryStorageDatabase { open ->
        runTest {
            val preferences = FakePreferences()
            preferences.values[AndroidLegacyBookmarkSource.KEY] =
                """[{"_id":"faculty-b","name":"B","department":"CSE"},{"_id":"faculty-a"}]"""
            val driver = open()
            try {
                val database = KritiqueDatabase(driver)
                val importer = LegacyBookmarkImporter(database, AndroidLegacyBookmarkSource(preferences))

                assertEquals(LegacyImportResult.Imported, importer.run())
                assertEquals(
                    listOf("faculty-b", "faculty-a"),
                    database.storageQueries.listAccountBookmarks("").executeAsList(),
                )
                assertFalse(preferences.contains(AndroidLegacyBookmarkSource.KEY))
            } finally {
                driver.close()
            }
        }
    }

    private class FakePreferences : SharedPreferences {
        val values = mutableMapOf<String, Any?>()
        var commitSucceeds = true

        override fun getAll(): Map<String, *> = values.toMap()
        override fun getString(key: String, defValue: String?) = values[key] as? String ?: defValue
        override fun getStringSet(key: String, defValues: Set<String>?) = defValues
        override fun getInt(key: String, defValue: Int) = defValue
        override fun getLong(key: String, defValue: Long) = defValue
        override fun getFloat(key: String, defValue: Float) = defValue
        override fun getBoolean(key: String, defValue: Boolean) = defValue
        override fun contains(key: String) = key in values
        override fun edit(): SharedPreferences.Editor = FakeEditor()
        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener,
        ) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener,
        ) = Unit

        private inner class FakeEditor : SharedPreferences.Editor {
            private val removals = mutableSetOf<String>()

            override fun remove(key: String) = apply { removals += key }
            override fun commit(): Boolean {
                if (!commitSucceeds) return false
                removals.forEach(values::remove)
                return true
            }
            override fun apply() {
                commit()
            }
            override fun putString(key: String, value: String?) = this
            override fun putStringSet(key: String, values: Set<String>?) = this
            override fun putInt(key: String, value: Int) = this
            override fun putLong(key: String, value: Long) = this
            override fun putFloat(key: String, value: Float) = this
            override fun putBoolean(key: String, value: Boolean) = this
            override fun clear() = this
        }
    }
}
