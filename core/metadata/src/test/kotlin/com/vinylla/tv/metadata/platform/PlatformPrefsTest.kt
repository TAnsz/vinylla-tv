package com.vinylla.tv.metadata.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformPrefsTest {

    private class MemoryStore(
        val map: MutableMap<String, String> = mutableMapOf(),
    ) : PrefStore {
        override fun getString(key: String): String? = map[key]

        override fun putString(key: String, value: String) {
            map[key] = value
        }
    }

    @Test
    fun `没存过时默认酷我`() {
        assertEquals(Platform.KW, PlatformPrefs(MemoryStore()).selected())
    }

    @Test
    fun `切换后读到新平台`() {
        val prefs = PlatformPrefs(MemoryStore())
        prefs.select(Platform.TX)
        assertEquals(Platform.TX, prefs.selected())
    }

    @Test
    fun `五个平台都能选中并记住`() {
        val store = MemoryStore()
        val prefs = PlatformPrefs(store)

        Platform.entries.forEach { platform ->
            prefs.select(platform)
            assertEquals(platform, prefs.selected(), "平台 ${platform.id} 应能选中")
            assertEquals(platform.id, store.map[PlatformPrefs.KEY_SELECTED])
        }
    }

    @Test
    fun `存量值失效时回退默认`() {
        assertEquals(
            Platform.KW,
            PlatformPrefs(MemoryStore(mutableMapOf(PlatformPrefs.KEY_SELECTED to "nope"))).selected(),
        )
        assertEquals(
            Platform.KW,
            PlatformPrefs(MemoryStore(mutableMapOf(PlatformPrefs.KEY_SELECTED to "zq"))).selected(),
        )
        assertEquals(
            Platform.KW,
            PlatformPrefs(MemoryStore(mutableMapOf(PlatformPrefs.KEY_SELECTED to ""))).selected(),
        )
    }

    @Test
    fun `平台 id 大小写不敏感`() {
        assertEquals(Platform.TX, Platform.fromId("TX"))
        assertEquals(Platform.KW, Platform.fromId(" kw "))
        assertEquals(null, Platform.fromId(null))
    }
}
