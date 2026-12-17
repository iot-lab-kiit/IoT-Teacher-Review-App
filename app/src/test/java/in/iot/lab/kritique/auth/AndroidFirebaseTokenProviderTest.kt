package `in`.iot.lab.kritique.auth

import `in`.iot.lab.kritique.shared.network.TokenLookup
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.IOException

class AndroidFirebaseTokenProviderTest {
    @Test
    fun signedOutLookupDoesNotReturnCredentials() = runTest {
        val provider = AndroidFirebaseTokenProvider(currentAccount = { null })
        assertSame(TokenLookup.SignedOut, provider.idToken(forceRefresh = false, expectedSession = null))
    }

    @Test
    fun refreshesOnlyBelowTheFiveMinuteBoundaryOrWhenForced() = runTest {
        val account = FakeAccount { force ->
            FirebaseToken(if (force) "refreshed" else "ordinary", FRESH_UNTIL)
        }
        var now = INITIAL_TIME
        val provider = AndroidFirebaseTokenProvider({ account }, { now })
        val initial = provider.idToken(false, null) as TokenLookup.Available
        assertEquals("ordinary", initial.token)

        now += 1
        val nearExpiry = provider.idToken(false, initial.session) as TokenLookup.Available
        val forced = provider.idToken(true, initial.session) as TokenLookup.Available
        assertEquals("refreshed", nearExpiry.token)
        assertEquals("refreshed", forced.token)
        assertSame(initial.session, forced.session)
        assertEquals(listOf(false, false, true, true), account.refreshFlags)
    }

    @Test
    fun replacementSignInCannotRefreshOrRejectTheOldSession() = runTest {
        val first = FakeAccount { FirebaseToken("first", Long.MAX_VALUE) }
        val replacement = FakeAccount { FirebaseToken("replacement", Long.MAX_VALUE) }
        var active = first
        val provider = AndroidFirebaseTokenProvider({ active })
        val old = provider.idToken(false, null) as TokenLookup.Available
        active = replacement

        assertSame(TokenLookup.SignedOut, provider.idToken(true, old.session))
        assertEquals(emptyList<Boolean>(), replacement.refreshFlags)
        val next = provider.idToken(false, null) as TokenLookup.Available
        assertNotSame(old.session, next.session)
        val rejected = mutableListOf<String>()
        provider.rejectIfCurrent(old.session) { rejected += "old" }
        provider.rejectIfCurrent(next.session) { rejected += "current" }
        assertEquals(listOf("current"), rejected)
    }

    @Test
    fun newSignInGenerationIsRecognizedWhenTheSdkReusesTheAccountObject() = runTest {
        val account = FakeAccount { FirebaseToken("token", Long.MAX_VALUE) }
        val provider = AndroidFirebaseTokenProvider({ account })
        val initial = provider.idToken(false, null) as TokenLookup.Available
        account.identity = Any()

        assertSame(TokenLookup.SignedOut, provider.idToken(true, initial.session))
        assertEquals(listOf(false), account.refreshFlags)
        val replacement = provider.idToken(false, null) as TokenLookup.Available
        assertNotSame(initial.session, replacement.session)
    }

    @Test
    fun accountSwitchDuringLookupDiscardsTokenWithoutRefreshing() = runTest {
        val previousResult = CompletableDeferred<FirebaseToken>()
        val started = CompletableDeferred<Unit>()
        val first = FakeAccount {
            started.complete(Unit)
            previousResult.await()
        }
        var active = first
        val provider = AndroidFirebaseTokenProvider({ active }, { INITIAL_TIME })
        val pending = async { provider.idToken(false, null) }
        started.await()
        val replacement = FakeAccount { error("Replacement account must not be refreshed") }
        active = replacement
        previousResult.complete(FirebaseToken("stale", NEAR_EXPIRY))

        assertSame(TokenLookup.SignedOut, pending.await())
        assertEquals(listOf(false), first.refreshFlags)
        assertEquals(emptyList<Boolean>(), replacement.refreshFlags)
    }

    @Test
    fun transientFailuresReturnTypedOutcomes() = runTest {
        val offline = FakeAccount { throw IOException("synthetic-private-message") }
        val unavailable = FakeAccount { error("synthetic-private-message") }
        var active = offline
        val provider = AndroidFirebaseTokenProvider({ active })
        assertSame(TokenLookup.Offline, provider.idToken(false, null))
        active = unavailable
        assertSame(TokenLookup.Unavailable, provider.idToken(false, null))
    }

    @Test
    fun cancelledLookupDoesNotReturnCredentialsOrRetry() = runTest {
        val started = CompletableDeferred<Unit>()
        val pendingToken = CompletableDeferred<FirebaseToken>()
        val account = FakeAccount {
            started.complete(Unit)
            pendingToken.await()
        }
        val provider = AndroidFirebaseTokenProvider({ account })
        var returned = false
        val request = async {
            provider.idToken(false, null)
            returned = true
        }
        started.await()
        request.cancelAndJoin()
        assertFalse(returned)
        assertEquals(listOf(false), account.refreshFlags)
    }

    private class FakeAccount(
        private val fetch: suspend (Boolean) -> FirebaseToken,
    ) : FirebaseTokenAccount {
        override var identity = Any()
        val refreshFlags = mutableListOf<Boolean>()

        override suspend fun idToken(forceRefresh: Boolean): FirebaseToken {
            refreshFlags += forceRefresh
            return fetch(forceRefresh)
        }
    }
}

private const val INITIAL_TIME = 1_000L
private const val FRESH_UNTIL = 1_300L
private const val NEAR_EXPIRY = 1_200L
