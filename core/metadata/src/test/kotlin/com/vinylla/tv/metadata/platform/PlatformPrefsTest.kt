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
    fun `未支持的平台不写入`() {
        val store = MemoryStore(mutableMapOf(PlatformPrefs.KEY_SELECTED to "tx"))
        val prefs = PlatformPrefs(store)

        prefs.select(Platform.KG)

        assertEquals(Platform.TX, prefs.selected())
        assertEquals("tx", store.map[PlatformPrefs.KEY_SELECTED])
    }

    @Test
    fun `存量值失效或指向未支持平台都回退默认`() {
        assertEquals(
            Platform.KW,
            PlatformPrefs(MemoryStore(mutableMapOf(PlatformPrefs.KEY_SELECTED to "nope"))).selected(),
        )
        assertEquals(
            Platform.KW,
            PlatformPrefs(MemoryStore(mutableMapOf(PlatformPrefs.KEY_SELECTED to "kg"))).selected(),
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
