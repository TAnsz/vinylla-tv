package com.vinylla.tv.source

import android.content.Context
import com.vinylla.tv.source.model.CheckResult
import com.vinylla.tv.source.model.SourceInfo
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 音源清单持久化：app 私有目录 sources.json（org.json，避免引序列化插件——
 * 插件声明在根 build.gradle.kts，归联调管）。
 * 只存元数据（名称/版本/启用状态/自检结果），脚本本体在 sources/<id>.js。
 */
class SourceStore(context: Context) {

    private val file = File(context.filesDir, "sources.json")

    /** 落盘记录条数。只读，供 import/check 的取证日志打印，不改 load/save 语义。 */
    fun count(): Int = load().size

    fun load(): List<SourceInfo> = try {
        if (!file.exists()) emptyList()
        else {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SourceInfo(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    version = o.optString("version"),
                    author = o.optString("author"),
                    description = o.optString("description"),
                    registeredSources = o.optJSONArray("registeredSources")?.let { a ->
                        (0 until a.length()).map { a.getString(it) }
                    } ?: emptyList(),
                    enabled = o.optBoolean("enabled", true),
                    checkResult = if (o.has("checkOk")) {
                        CheckResult(
                            ok = o.optBoolean("checkOk"),
                            errorMessage = o.optString("checkErrorMessage").ifEmpty { null },
                            checkedAtMs = o.optLong("checkedAtMs"),
                        )
                    } else null,
                )
            }
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(list: List<SourceInfo>) {
        try {
            val arr = JSONArray()
            list.forEach { info ->
                val o = JSONObject()
                o.put("id", info.id)
                o.put("name", info.name)
                o.put("version", info.version)
                o.put("author", info.author)
                o.put("description", info.description)
                o.put("registeredSources", JSONArray(info.registeredSources))
                o.put("enabled", info.enabled)
                info.checkResult?.let { r ->
                    o.put("checkOk", r.ok)
                    o.put("checkErrorMessage", r.errorMessage ?: "")
                    o.put("checkedAtMs", r.checkedAtMs)
                }
                arr.put(o)
            }
            file.writeText(arr.toString())
        } catch (_: Exception) {
            // 持久化失败不阻断内存状态
        }
    }
}
