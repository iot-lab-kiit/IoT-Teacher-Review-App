package `in`.iot.lab.kritique.shared.storage

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.nio.file.Files

internal actual fun withTemporaryStorageDatabase(block: (openDriver: () -> SqlDriver) -> Unit) {
    val directory = Files.createTempDirectory("kritique-test-")
    val databasePath = directory.resolve("storage.db")
    try {
        block { JdbcSqliteDriver(url = "jdbc:sqlite:$databasePath", schema = KritiqueDatabase.Schema) }
    } finally {
        directory.toFile().deleteRecursively()
    }
}
