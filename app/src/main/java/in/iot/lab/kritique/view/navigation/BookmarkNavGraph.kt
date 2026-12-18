package `in`.iot.lab.kritique.view.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import `in`.iot.lab.kritique.shared.presentation.bookmark.BookmarksViewModel
import `in`.iot.lab.kritique.view.screens.BookmarkScreen
import `in`.iot.lab.kritique.view.screens.SharedBookmarkScreen

const val BOOKMARK_ROUTE = "bookmark_route"

/** [sharedViewModel] is set when the build uses shared v2 state (spec 0020); otherwise the v1 screen shows. */
fun NavGraphBuilder.bookmarkNavGraph(
    onExploreClick: () -> Unit,
    onFacultyClick: (String) -> Unit,
    sharedViewModel: BookmarksViewModel? = null,
) {
    composable(BOOKMARK_ROUTE) {
        if (sharedViewModel != null) {
            SharedBookmarkScreen(
                viewModel = sharedViewModel,
                onExploreClick = onExploreClick,
                onFacultyClick = onFacultyClick
            )
        } else {
            BookmarkScreen(
                onExploreClick = onExploreClick,
                onFacultyClick = onFacultyClick
            )
        }
    }
}
