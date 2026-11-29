package dev.goodwy.rphone.view.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object NavBarVisibilityState {
    var hideForOnboarding by mutableStateOf(false)
    var hideForSelectionMode by mutableStateOf(false)
    var hideForSettingsEntry by mutableStateOf(false)
    var hideForSearchResult by mutableStateOf(false)
}
