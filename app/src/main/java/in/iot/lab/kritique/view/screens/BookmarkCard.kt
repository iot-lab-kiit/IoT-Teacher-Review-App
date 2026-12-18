package `in`.iot.lab.kritique.view.screens

/** What one bookmark card shows. Both the v1 and the shared bookmark screens fill it. */
data class BookmarkCard(
    val id: String,
    val name: String,
    val photoUrl: String,
    val experience: Double?,
    val avgRating: Double,
    val totalRating: Int,
)
