package `in`.iot.lab.kritique.shared.di

import `in`.iot.lab.kritique.shared.data.account.AccountRepository
import `in`.iot.lab.kritique.shared.data.account.LocalAccountData
import `in`.iot.lab.kritique.shared.data.bookmark.BookmarkSessionOpener
import `in`.iot.lab.kritique.shared.data.bookmark.DeviceBookmarkMerger
import `in`.iot.lab.kritique.shared.data.faculty.FacultyDetailRepository
import `in`.iot.lab.kritique.shared.data.faculty.FacultyRepository
import `in`.iot.lab.kritique.shared.data.review.ReviewDraftStore
import `in`.iot.lab.kritique.shared.data.review.ReviewRepository
import `in`.iot.lab.kritique.shared.network.SessionRejectionHandler
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.V2Auth
import `in`.iot.lab.kritique.shared.network.V2ClientConfig
import `in`.iot.lab.kritique.shared.presentation.account.AccountViewModel
import `in`.iot.lab.kritique.shared.presentation.account.SignInViewModel
import `in`.iot.lab.kritique.shared.presentation.bookmark.BookmarksViewModel
import `in`.iot.lab.kritique.shared.presentation.faculty.FacultyDetailViewModel
import `in`.iot.lab.kritique.shared.presentation.faculty.FacultyListViewModel
import `in`.iot.lab.kritique.shared.presentation.review.ReviewFormViewModel
import `in`.iot.lab.kritique.shared.presentation.review.ReviewHistoryViewModel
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
            allowInsecureLoopback = config.allowInsecureLoopback,
        )
    }
    single { V2Auth(tokenProvider = get<TokenProvider>(), onSessionRejected = get<SessionRejectionHandler>()) }
    single { KritiqueDatabase(driver = get()) }
    single { FacultyRepository(client = get()) }
    single { FacultyDetailRepository(faculty = get(), database = get()) }
    single { ReviewRepository(client = get()) }
    single { AccountRepository(client = get()) }
    single { LocalAccountData(database = get()) }
    factory { DeviceBookmarkMerger(faculty = get(), database = get()) }
    factory { BookmarkSessionOpener(tokenProvider = get(), client = get(), database = get(), accounts = get()) }
    // ViewModels are created per screen; the platform's ViewModel store owns their lifetime.
    factory { FacultyListViewModel(repository = get()) }
    factory { FacultyDetailViewModel(detail = get(), reviewRepository = get()) }
    single { ReviewDraftStore(database = get()) }
    factory { ReviewFormViewModel(repository = get(), drafts = get()) }
    factory { ReviewHistoryViewModel(repository = get(), faculty = get()) }
    factory { SignInViewModel(tokenProvider = get(), accounts = get()) }
    factory { AccountViewModel(tokenProvider = get(), accounts = get(), localData = get()) }
    // Only Android has a v1 bookmark list to import, so the importer is optional.
    factory {
        BookmarksViewModel(
            sessions = get(),
            merger = get(),
            detail = get(),
            legacyImporter = getOrNull(),
        )
    }
}

/** Bindings the native app owns. They are the only way the graph reaches Firebase or any other SDK. */
internal fun nativeModule(
    tokenProvider: TokenProvider,
    sessionRejectionHandler: SessionRejectionHandler,
): Module = module {
    single<TokenProvider> { tokenProvider }
    single<SessionRejectionHandler> { sessionRejectionHandler }
}
