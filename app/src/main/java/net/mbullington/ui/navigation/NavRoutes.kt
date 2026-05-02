package net.mbullington.ui.navigation

import kotlinx.serialization.Serializable

sealed interface NavRoute {
    @Serializable
    data object Setup : NavRoute

    @Serializable
    data object Home : NavRoute

    @Serializable
    data object Movies : NavRoute

    @Serializable
    data object Shows : NavRoute

    @Serializable
    data class ShowDetail(val showUri: String) : NavRoute

    @Serializable
    data class Player(
        val uri: String,
        val title: String,
        val resumePositionMs: Long = 0,
        val subtitleSearchQuery: String = title
    ) : NavRoute
}
