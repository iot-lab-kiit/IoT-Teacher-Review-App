package `in`.iot.lab.kritique.shared.data.bookmark

import android.content.Context
import android.content.SharedPreferences

/**
 * Reads the bookmark list the v1 Android app keeps in the app-private `kritique_bookmarks`
 * preferences. The legacy store writes with `apply()`, so stop it before importing.
 */
internal class AndroidLegacyBookmarkSource(
    private val preferences: SharedPreferences,
) : LegacyBookmarkSource {
    constructor(context: Context) : this(context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE))

    override fun read(): LegacyBookmarkSnapshot = when (val value = preferences.all[KEY]) {
        null -> LegacyBookmarkSnapshot.Missing
        is String -> LegacyBookmarkSnapshot.Present(value)
        else -> LegacyBookmarkSnapshot.WrongType
    }

    override fun remove(): Boolean = preferences.edit().remove(KEY).commit()

    internal companion object {
        const val FILE_NAME = "kritique_bookmarks"
        const val KEY = "bookmarked_faculties"
    }
}
