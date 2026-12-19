package `in`.iot.lab.kritique

import android.app.Application
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.HiltAndroidApp
import `in`.iot.lab.kritique.auth.AndroidFirebaseSessionOwner
import `in`.iot.lab.kritique.shared.di.SharedConfig
import `in`.iot.lab.kritique.shared.di.androidSharedModule
import `in`.iot.lab.kritique.shared.network.SessionRejectionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.context.startKoin
import org.koin.dsl.module
import java.util.Locale

@HiltAndroidApp
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Hilt still serves the v1 screens. The shared graph starts only for v2 builds (spec 0019).
        if (BuildConfig.USE_SHARED_V2) startSharedGraph()
    }

    private fun startSharedGraph() {
        val sessionOwner = AndroidFirebaseSessionOwner(FirebaseAuth.getInstance())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val config = SharedConfig(
            baseUrl = BuildConfig.V2_BASE_URL,
            appVersion = BuildConfig.VERSION_NAME,
            platform = "android",
            language = Locale.getDefault().toLanguageTag(),
            debug = BuildConfig.DEBUG,
            allowInsecureLoopback = BuildConfig.DEBUG,
        )
        startKoin {
            modules(
                androidSharedModule(
                    context = this@App,
                    config = config,
                    tokenProvider = sessionOwner.tokenProvider,
                    sessionRejectionHandler = SessionRejectionHandler { session ->
                        scope.launch { sessionOwner.rejectIfCurrent(session) }
                    },
                ),
                // Sign-in and sign-out go through the same owner as token lookups (spec 0023).
                module { single { sessionOwner } },
            )
        }
    }
}
