package `in`.iot.lab.kritique.shared.storage

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver

internal fun createDatabaseDriver(): SqlDriver =
    NativeSqliteDriver(KritiqueDatabase.Schema, DATABASE_FILE_NAME)
