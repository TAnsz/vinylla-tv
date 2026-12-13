package com.vinylla.tv.metadata.http

import com.vinylla.tv.metadata.model.MetadataError
import com.vinylla.tv.metadata.model.ProviderResult
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * provider 通用的「取文本 → 解析 → 失败重试」壳，三家新 provider 共用。
 *
 * `parse` 返回 null 视为这一轮不算数（接口给了业务错误 / 空壳），重试到 [maxAttempts]；
 * 协程取消原样向上抛，不吞成普通失败。
 */
internal suspend fun <T> loadJson(
    maxAttempts: Int = 2,
    fetch: suspend () -> String,
    parse: (String) -> T?,
): ProviderResult<T> = withContext(Dispatchers.IO) {
    var error: MetadataError = MetadataError.NoResult
    for (attempt in 1..maxAttempts) {
        try {
            val body = fetch()
            if (body.isBlank()) continue
            parse(body)?.let { return@withContext ProviderResult(it, null) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: SocketTimeoutException) {
            error = MetadataError.Timeout
        } catch (e: IOException) {
            error = MetadataError.Network(e.message ?: e.toString())
        } catch (e: Exception) {
            error = MetadataError.ScriptError(-1, e.message ?: e.toString())
        }
    }
    ProviderResult(null, error)
}
