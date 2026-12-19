package `in`.iot.lab.auth.view.shared

import com.google.firebase.auth.AuthCredential
import `in`.iot.lab.kritique.shared.presentation.account.NativeSignIn
import `in`.iot.lab.kritique.shared.presentation.account.NativeSignOut

/** The app's Firebase steps for shared sign-in. Firebase calls stay in the app module (spec 0023). */
class SharedSignIn(
    val nativeSignIn: (AuthCredential) -> NativeSignIn,
    val nativeSignOut: NativeSignOut,
)
