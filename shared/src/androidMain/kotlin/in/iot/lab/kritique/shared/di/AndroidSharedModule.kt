package `in`.iot.lab.kritique.shared.di

import android.content.Context
import `in`.iot.lab.kritique.shared.network.SessionRejectionHandler
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.createPlatformV2Client
import `in`.iot.lab.kritique.shared.storage.createDatabaseDriver
import org.koin.dsl.module

/** Shared bindings for Android. [tokenProvider] and [sessionRejectionHandler] come from the Firebase adapter. */
fun androidSharedModule(
    context: Context,
    config: SharedConfig,
    tokenProvider: TokenProvider,
    sessionRejectionHandler: SessionRejectionHandler,
) = module {
    includes(commonModule(config), nativeModule(tokenProvider, sessionRejectionHandler))
    single { createDatabaseDriver(context) }
    single { createPlatformV2Client(config = get(), auth = get()) }
}
