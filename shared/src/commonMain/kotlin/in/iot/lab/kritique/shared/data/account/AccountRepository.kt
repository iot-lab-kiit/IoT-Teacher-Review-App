package `in`.iot.lab.kritique.shared.data.account

import `in`.iot.lab.kritique.shared.domain.account.Account
import `in`.iot.lab.kritique.shared.network.TokenSession
import `in`.iot.lab.kritique.shared.network.V2Client
import `in`.iot.lab.kritique.shared.network.V2Result
import io.ktor.http.HttpMethod
import kotlinx.serialization.Serializable

internal class AccountRepository(private val client: V2Client) {
    suspend fun getMe(): V2Result<Account> = readAccount(HttpMethod.Get)

    /** Idempotent: creates the account on first sign-in (201) and returns it on repeat calls (200). */
    suspend fun ensureMe(): V2Result<Account> = readAccount(HttpMethod.Put)

    /** [ensureMe] bound to [session]: Unauthorized without a send if another sign-in replaced it. */
    suspend fun ensureMe(session: TokenSession): V2Result<Account> =
        when (val result = client.forSession(session).requestResource<AccountDto>(HttpMethod.Put, mePath)) {
            is V2Result.Success -> V2Result.Success(result.value.toDomain())
            is V2Result.Failure -> result
        }

    /**
     * Deletes the account of [session] only. If another sign-in has replaced it, the request is
     * not sent and the result is Unauthorized, so a stale confirmation can't delete a new account.
     */
    suspend fun deleteMe(session: TokenSession): V2Result<Unit> =
        client.forSession(session).requestNoContent(HttpMethod.Delete, mePath)

    private suspend fun readAccount(method: HttpMethod): V2Result<Account> =
        when (val result = client.requestResource<AccountDto>(method, mePath)) {
            is V2Result.Success -> V2Result.Success(result.value.toDomain())
            is V2Result.Failure -> result
        }

    private companion object {
        val mePath = listOf("v2", "me")
    }
}

@Serializable
private data class AccountDto(
    val id: String,
    val name: String,
    val anonName: String,
    val email: String,
    val photoUrl: String?,
    val universitySlug: String,
    val termsVersion: String?,
    val termsAcceptedAt: String?,
    val termsAcceptanceRequired: Boolean,
) {
    fun toDomain() = Account(
        id,
        name,
        anonName,
        email,
        photoUrl,
        universitySlug,
        termsVersion,
        termsAcceptedAt,
        termsAcceptanceRequired,
    )
}
