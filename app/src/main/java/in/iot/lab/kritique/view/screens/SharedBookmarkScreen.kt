package `in`.iot.lab.kritique.view.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import `in`.iot.lab.kritique.shared.presentation.ScreenError
import `in`.iot.lab.kritique.shared.presentation.bookmark.BookmarksViewModel
import org.koin.mp.KoinPlatform

/** The shared bookmark ViewModel for the current sign-in, owned by the home destination (spec 0020). */
@Composable
fun sharedBookmarksViewModel(): BookmarksViewModel =
    viewModel { KoinPlatform.getKoin().get<BookmarksViewModel>() }

@Composable
fun SharedBookmarkScreen(
    viewModel: BookmarksViewModel,
    onExploreClick: () -> Unit,
    onFacultyClick: (String) -> Unit,
) {
    val state by viewModel.state.collectAsState()
    // A bookmark shows once its details have loaded, from storage or v2.
    val cards = state.items.mapNotNull { item ->
        item.faculty?.let {
            BookmarkCard(
                id = it.id,
                name = it.name,
                photoUrl = it.photoUrl.orEmpty(),
                experience = it.experience,
                avgRating = it.avgRating,
                totalRating = it.totalRatings.toInt(),
            )
        }
    }
    BookmarkContent(
        cards = cards,
        onExploreClick = onExploreClick,
        onFacultyClick = onFacultyClick,
        onRemove = viewModel::remove,
        isLoading = state.isLoading,
        banner = state.error?.let { error -> { ErrorBanner(error, onRetry = viewModel::retry) } },
    )
}

@Composable
private fun ErrorBanner(error: ScreenError, onRetry: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = error.message(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) { Text("Retry") }
    }
}

private fun ScreenError.message(): String = when (this) {
    ScreenError.Offline -> "You're offline. Bookmarks may be out of date."
    ScreenError.SignedOut -> "Sign in again to see your bookmarks."
    else -> "Couldn't update your bookmarks."
}
