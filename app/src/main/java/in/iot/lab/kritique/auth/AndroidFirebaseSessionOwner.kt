package `in`.iot.lab.kritique.auth

import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import `in`.iot.lab.kritique.shared.network.TokenSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext

/**
 * One owner per FirebaseAuth instance used by v2. Route native sign-in, reauthentication and sign-out
 * through this owner when wiring shared networking.
 */
internal class AndroidFirebaseSessionOwner(private val auth: FirebaseAuth) {
    private val main = Dispatchers.Main.immediate
    private val tasks = FirebaseTaskGate()
    private val generation = AtomicReference(Any())
    private var observedGeneration: Any? = null
    private var observedUser: WeakReference<FirebaseUser>? = null
    private var sessionIdentity = Any()

    val tokenProvider = AndroidFirebaseTokenProvider(::currentAccount, authContext = main)

    suspend fun <T> updateSignIn(start: (FirebaseAuth) -> Task<T>): T = withContext(main) {
        tasks.awaitTask(start = { start(auth) }, onSuccess = { generation.set(Any()) })
    }

    suspend fun signOut(): Unit = withContext(main) {
        tasks.exclusive(::clearSession)
    }

    suspend fun rejectIfCurrent(session: TokenSession): Boolean = withContext(main) {
        tasks.exclusive { tokenProvider.rejectIfCurrent(session, ::clearSession) }
    }

    private fun clearSession() {
        auth.signOut()
        generation.set(Any())
    }

    private fun currentAccount(): FirebaseTokenAccount? {
        val user = auth.currentUser
        val signIn = generation.get()
        if (user !== observedUser?.get() || signIn !== observedGeneration) {
            observedUser = user?.let(::WeakReference)
            observedGeneration = signIn
            sessionIdentity = Any()
        }
        return user?.let { SdkAccount(it, sessionIdentity) }
    }

    private inner class SdkAccount(
        private val user: FirebaseUser,
        override val identity: Any,
    ) : FirebaseTokenAccount {
        override suspend fun idToken(forceRefresh: Boolean): FirebaseToken {
            val result = tasks.awaitTask(start = {
                if (currentAccount()?.identity !== identity) throw FirebaseSessionChanged()
                user.getIdToken(forceRefresh)
            })
            return FirebaseToken(result.token, result.expirationTimestamp)
        }
    }
}

/** Firebase may mutate its current user before completing an SDK task. The waiter can cancel independently. */
internal class FirebaseTaskGate {
    private val mutex = Mutex()

    suspend fun <T> exclusive(action: () -> T): T = mutex.withLock {
        coroutineContext.ensureActive()
        action()
    }

    suspend fun <T> awaitTask(start: () -> Task<T>, onSuccess: () -> Unit = {}): T {
        val completion = CompletableDeferred<Unit>()
        mutex.lock()
        var completionRegistered = false
        val task = try {
            coroutineContext.ensureActive()
            start().also { sdkTask ->
                sdkTask.addOnCompleteListener(Executor(Runnable::run)) {
                    try {
                        if (it.isSuccessful) onSuccess()
                    } finally {
                        mutex.unlock()
                        completion.complete(Unit)
                    }
                }
                completionRegistered = true
            }
        } finally {
            if (!completionRegistered && !completion.isCompleted) mutex.unlock()
        }
        completion.await()
        return task.await()
    }
}
