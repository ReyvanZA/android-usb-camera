package com.greenlight.usbcam.ptp

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsMapTest {
    private fun setting(key: SettingKey, writable: Boolean = false) = Setting(key, null, emptyList(), writable)

    @Test fun settingsKeepTheirDisplayOrder() {
        val map = settingsMap()
        SettingKey.values().reversed().forEach { map[it] = setting(it) }
        assertEquals(SettingKey.values().toList(), map.keys.toList())
    }

    @Test fun settingsCanBeReadWhileTheCameraThreadChangesThem() {
        val map = settingsMap()
        listOf(SettingKey.MODE, SettingKey.ISO).forEach { map[it] = setting(it) }
        val seen = mutableListOf<SettingKey>()
        for (s in map.values) {
            seen += s.key
            map[SettingKey.SHUTTER] = setting(SettingKey.SHUTTER, true)
            map[SettingKey.FLASH] = setting(SettingKey.FLASH, true)
            map.remove(SettingKey.ISO)
        }
        assertEquals(SettingKey.MODE, seen.first())
        assertEquals(listOf(SettingKey.MODE, SettingKey.SHUTTER, SettingKey.FLASH), map.keys.toList())
    }
}
