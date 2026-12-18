package `in`.iot.lab.kritique.shared.data.faculty

import `in`.iot.lab.kritique.shared.domain.faculty.Faculty
import `in`.iot.lab.kritique.shared.domain.faculty.FacultyPage
import `in`.iot.lab.kritique.shared.network.AppError
import `in`.iot.lab.kritique.shared.network.V2Result
import `in`.iot.lab.kritique.shared.network.openApiErrorExample
import `in`.iot.lab.kritique.shared.network.withMockV2Client
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

class FacultyRepositoryTest {
    @Test
    fun ac0013_1_decodesProtectedListAndOmittedOptionalFields() = runTest {
        withMockV2Client(handler = { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("https://kritique.example/v2/faculty?limit=20", request.url.toString())
            assertEquals("Bearer fixture-token", request.headers[HttpHeaders.Authorization])
            respond(facultyPageExample, headers = facultyJsonHeaders)
        }) { client ->
            val page = assertIs<V2Result.Success<FacultyPage>>(FacultyRepository(client).listFaculty()).value
            assertEquals("demo-next", page.nextCursor)
            val faculty = page.items.single()
            assertEquals("demo-faculty", faculty.id)
            assertEquals("Demo Faculty", faculty.name)
            assertEquals("Mathematics", faculty.department)
            assertNull(faculty.photoUrl)
            assertEquals(6.0, faculty.experience)
            assertEquals(4.5, faculty.avgRating)
            assertEquals(2L, faculty.totalRatings)
            assertNull(faculty.criteriaAverages)
        }
    }

    @Test
    fun ac0013_1_searchPreservesOpaqueCursorAndEncodedQuery() = runTest {
        val query = "Dr. A+B / & 学"
        val cursor = "cursor+/=?&#"
        withMockV2Client(handler = { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("https://kritique.example/v2/faculty/search", request.url.toString().substringBefore('?'))
            assertEquals("Bearer fixture-token", request.headers[HttpHeaders.Authorization])
            assertEquals(query, request.url.parameters["q"])
            assertEquals(cursor, request.url.parameters["cursor"])
            assertEquals("50", request.url.parameters["limit"])
            respond("""{"items":[],"nextCursor":null}""", headers = facultyJsonHeaders)
        }) { client ->
            val result = FacultyRepository(client).searchFaculty(query, limit = 50, cursor = cursor)
            val page = assertIs<V2Result.Success<FacultyPage>>(result).value
            assertEquals(emptyList(), page.items)
            assertNull(page.nextCursor)
        }
    }

    @Test
    fun ac0013_2_mapsFacultyDetailWithPartialAveragesAndNullableFields() = runTest {
        val id = "dept/faculty?#%"
        val response = """
            {
              "id": "$id",
              "name": "Demo Faculty",
              "department": null,
              "photoUrl": "https://example.invalid/photo",
              "avgRating": 4.25,
              "totalRatings": 2147483648,
              "criteriaAverages": {"teaching": 4.75, "attendance": 3.5, "future": 5},
              "additionalResponseField": "ignored"
            }
        """.trimIndent()

        withMockV2Client(handler = { request ->
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("https://kritique.example/v2/faculty/dept%2Ffaculty%3F%23%25", request.url.toString())
            assertEquals("Bearer fixture-token", request.headers[HttpHeaders.Authorization])
            respond(response, headers = facultyJsonHeaders)
        }) { client ->
            val faculty = assertIs<V2Result.Success<Faculty>>(FacultyRepository(client).getFaculty(id)).value
            assertEquals(id, faculty.id)
            assertEquals("Demo Faculty", faculty.name)
            assertNull(faculty.department)
            assertEquals("https://example.invalid/photo", faculty.photoUrl)
            assertNull(faculty.experience)
            assertEquals(4.25, faculty.avgRating)
            assertEquals(2147483648L, faculty.totalRatings)
            val averages = requireNotNull(faculty.criteriaAverages)
            assertEquals(4.75, averages.teaching)
            assertEquals(3.5, averages.attendance)
            assertNull(averages.grading)
            assertNull(averages.approachability)
        }
    }

    @Test
    fun ac0013_2_preservesTransportErrorsAndSanitizesMalformedFaculty() = runTest {
        val privateMessage = "synthetic-private-backend-message"
        val faults = listOf(
            HttpStatusCode.NotFound to openApiErrorExample("NOT_FOUND", privateMessage),
            HttpStatusCode.OK to """{"name":"$privateMessage"}""",
        )
        for ((status, response) in faults) {
            withMockV2Client(handler = {
                respond(response, status, facultyJsonHeaders)
            }) { client ->
                val error = assertIs<V2Result.Failure>(FacultyRepository(client).getFaculty("demo-faculty")).error
                if (status == HttpStatusCode.NotFound) {
                    assertEquals(AppError.NotFound, error)
                } else {
                    val unknown = assertIs<AppError.Unknown>(error)
                    assertFalse(unknown.cause.stackTraceToString().contains(privateMessage))
                }
            }
        }
    }
}

internal val facultyJsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

// The listFaculty firstPage response example from Kritique-Backend openapi/v2.yaml.
internal val facultyPageExample = """
    {
      "items":[{
        "id":"demo-faculty",
        "name":"Demo Faculty",
        "department":"Mathematics",
        "photoUrl":null,
        "experience":6,
        "avgRating":4.5,
        "totalRatings":2
      }],
      "nextCursor":"demo-next"
    }
""".trimIndent()
