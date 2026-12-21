package com.armsx2.runtime

import android.view.Display
import androidx.compose.runtime.mutableIntStateOf
import com.armsx2.config.ConfigStore
import kr.co.iefriends.pcsx2.NativeApp

/**
 * The aspect ratio to use while the game is on a TV or monitor, apart from the handheld's.
 *
 * One aspect setting cannot suit a 20:9 handheld panel and a 16:9 TV. This is a second value for
 * the global setting only: a game with an aspect ratio of its own keeps it on every screen.
 */
object TvAspect {
    /** Same as the handheld: no separate value. */
    const val SAME = -1

    /** [SAME], or an aspect index as in OutputSettings.aspectRatio (0..7; Custom is not offered). */
    val value = mutableIntStateOf(SAME)
    private const val PREF = "tv.aspect"
    private var loaded = false

    fun load() {
        if (loaded) return
        loaded = true
        value.intValue = runCatching { MainActivityRuntime.prefs.getInt(PREF, SAME) }.getOrDefault(SAME).coerceIn(SAME, 7)
    }

    fun set(index: Int) {
        value.intValue = index.coerceIn(SAME, 7)
        runCatching { MainActivityRuntime.prefs.edit().putInt(PREF, value.intValue).apply() }
        refresh()
    }

    /** The game is shown on a screen other than the handheld's own. */
    private fun onTv(): Boolean {
        if (TvMode.active.value || TvMode.appOnTv) return true
        val display = runCatching { MainActivityRuntime.instance?.window?.decorView?.display?.displayId }.getOrNull()
        return display != null && display != Display.DEFAULT_DISPLAY
    }

    private fun gameHasItsOwn(): Boolean {
        val key = MainActivityRuntime.currentGame.value?.settingsKey ?: return false
        return runCatching { ConfigStore.loadOverrides(key)?.has("aspectRatio") == true }.getOrDefault(false)
    }

    /** [resolved] as the settings give it, or the TV's value while that applies. */
    fun effective(resolved: Int): Int {
        load()
        val tv = value.intValue
        return if (tv != SAME && onTv() && !gameHasItsOwn()) tv else resolved
    }

    private var everSet = false

    /**
     * Sends the aspect ratio for the screen the game is on now: the screen or the setting changed.
     * Does nothing while the setting has always been [SAME], and nothing before the core is up or
     * with no game: the next settings apply carries the value then.
     */
    fun refresh() {
        load()
        if (value.intValue != SAME) everSet = true
        if (!everSet) return
        if (!MainActivityRuntime.nativeReady.value || MainActivityRuntime.eState.value == com.armsx2.EmuState.STOPPED) return
        runCatching {
            val resolved = ConfigStore.resolveForGame(MainActivityRuntime.currentGame.value?.settingsKey).output.aspectRatio
            NativeApp.setAspectRatio(effective(resolved).coerceIn(0, 8))
        }
    }
}
