package `in`.iot.lab.kritique.auth

import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FirebaseTaskGateTest {
    @Test
    fun cancelledRequestDoesNotLetANewSignInStartBeforeTheSdkTaskCompletes() = runTest {
        val gate = FirebaseTaskGate()
        val oldRefresh = TaskCompletionSource<String>()
        val started = CompletableDeferred<Unit>()
        val request = launch {
            gate.awaitTask<String>(start = {
                started.complete(Unit)
                oldRefresh.task
            })
        }
        started.await()

        request.cancelAndJoin()
        var newSignInStarted = false
        val replacement = async {
            gate.awaitTask<String>(start = {
                newSignInStarted = true
                Tasks.forResult("new session")
            })
        }
        runCurrent()
        assertFalse(newSignInStarted)

        oldRefresh.setException(IllegalStateException("synthetic rejection from the old session"))
        assertEquals("new session", replacement.await())
    }

    @Test
    fun successfulSignInUpdatesTheGenerationBeforeItReturns() = runTest {
        val gate = FirebaseTaskGate()
        var generation = 0
        val result = gate.awaitTask<String>(start = { Tasks.forResult("signed in") }, onSuccess = { generation += 1 })

        assertEquals("signed in", result)
        assertEquals(1, generation)
    }
}
