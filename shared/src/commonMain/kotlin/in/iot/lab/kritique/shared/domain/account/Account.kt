package `in`.iot.lab.kritique.shared.domain.account

internal data class Account(
    val id: String,
    val name: String,
    val anonName: String,
    val email: String,
    val photoUrl: String?,
    val universitySlug: String,
    val termsVersion: String?,
    val termsAcceptedAt: String?,
    val termsAcceptanceRequired: Boolean,
)
