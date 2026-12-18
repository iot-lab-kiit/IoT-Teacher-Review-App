package `in`.iot.lab.kritique.shared.di

import `in`.iot.lab.kritique.shared.data.faculty.FacultyRepository
import `in`.iot.lab.kritique.shared.network.SessionRejectionHandler
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.V2Auth
import `in`.iot.lab.kritique.shared.network.V2ClientConfig
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Platform-independent bindings. Each platform entry point adds the bindings that cannot be
 * shared: the `SqlDriver`, the `V2Client` HTTP engine, and the native [TokenProvider] and
 * [SessionRejectionHandler].
 */
internal fun commonModule(config: SharedConfig): Module = module {
    single {
        V2ClientConfig(
            baseUrl = config.baseUrl,
            appVersion = config.appVersion,
            platform = config.platform,
            language = config.language,
            debug = config.debug,
        )
    }
    single { V2Auth(tokenProvider = get<TokenProvider>(), onSessionRejected = get<SessionRejectionHandler>()) }
    single { KritiqueDatabase(driver = get()) }
    single { FacultyRepository(client = get()) }
}

/** Bindings the native app owns. They are the only way the graph reaches Firebase or any other SDK. */
internal fun nativeModule(
    tokenProvider: TokenProvider,
    sessionRejectionHandler: SessionRejectionHandler,
): Module = module {
    single<TokenProvider> { tokenProvider }
    single<SessionRejectionHandler> { sessionRejectionHandler }
}
