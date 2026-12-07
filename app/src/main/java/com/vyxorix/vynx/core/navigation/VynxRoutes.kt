package com.vyxorix.vynx.core.navigation

import com.vyxorix.vynx.core.ui.VynxIcons
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.graphics.vector.ImageVector
import com.vyxorix.vynx.domain.model.ContentType
import kotlinx.serialization.Serializable

/**
 * Type-safe Navigation Compose routes for VYNX.
 */
sealed interface VynxRoute {
    @Serializable
    data object Home : VynxRoute

    @Serializable
    data object Clipboard : VynxRoute

    @Serializable
    data object Collections : VynxRoute

    @Serializable
    data object Tools : VynxRoute

    @Serializable
    data object Search : VynxRoute

    @Serializable
    data object Settings : VynxRoute

    @Serializable
    data object Vault : VynxRoute

    @Serializable
    data class NoteEditor(
        val itemId: String? = null,
        val initialContentType: String = ContentType.NOTE.name,
        val initialCollectionId: String? = null
    ) : VynxRoute
}

/**
 * Top-level destinations shown in the primary bottom navigation bar.
 */
enum class TopLevelDestination(
    val route: VynxRoute,
    val label: String,
    val icon: ImageVector,
    val contentDescription: String
) {
    HOME(
        route = VynxRoute.Home,
        label = "Home",
        icon = Icons.Outlined.Home,
        contentDescription = "Home dashboard"
    ),
    CLIPBOARD(
        route = VynxRoute.Clipboard,
        label = "Clipboard",
        icon = VynxIcons.ContentPaste,
        contentDescription = "Clipboard workspace"
    ),
    COLLECTIONS(
        route = VynxRoute.Collections,
        label = "Collections",
        icon = VynxIcons.Folder,
        contentDescription = "Collections and folders"
    ),
    TOOLS(
        route = VynxRoute.Tools,
        label = "Tools",
        icon = Icons.Outlined.Build,
        contentDescription = "Text toolkit"
    ),
    SEARCH(
        route = VynxRoute.Search,
        label = "Search",
        icon = Icons.Outlined.Search,
        contentDescription = "Universal search"
    )
}
