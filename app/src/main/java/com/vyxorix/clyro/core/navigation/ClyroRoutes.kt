package com.vyxorix.clyro.core.navigation

import com.vyxorix.clyro.core.ui.ClyroIcons
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.graphics.vector.ImageVector
import com.vyxorix.clyro.domain.model.ContentType
import kotlinx.serialization.Serializable

/**
 * Type-safe Navigation Compose routes for CLYRO.
 */
sealed interface ClyroRoute {
    @Serializable
    data object Home : ClyroRoute

    @Serializable
    data object Clipboard : ClyroRoute

    @Serializable
    data object Collections : ClyroRoute

    @Serializable
    data object Tools : ClyroRoute

    @Serializable
    data object Search : ClyroRoute

    @Serializable
    data object Settings : ClyroRoute

    @Serializable
    data object Vault : ClyroRoute

    @Serializable
    data class NoteEditor(
        val itemId: String? = null,
        val initialContentType: String = ContentType.NOTE.name,
        val initialCollectionId: String? = null
    ) : ClyroRoute
}

/**
 * Top-level destinations shown in the primary bottom navigation bar.
 */
enum class TopLevelDestination(
    val route: ClyroRoute,
    val label: String,
    val icon: ImageVector,
    val contentDescription: String
) {
    HOME(
        route = ClyroRoute.Home,
        label = "Home",
        icon = Icons.Outlined.Home,
        contentDescription = "Home dashboard"
    ),
    CLIPBOARD(
        route = ClyroRoute.Clipboard,
        label = "Clipboard",
        icon = ClyroIcons.ContentPaste,
        contentDescription = "Clipboard workspace"
    ),
    COLLECTIONS(
        route = ClyroRoute.Collections,
        label = "Collections",
        icon = ClyroIcons.Folder,
        contentDescription = "Collections and folders"
    ),
    TOOLS(
        route = ClyroRoute.Tools,
        label = "Tools",
        icon = Icons.Outlined.Build,
        contentDescription = "Text toolkit"
    ),
    SEARCH(
        route = ClyroRoute.Search,
        label = "Search",
        icon = Icons.Outlined.Search,
        contentDescription = "Universal search"
    )
}
