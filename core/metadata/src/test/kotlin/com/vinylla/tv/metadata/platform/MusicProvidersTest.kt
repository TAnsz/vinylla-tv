package com.vinylla.tv.metadata.platform

import com.vinylla.tv.metadata.kg.KgProvider
import com.vinylla.tv.metadata.kw.KwProvider
import com.vinylla.tv.metadata.mg.MgProvider
import com.vinylla.tv.metadata.tx.TxProvider
import com.vinylla.tv.metadata.wy.WyProvider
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
    fun `五个平台都能拿到真 provider`() {
        assertTrue(MusicProviders.of(Platform.KW) is KwProvider)
        assertTrue(MusicProviders.of(Platform.TX) is TxProvider)
        assertTrue(MusicProviders.of(Platform.KG) is KgProvider)
        assertTrue(MusicProviders.of(Platform.WY) is WyProvider)
        assertTrue(MusicProviders.of(Platform.MG) is MgProvider)
        assertEquals(null, MusicProviders.ofId("zq"))
        assertEquals(null, MusicProviders.ofId(null))
    }

    @Test
    fun `设置页列表按枚举顺序给全五个平台`() {
        val items = MusicProviders.items()
        assertEquals(Platform.entries.toList(), items.map { it.platform })
        assertEquals(5, items.count { it.supported })
    }
}
