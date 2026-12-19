package `in`.iot.lab.kritique.auth

import com.google.firebase.auth.AuthCredential
import `in`.iot.lab.auth.view.shared.SharedSignIn
import `in`.iot.lab.kritique.shared.presentation.account.NativeSignIn
import `in`.iot.lab.kritique.shared.presentation.account.NativeSignOut
import kotlinx.coroutines.CancellationException
import org.koin.mp.KoinPlatform

/**
 * The Firebase steps the shared sign-in and profile ViewModels call (spec 0023). They go through
 * the session owner, so the token provider sees each sign-in change.
 */
internal object FirebaseNativeAuth {
    private val owner: AndroidFirebaseSessionOwner
        get() = KoinPlatform.getKoin().get()

    val signOut = NativeSignOut { owner.signOut() }

    fun sharedSignIn() = SharedSignIn(nativeSignIn = ::signIn, nativeSignOut = signOut)

    private fun signIn(credential: AuthCredential) = NativeSignIn {
        try {
            owner.updateSignIn { auth -> auth.signInWithCredential(credential) }
            true
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            false
        }
    }
}
