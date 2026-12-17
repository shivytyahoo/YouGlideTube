package io.github.shivytyahoo.glidetube.ui.screens.settings.index

import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingAvailability
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingEntry
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingsDestination

internal object PlayerAppearanceIndex {
    // NotOnTv rows are portrait/touch-only (portrait seek bar, swipes, gesture overlay,
    // video mini-player, lock-screen lyrics) or buttons the TV bar does not carry.
    // Fullscreen seek-bar width, slider style, scrub preview and frame-step buttons are
    // wired into the TV player; the music mini-player look is shared with TV.
    private val page = SettingsDestination.PLAYER_APPEARANCE

    private fun entry(
        key: String,
        title: Int,
        summary: Int? = null,
        section: Int,
        revealVia: String? = null,
        availability: SettingAvailability = SettingAvailability.Always,
    ) = SettingEntry(
        key = "player_appearance.$key",
        title = title,
        summary = summary,
        section = section,
        revealVia = revealVia,
        destination = page,
        availability = availability,
    )

    val sliderStyle =
        entry(
            "slider_style",
            R.string.player_appearance_style_title,
            R.string.player_appearance_style_subtitle,
            R.string.settings_section_seek_bar,
        )
    val portraitWidth =
        entry(
            "portrait_width",
            R.string.player_portrait_seekbar_width_title,
            section = R.string.settings_section_seek_bar,
            availability = SettingAvailability.NotOnTv,
        )
    val portraitCustom =
        entry(
            "portrait_custom",
            R.string.settings_seekbar_custom_width,
            section = R.string.settings_section_seek_bar,
            revealVia = "player_appearance.portrait_width",
            availability = SettingAvailability.NotOnTv,
        )
    val fullscreenWidth =
        entry("fullscreen_width", R.string.player_fullscreen_seekbar_width_title, section = R.string.settings_section_seek_bar)
    val fullscreenCustom =
        entry(
            "fullscreen_custom",
            R.string.settings_seekbar_custom_width,
            section = R.string.settings_section_seek_bar,
            revealVia = "player_appearance.fullscreen_width",
        )
    val scrubPreview =
        entry(
            "scrub_preview",
            R.string.player_appearance_scrub_preview_title,
            R.string.player_appearance_scrub_preview_subtitle,
            R.string.settings_section_seek_bar,
            availability = SettingAvailability.NotOnTv,
        )
    val frameStep =
        entry(
            "frame_step",
            R.string.player_appearance_frame_step_title,
            R.string.player_appearance_frame_step_subtitle,
            R.string.settings_section_seek_bar,
        )
    val musicBackground =
        entry("music_background", R.string.player_background_style_title, section = R.string.settings_section_music_player)
    val followLightTheme =
        entry(
            "music_follow_light_theme",
            R.string.player_appearance_follow_light_theme_title,
            R.string.player_appearance_follow_light_theme_subtitle,
            R.string.settings_section_music_player,
            revealVia = musicBackground.key,
        )
    val hideMusicArtwork =
        entry(
            "hide_music_artwork",
            R.string.player_appearance_hide_music_artwork_title,
            R.string.player_appearance_hide_music_artwork_subtitle,
            R.string.settings_section_music_player,
        )
    val animatedArtwork =
        entry(
            "animated_artwork",
            R.string.player_appearance_animated_artwork_title,
            R.string.player_appearance_animated_artwork_subtitle,
            R.string.settings_section_music_player,
        )
    val animatedArtworkWifiOnly =
        entry(
            "animated_artwork_wifi_only",
            R.string.player_appearance_animated_artwork_wifi_title,
            R.string.player_appearance_animated_artwork_wifi_subtitle,
            R.string.settings_section_music_player,
            revealVia = animatedArtwork.key,
        )
    val artworkControlColors =
        entry(
            "artwork_control_colors",
            R.string.player_appearance_artwork_control_colors_title,
            R.string.player_appearance_artwork_control_colors_subtitle,
            R.string.settings_section_music_player,
        )
    val plainControlColors =
        entry(
            "plain_control_colors",
            R.string.player_appearance_plain_control_colors_title,
            section = R.string.settings_section_music_player,
            revealVia = artworkControlColors.key,
        )
    val sleepTimerButton =
        entry(
            "music_sleep_timer_button",
            R.string.player_appearance_sleep_timer_button_title,
            R.string.player_appearance_sleep_timer_button_subtitle,
            R.string.settings_section_music_player,
        )
    val queueSwipeLeft =
        entry(
            "queue_swipe_left",
            R.string.queue_swipe_left,
            R.string.queue_swipe_subtitle,
            R.string.settings_section_music_player,
            availability = SettingAvailability.NotOnTv,
        )
    val queueSwipeRight =
        entry(
            "queue_swipe_right",
            R.string.queue_swipe_right,
            R.string.queue_swipe_subtitle,
            R.string.settings_section_music_player,
            availability = SettingAvailability.NotOnTv,
        )
    val adaptiveSize =
        entry(
            "adaptive_size",
            R.string.player_adaptive_size_title,
            R.string.player_adaptive_size_subtitle,
            R.string.settings_section_video_player,
            availability = SettingAvailability.NotOnTv,
        )
    val ambientMode =
        entry(
            "ambient_mode",
            R.string.player_settings_ambient_mode,
            R.string.player_settings_ambient_mode_subtitle,
            R.string.settings_section_video_player,
        )
    val showHdrBadge =
        entry(
            "show_hdr_badge",
            R.string.player_appearance_show_hdr_badge,
            R.string.player_appearance_show_hdr_badge_subtitle,
            R.string.settings_section_video_player,
        )
    val groupedQuality =
        entry(
            "grouped_quality",
            R.string.player_appearance_grouped_quality_selector_title,
            R.string.player_appearance_grouped_quality_selector_subtitle,
            R.string.settings_section_video_player,
        )
    val gestureOverlay =
        entry(
            "gesture_overlay",
            R.string.player_appearance_gesture_overlay_title,
            R.string.player_appearance_gesture_overlay_subtitle,
            R.string.settings_section_video_player,
            availability = SettingAvailability.NotOnTv,
        )
    val shortsUi =
        entry(
            "shorts_ui",
            R.string.player_appearance_shorts_ui_title,
            R.string.player_appearance_shorts_ui_subtitle,
            R.string.content_settings_header_shorts,
        )
    val miniPlayerSize =
        entry(
            "mini_player_size",
            R.string.mini_player_size,
            section = R.string.settings_section_mini_player,
            availability = SettingAvailability.NotOnTv,
        )
    val miniPlayerSkip =
        entry(
            "mini_player_skip",
            R.string.skip_button_title,
            R.string.skip_button_subtitle,
            R.string.settings_section_mini_player,
            availability = SettingAvailability.NotOnTv,
        )
    val miniPlayerNextPrev =
        entry(
            "mini_player_next_prev",
            R.string.player_nav_btn_title,
            R.string.player_nav_btn_subtitle,
            R.string.settings_section_mini_player,
            availability = SettingAvailability.NotOnTv,
        )

