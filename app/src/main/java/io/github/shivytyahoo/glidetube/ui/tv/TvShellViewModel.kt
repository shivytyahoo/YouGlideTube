package io.github.shivytyahoo.glidetube.ui.tv

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.NavigationVisibility
import io.github.shivytyahoo.glidetube.ui.tv.navigation.TvNavigation
import io.github.shivytyahoo.glidetube.ui.tv.navigation.tvNavigation
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** The TV shell's tabs, read from the same navigation settings the phone's bar uses. */
@HiltViewModel
class TvShellViewModel
    @Inject
    constructor(
        preferences: PlayerPreferences,
    ) : ViewModel() {
        val navigation: StateFlow<TvNavigation?> =
            combine(
                preferences.navTabOrder,
                preferences.defaultNavTabIndex,
                preferences.homeNavigationEnabled,
                preferences.musicNavigationEnabled,
                preferences.effectiveShortsNavigationEnabled,
            ) { order, defaultTabId, home, music, shorts ->
                tvNavigation(
                    order,
                    defaultTabId,
                    NavigationVisibility(home = home, shorts = shorts, music = music),
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    }
