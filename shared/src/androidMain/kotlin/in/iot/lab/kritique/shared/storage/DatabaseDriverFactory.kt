package `in`.iot.lab.kritique.shared.storage

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver

internal fun createDatabaseDriver(context: Context): SqlDriver =
    AndroidSqliteDriver(KritiqueDatabase.Schema, context.applicationContext, DATABASE_FILE_NAME)