    val miniBarSwipeLeft =
        entry(
            "mini_bar_swipe_left",
            R.string.mini_bar_swipe_left,
            R.string.mini_bar_swipe_subtitle,
            R.string.settings_section_mini_player,
            availability = SettingAvailability.NotOnTv,
        )
    val miniBarSwipeRight =
        entry(
            "mini_bar_swipe_right",
            R.string.mini_bar_swipe_right,
            R.string.mini_bar_swipe_subtitle,
            R.string.settings_section_mini_player,
            availability = SettingAvailability.NotOnTv,
        )
    val miniCoverShape =
        entry(
            "mini_cover_shape",
            R.string.player_appearance_mini_cover_title,
            R.string.player_appearance_mini_cover_subtitle,
            R.string.settings_section_music_mini_player,
        )
    val miniCoverMotion =
        entry(
            "mini_cover_motion",
            R.string.player_appearance_mini_cover_motion_title,
            section = R.string.settings_section_music_mini_player,
            revealVia = miniCoverShape.key,
        )
    val miniCoverShapes =
        entry(
            "mini_cover_shapes",
            R.string.player_appearance_cover_shapes_title,
            R.string.player_appearance_cover_shapes_subtitle,
            R.string.settings_section_music_mini_player,
            revealVia = miniCoverShape.key,
        )
    val miniCoverPausedShape =
        entry(
            "mini_cover_paused_shape",
            R.string.player_appearance_cover_paused_title,
            R.string.player_appearance_cover_paused_subtitle,
            R.string.settings_section_music_mini_player,
            revealVia = miniCoverShape.key,
        )
    val miniBarProgress =
        entry(
            "mini_bar_progress",
            R.string.player_appearance_bar_progress_title,
            R.string.player_appearance_bar_progress_subtitle,
            R.string.settings_section_music_mini_player,
        )
    val miniCoverRing =
        entry(
            "mini_cover_ring",
            R.string.player_appearance_cover_ring_title,
            R.string.player_appearance_cover_ring_subtitle,
            R.string.settings_section_music_mini_player,
        )
    val miniBackground =
        entry(
            "mini_background",
            R.string.player_appearance_mini_background_title,
            R.string.player_appearance_mini_background_subtitle,
            R.string.settings_section_music_mini_player,
        )
    val miniButtons =
        entry(
            "mini_buttons",
            R.string.player_appearance_mini_buttons_title,
            R.string.player_appearance_mini_buttons_subtitle,
            R.string.settings_section_music_mini_player,
        )
    val miniCoverTap =
        entry("mini_cover_tap", R.string.player_appearance_mini_cover_tap_title, section = R.string.settings_section_music_mini_player)
    val miniLongPress =
        entry(
            "mini_long_press",
            R.string.player_appearance_mini_long_press_title,
            section = R.string.settings_section_music_mini_player,
            availability = SettingAvailability.NotOnTv,
        )
    val lyricsAnimation =
        entry(
            "lyrics_animation",
            R.string.lyrics_animation,
            R.string.lyrics_animation_summary,
            R.string.settings_section_lyrics,
        )
    val lyricsGlow =
        entry(
            "lyrics_glow",
            R.string.lyrics_glow,
            R.string.lyrics_glow_summary,
            R.string.settings_section_lyrics,
        )
    val lyricsBlurOtherLines =
        entry(
            "lyrics_blur_other_lines",
            R.string.lyrics_blur_other_lines,
            R.string.lyrics_blur_other_lines_summary,
            R.string.settings_section_lyrics,
        )
    val lyricsBackground =
        entry(
            "lyrics_background",
            R.string.lyrics_background,
            null,
            R.string.settings_section_lyrics,
        )
    val lyricsAlignment =
        entry(
            "lyrics_alignment",
            R.string.lyrics_alignment,
            null,
            R.string.settings_section_lyrics,
        )
    val lyricsOnLockScreen =
        entry(
            "lyrics_on_lock_screen",
            R.string.lyrics_on_lock_screen,
            R.string.lyrics_on_lock_screen_summary,
            R.string.settings_section_lyrics,
            availability = SettingAvailability.NotOnTv,
        )

    val all =
        listOf(
            sliderStyle,
            portraitWidth,
            portraitCustom,
            fullscreenWidth,
            fullscreenCustom,
            scrubPreview,
            frameStep,
            musicBackground,
            followLightTheme,
            hideMusicArtwork,
            animatedArtwork,
            animatedArtworkWifiOnly,
            artworkControlColors,
            plainControlColors,
            sleepTimerButton,
            queueSwipeLeft,
            queueSwipeRight,
            adaptiveSize,
            ambientMode,
            showHdrBadge,
            groupedQuality,
            gestureOverlay,
            shortsUi,
            miniPlayerSize,
            miniPlayerSkip,
            miniPlayerNextPrev,
            miniBarSwipeLeft,
            miniBarSwipeRight,
            miniCoverShape,
            miniCoverMotion,
            miniCoverShapes,
            miniCoverPausedShape,
            miniBarProgress,
            miniCoverRing,
            miniBackground,
            miniButtons,
            miniCoverTap,
            miniLongPress,
            lyricsAnimation,
            lyricsGlow,
            lyricsBlurOtherLines,
            lyricsBackground,
            lyricsAlignment,
            lyricsOnLockScreen,
        )
}
