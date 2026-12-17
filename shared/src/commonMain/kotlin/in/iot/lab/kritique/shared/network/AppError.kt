package `in`.iot.lab.kritique.shared.network

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal sealed interface AppError {
    data object Offline : AppError
    data object Unauthorized : AppError
    data object Forbidden : AppError
    data object NotFound : AppError
    data class Conflict(val code: String) : AppError
    data class Validation(val fields: Map<String, String>) : AppError
    data class RateLimited(val retryAfterSec: Int?) : AppError
    data object UpdateRequired : AppError
    data class Server(val requestId: String?) : AppError
    data class Unknown(val cause: Throwable) : AppError
}

internal val transportJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

internal fun mapHttpError(
    status: Int,
    body: String?,
    requestId: String?,
    retryAfter: String?
): AppError = when (status) {
    HttpStatusCode.BadRequest.value, HttpStatusCode.UnprocessableEntity.value -> {
        AppError.Validation(parseError(body).validationFields())
    }

    HttpStatusCode.Unauthorized.value -> AppError.Unauthorized
    HttpStatusCode.Forbidden.value -> AppError.Forbidden
    HttpStatusCode.NotFound.value -> AppError.NotFound
    HttpStatusCode.Conflict.value -> {
        parseError(body)?.get("code").machineCode()?.let { AppError.Conflict(it) }
            ?: AppError.Unknown(IllegalStateException("Missing or invalid HTTP conflict code"))
    }

    HttpStatusCode.UpgradeRequired.value -> AppError.UpdateRequired
    HttpStatusCode.TooManyRequests.value -> AppError.RateLimited(parseRetryAfter(retryAfter))
    in HttpStatusCode.InternalServerError.value..LAST_SERVER_ERROR_STATUS -> {
        AppError.Server(requestId?.takeIf(String::isNotBlank) ?: parseError(body)?.get("requestId").nonBlankString())
    }

    else -> AppError.Unknown(IllegalStateException("Unmapped HTTP status: $status"))
}

private const val LAST_SERVER_ERROR_STATUS = 599
private val machineCodePattern = Regex("[A-Z][A-Z0-9_]*")
private val retryAfterPattern = Regex("[0-9]+")

internal fun isUnauthorizedEnvelope(body: String): Boolean =
    parseError(body)?.get("code").nonBlankString() == "UNAUTHORIZED"

private fun parseError(body: String?): JsonObject? = body?.let {
    try {
        val envelope = transportJson.parseToJsonElement(it) as? JsonObject
        envelope?.get("error") as? JsonObject
    } catch (_: SerializationException) {
        null
    }
}

private fun JsonObject?.validationFields(): Map<String, String> {
    val fields = this?.get("fields") as? JsonObject
    return fields?.mapValues { (_, value) -> value.machineCode() ?: return emptyMap() }.orEmpty()
}

private fun JsonElement?.nonBlankString(): String? = (this as? JsonPrimitive)
    ?.takeIf(JsonPrimitive::isString)
    ?.content
    ?.takeIf(String::isNotBlank)

private fun JsonElement?.machineCode(): String? = nonBlankString()?.takeIf(machineCodePattern::matches)

private fun parseRetryAfter(value: String?): Int? = value?.trim()
    ?.takeIf(retryAfterPattern::matches)
    ?.toIntOrNull()
