package `in`.iot.lab.kritique.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class SharedSmokeTest {
    @Test
    fun ac0009_1_commonTestRunsOnTheConfiguredTargets() {
        assertEquals("Kritique", listOf("Kri", "tique").joinToString(separator = ""))
    }
}
