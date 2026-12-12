package com.vinylla.tv.metadata.tx

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * TX provider 的网络出口。
 *
 * 抽成接口只为单测能注入固定 JSON（本机没有 Robolectric，也不允许单测打网络）；
 * 生产默认走 [OkHttpTxHttp]。
 */
interface TxHttp {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String

    suspend fun post(url: String, body: String, headers: Map<String, String> = emptyMap()): String
}

/** 生产实现：OkHttp，GET/POST(JSON)；非 2xx 抛 [IOException]，由 provider 统一映射成错误。 */
class OkHttpTxHttp(
    private val client: OkHttpClient = defaultClient,
) : TxHttp {

    override suspend fun get(url: String, headers: Map<String, String>): String =
        withContext(Dispatchers.IO) {
            execute(
                Request.Builder().url(url).get().apply {
                    BASE_HEADERS.forEach { (name, value) -> header(name, value) }
                    headers.forEach { (name, value) -> header(name, value) }
                }.build(),
            )
        }

    override suspend fun post(url: String, body: String, headers: Map<String, String>): String =
        withContext(Dispatchers.IO) {
            execute(
                Request.Builder()
                    .url(url)
                    .post(body.toRequestBody(JSON_MEDIA))
                    .apply {
                        BASE_HEADERS.forEach { (name, value) -> header(name, value) }
                        headers.forEach { (name, value) -> header(name, value) }
                    }
                    .build(),
            )
        }

    private fun execute(request: Request): String =
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body?.string().orEmpty()
        }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        private val BASE_HEADERS: Map<String, String> = mapOf(
            "User-Agent" to (
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                ),
            "Referer" to "https://y.qq.com/",
            "Accept" to "application/json, text/plain, */*",
        )

        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
        }
    }
}
