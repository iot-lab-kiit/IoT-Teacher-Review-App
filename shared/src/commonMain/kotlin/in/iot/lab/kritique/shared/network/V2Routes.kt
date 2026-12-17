package `in`.iot.lab.kritique.shared.network

import io.ktor.http.HttpMethod

// Operation-level security overrides in Kritique-Backend/openapi/v2.yaml.
internal fun isPublicV2Operation(method: HttpMethod, path: List<String>): Boolean =
    method == HttpMethod.Get && path in publicPaths

private val publicPaths = setOf(listOf("healthz"), listOf("readyz"), listOf("v2", "universities"))

// Emit only constants from the contract, including when a caller supplies an unknown path.
internal fun v2RouteTemplate(path: List<String>): String = routeTemplates.firstOrNull { (segments, _) ->
    segments.size == path.size && segments.zip(path).all { (template, actual) ->
        template.startsWith('{') || template == actual
    }
}?.second ?: "/{unrecognized}"

private val routeTemplates = listOf(
    "/healthz",
    "/readyz",
    "/v2/universities",
    "/v2/me",
    "/v2/me/terms",
    "/v2/faculty",
    "/v2/faculty/search",
    "/v2/faculty/{facultyId}",
    "/v2/faculty/{facultyId}/reactions",
    "/v2/faculty/{facultyId}/reviews",
    "/v2/reviews",
    "/v2/reviews/{reviewId}",
    "/v2/me/reviews",
    "/v2/reviews/{reviewId}/vote",
    "/v2/me/bookmarks",
    "/v2/me/bookmarks/{facultyId}",
    "/v2/reviews/{reviewId}/replies",
    "/v2/replies/{replyId}",
    "/v2/reports",
    "/v2/blocks/{userId}",
    "/v2/feedback",
    "/v2/me/devices",
).map { it.drop(1).split('/') to it }

internal fun safeV2Method(method: HttpMethod): String =
    if (method in contractMethods) method.value else "OTHER"

private val contractMethods = setOf(
    HttpMethod.Get,
    HttpMethod.Post,
    HttpMethod.Put,
    HttpMethod.Patch,
    HttpMethod.Delete,
)
