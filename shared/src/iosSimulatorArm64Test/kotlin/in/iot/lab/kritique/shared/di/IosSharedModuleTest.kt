package `in`.iot.lab.kritique.shared.di

import `in`.iot.lab.kritique.shared.data.faculty.FacultyRepository
import `in`.iot.lab.kritique.shared.network.SessionRejectionHandler
import `in`.iot.lab.kritique.shared.network.TokenLookup
import `in`.iot.lab.kritique.shared.network.TokenProvider
import `in`.iot.lab.kritique.shared.network.V2Client
import `in`.iot.lab.kritique.shared.storage.KritiqueDatabase
import org.koin.dsl.koinApplication
import kotlin.test.Test
import kotlin.test.assertNotNull

class IosSharedModuleTest {
    // AC-0015-5: the iOS entry point resolves the Darwin client and the native SQLite driver
    // with only fake native bindings.
    @Test
    fun ac0015IosModuleResolvesWithoutFirebase() {
        val config = SharedConfig("https://kritique.example/v2", "3.0.0", "ios", "en-IN")
        val module = iosSharedModule(
            config = config,
            tokenProvider = TokenProvider { _, _ -> TokenLookup.SignedOut },
            sessionRejectionHandler = SessionRejectionHandler {},
        )
        val app = koinApplication { modules(module) }
        try {
            assertNotNull(app.koin.get<V2Client>())
            assertNotNull(app.koin.get<KritiqueDatabase>())
            assertNotNull(app.koin.get<FacultyRepository>())
        } finally {
            app.close()
        }
    }
}
