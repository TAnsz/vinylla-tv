package com.vinylla.tv.metadata.platform

/**
 * 曲库平台（「音乐平台」选项）。
 *
 * 和「音源」不是一回事：音源是用户导入的 lx 脚本（自己声明支持 kw/kg/tx/wy/mg），
 * 平台是曲库来源，决定首页/歌单/搜索/排行榜读哪一家的数据。
 *
 * [supported] 是给 UI 置灰用的静态标记；真正的能力判定以
 * [MusicProviders.of] 是否返回 provider 为准（两者必须一致，单测有覆盖）。
 */
enum class Platform(
    val id: String,
    val displayName: String,
    val supported: Boolean,
) {
    KW("kw", "酷我", true),
    TX("tx", "QQ音乐", true),
    KG("kg", "酷狗", false),
    WY("wy", "网易云", false),
    MG("mg", "咪咕", false),
    ;

    companion object {
        /** 大小写不敏感地按 id 找平台；未知 id 返回 null。 */
        fun fromId(id: String?): Platform? {
            val key = id?.trim().orEmpty()
            if (key.isEmpty()) return null
            return entries.firstOrNull { it.id.equals(key, ignoreCase = true) }
        }
    }
}
