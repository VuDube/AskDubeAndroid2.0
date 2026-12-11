package com.askdube.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

enum class TopLevelDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home),
    CHAT("Chat", Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    MATTERS("Matters", Icons.Filled.Gavel, Icons.Outlined.Gavel),
    LIBRARY("Library", Icons.Filled.Folder, Icons.Outlined.Folder),
    MORE("More", Icons.Filled.Menu, Icons.Outlined.Menu)
}

sealed interface AskDubeRoute {
    @Serializable data object Home : AskDubeRoute
    @Serializable data object Chat : AskDubeRoute
    @Serializable data object Matters : AskDubeRoute
    @Serializable data object Library : AskDubeRoute
    @Serializable data object More : AskDubeRoute

    @Serializable data class MatterDetail(val matterId: String) : AskDubeRoute
    @Serializable data object GlobalSearch : AskDubeRoute
    @Serializable data object Research : AskDubeRoute
    @Serializable data object Forensics : AskDubeRoute
    @Serializable data object Drafting : AskDubeRoute
    @Serializable data object Workflows : AskDubeRoute
    @Serializable data object Reports : AskDubeRoute
    @Serializable data object CloudConnections : AskDubeRoute
    @Serializable data object ModelManagement : AskDubeRoute
    @Serializable data object Settings : AskDubeRoute
    @Serializable data object HelpAndDiagnostics : AskDubeRoute
}
