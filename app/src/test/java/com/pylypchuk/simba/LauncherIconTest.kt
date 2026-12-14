package com.pylypchuk.simba

import com.pylypchuk.simba.data.AppPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherIconTest {
    @Test fun everyPaletteRemainsLaunchableDuringEverySwitch() {
        for (from in AppPalette.entries) for (to in AppPalette.entries) {
            val enabled = mutableSetOf(from)
            for ((palette, enable) in LauncherIcon.changes(to, enabled)) {
                if (enable) enabled.add(palette) else enabled.remove(palette)
                assertTrue(enabled.isNotEmpty())
            }
            assertEquals(setOf(to), enabled)
            assertTrue(LauncherIcon.changes(to, enabled).isEmpty())
        }
    }

    @Test fun interruptedSwitchIsRepairedOnStartup() {
        val target = AppPalette.BLUE
        assertEquals(listOf(target to true), LauncherIcon.changes(target, emptySet()))
        val partial = setOf(AppPalette.CABERNET, AppPalette.EMERALD, target)
        assertEquals(
            listOf(AppPalette.CABERNET to false, AppPalette.EMERALD to false),
            LauncherIcon.changes(target, partial),
        )
    }
}
