package `in`.iot.lab.kritique.shared.di

import `in`.iot.lab.kritique.shared.network.SessionRejectionHandler
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.createPlatformV2Client
import `in`.iot.lab.kritique.shared.storage.createDatabaseDriver
import org.koin.dsl.module

/** Shared bindings for iOS. [tokenProvider] and [sessionRejectionHandler] come from the Swift Firebase adapter. */
fun iosSharedModule(
    config: SharedConfig,
    tokenProvider: TokenProvider,
    sessionRejectionHandler: SessionRejectionHandler,
) = module {
    includes(commonModule(config), nativeModule(tokenProvider, sessionRejectionHandler))
    single { createDatabaseDriver() }
    single { createPlatformV2Client(config = get(), auth = get()) }
}
