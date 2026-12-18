package `in`.iot.lab.kritique.shared.storage

import co.touchlab.sqliter.interop.Logger

/**
 * SQLiter prints every failed statement to the test process output. The shared tests fail
 * statements on purpose, and Gradle 8.13/8.14 crash while recording that output for the
 * Kotlin/Native simulator task, so the test driver does not log.
 */
internal object SilentSqliterLogger : Logger {
    override val eActive: Boolean = false
    override val vActive: Boolean = false

    override fun eWrite(message: String, exception: Throwable?) = Unit

    override fun vWrite(message: String) = Unit

    override fun trace(message: String) = Unit
}
