package `in`.iot.lab.kritique.shared.presentation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** One state per case, so Swift sees an exhaustive enum rather than an open class hierarchy. */
sealed interface InteropSmokeState {
    data object Idle : InteropSmokeState
    data class Counting(val count: Int) : InteropSmokeState
}

/**
 * Minimal state holder that the Swift smoke test drives through the XCFramework. It proves a
 * `StateFlow`, a sealed state and a `suspend` call cross the boundary. Delete it once the first
 * shared ViewModel (#144) is covered by the same Swift test.
 */
class InteropSmoke {
    private val mutableState = MutableStateFlow<InteropSmokeState>(InteropSmokeState.Idle)
    val state: StateFlow<InteropSmokeState> = mutableState.asStateFlow()

    suspend fun increment() {
        mutableState.update { current ->
            when (current) {
                InteropSmokeState.Idle -> InteropSmokeState.Counting(1)
                is InteropSmokeState.Counting -> InteropSmokeState.Counting(current.count + 1)
            }
        }
    }
}
