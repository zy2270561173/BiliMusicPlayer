package com.bilimusic.player.ui

sealed class Screen {
    data object Home : Screen()
    data object Search : Screen()
    data object Library : Screen()
    data object Player : Screen()
    data object Settings : Screen()
    data class Collection(val listId: String, val title: String) : Screen()
}
