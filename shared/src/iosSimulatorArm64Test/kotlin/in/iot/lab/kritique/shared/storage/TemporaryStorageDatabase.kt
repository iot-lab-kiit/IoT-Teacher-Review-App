package `in`.iot.lab.kritique.shared.storage

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import co.touchlab.sqliter.DatabaseConfiguration
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID

@OptIn(ExperimentalForeignApi::class)
internal actual fun withTemporaryStorageDatabase(block: (openDriver: () -> SqlDriver) -> Unit) {
    val fileManager = NSFileManager.defaultManager
    val directory = "${NSTemporaryDirectory().trimEnd('/')}/kritique-test-${NSUUID().UUIDString}"
    val created = fileManager.createDirectoryAtPath(
        directory,
        withIntermediateDirectories = false,
        attributes = null,
        error = null,
    )
    check(created)
    try {
        block {
            NativeSqliteDriver(
                schema = KritiqueDatabase.Schema,
                name = "storage.db",
                onConfiguration = {
                    it.copy(
                        extendedConfig = it.extendedConfig.copy(basePath = directory),
                        loggingConfig = DatabaseConfiguration.Logging(logger = SilentSqliterLogger),
                    )
                },
            )
        }
    } finally {
        fileManager.removeItemAtPath(directory, error = null)
    }
}
