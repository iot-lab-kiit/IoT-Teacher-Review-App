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
import `in`.iot.lab.kritique.shared.network.TokenLookup
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.V2Auth
import `in`.iot.lab.kritique.shared.network.V2Client
import `in`.iot.lab.kritique.shared.network.V2ClientConfig
import `in`.iot.lab.kritique.shared.network.createV2Client
import `in`.iot.lab.kritique.shared.presentation.account.AccountViewModel
import `in`.iot.lab.kritique.shared.presentation.account.SignInViewModel
import `in`.iot.lab.kritique.shared.presentation.bookmark.BookmarksViewModel
import `in`.iot.lab.kritique.shared.presentation.faculty.FacultyDetailViewModel
import `in`.iot.lab.kritique.shared.presentation.faculty.FacultyListViewModel
import `in`.iot.lab.kritique.shared.presentation.review.ReviewFormViewModel
import `in`.iot.lab.kritique.shared.presentation.review.ReviewHistoryViewModel
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import `in`.iot.lab.kritique.shared.storage.withTemporaryStorageDatabase
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.core.Koin
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

@OptIn(ExperimentalCoroutinesApi::class)
class SharedGraphTest {
    private val config = SharedConfig(
        baseUrl = "https://kritique.example/v2",
        appVersion = "3.0.0",
        platform = "android",
        language = "en-IN",
    )
    private val tokenProvider = TokenProvider { _, _ -> TokenLookup.SignedOut }
    private val rejectionHandler = SessionRejectionHandler {}

    // AC-0015-1: every binding resolves with fakes only, so no Firebase or Google credentials are involved.
    @Test
    fun ac_0015_1_resolves_every_binding_without_firebase() = withGraph { koin ->
        koin.get<V2ClientConfig>()
        koin.get<V2Auth>()
        koin.get<V2Client>()
        koin.get<KritiqueDatabase>()
        koin.get<FacultyRepository>()
        koin.get<FacultyDetailRepository>()
        koin.get<ReviewRepository>()
        koin.get<AccountRepository>()
        koin.get<FacultyListViewModel>()
        koin.get<FacultyDetailViewModel>()
        koin.get<ReviewDraftStore>()
        koin.get<ReviewFormViewModel>()
        koin.get<ReviewHistoryViewModel>()
        koin.get<DeviceBookmarkMerger>()
        koin.get<BookmarkSessionOpener>()
        koin.get<LocalAccountData>()
        koin.get<SignInViewModel>()
        // These ViewModels start loading on creation; the test dispatcher never runs that work.
        Dispatchers.setMain(StandardTestDispatcher())
        try {
            koin.get<BookmarksViewModel>()
            koin.get<AccountViewModel>()
        } finally {
            Dispatchers.resetMain()
        }
    }

    // AC-0015-2: the native token provider and rejection handler are the only ones the transport sees.
    @Test
    fun ac_0015_2_transport_uses_the_native_token_provider() = withGraph { koin ->
        val auth = koin.get<V2Auth>()
        assertSame(tokenProvider, auth.tokenProvider)
        assertSame(rejectionHandler, auth.onSessionRejected)
        assertSame(koin.get<TokenProvider>(), koin.get<TokenProvider>())
    }

    // AC-0015-3: the build config reaches the transport unchanged and debug logging is opt-in.
    @Test
    fun ac_0015_3_maps_the_shared_config_to_the_transport() = withGraph { koin ->
        val transport = koin.get<V2ClientConfig>()
        assertEquals("https://kritique.example/v2", transport.baseUrl)
        assertEquals("3.0.0", transport.appVersion)
        assertEquals("android", transport.platform)
        assertEquals("en-IN", transport.language)
        assertEquals(false, transport.debug)
    }

    // AC-0015-4: stores and repositories are singletons, so screens share one database and cache.
    @Test
    fun ac_0015_4_shares_one_instance_of_each_singleton() = withGraph { koin ->
        assertSame(koin.get<KritiqueDatabase>(), koin.get<KritiqueDatabase>())
        assertSame(koin.get<FacultyRepository>(), koin.get<FacultyRepository>())
        assertSame(koin.get<V2Client>(), koin.get<V2Client>())
    }

    private fun withGraph(block: (Koin) -> Unit) = withTemporaryStorageDatabase { openDriver ->
        val platform = module {
            single { openDriver() }
            single<V2Client> {
                createV2Client(MockEngine, get<V2ClientConfig>(), get<V2Auth>()) {
                    addHandler { respondOk() }
                }
            }
        }
        val app = koinApplication {
            modules(
                commonModule(config),
                nativeModule(tokenProvider, rejectionHandler),
                platform,
            )
        }
        try {
            block(app.koin)
        } finally {
            app.close()
        }
    }
}
