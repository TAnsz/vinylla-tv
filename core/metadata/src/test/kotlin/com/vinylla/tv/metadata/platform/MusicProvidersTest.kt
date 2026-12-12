package com.vinylla.tv.metadata.platform

import com.vinylla.tv.metadata.kw.KwProvider
import com.vinylla.tv.metadata.tx.TxProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MusicProvidersTest {

    @Test
    fun `枚举 supported 与 provider 能力一致`() {
        Platform.entries.forEach { platform ->
            assertEquals(
                platform.supported,
                MusicProviders.of(platform) != null,
                "平台 ${platform.id} 的 supported 与 MusicProviders 不一致",
            )
        }
    }

    @Test
    fun `首期只开酷我与QQ音乐`() {
        assertTrue(MusicProviders.of(Platform.KW) is KwProvider)
        assertTrue(MusicProviders.of(Platform.TX) is TxProvider)
        assertEquals(null, MusicProviders.of(Platform.KG))
        assertEquals(null, MusicProviders.ofId("wy"))
        assertEquals(null, MusicProviders.ofId(null))
    }

    @Test
    fun `设置页列表按枚举顺序给全五个平台`() {
        val items = MusicProviders.items()
        assertEquals(Platform.entries.toList(), items.map { it.platform })
        assertEquals(2, items.count { it.supported })
    }
}
