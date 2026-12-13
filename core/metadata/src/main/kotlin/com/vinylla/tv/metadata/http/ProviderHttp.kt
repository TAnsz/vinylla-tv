package com.vinylla.tv.metadata.http

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 三家新 provider（kg/wy/mg）共用的网络出口。
 *
 * 抽成接口的唯一理由是单测：本机没有 Robolectric、也不允许单测打真网，测试注入固定 JSON。
 * 生产默认 [OkHttpProviderHttp]；POST 默认 JSON，表单接口显式传 [FORM]。
 */
interface ProviderHttp {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String

    suspend fun post(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        contentType: String = JSON,
    ): String

    companion object {
        const val JSON = "application/json; charset=utf-8"
        const val FORM = "application/x-www-form-urlencoded; charset=utf-8"
    }
}

/** 生产实现：OkHttp；非 2xx 抛 [IOException]，由 provider 统一映射成错误。 */
class OkHttpProviderHttp(
    private val client: OkHttpClient = defaultClient,
) : ProviderHttp {

    override suspend fun get(url: String, headers: Map<String, String>): String =
        withContext(Dispatchers.IO) {
            execute(
                Request.Builder().url(url).get().apply {
                    headers.forEach { (name, value) -> header(name, value) }
                }.build(),
            )
        }

    override suspend fun post(
        url: String,
        body: String,
        headers: Map<String, String>,
        contentType: String,
    ): String = withContext(Dispatchers.IO) {
        execute(
            Request.Builder()
                .url(url)
                .post(body.toRequestBody(contentType.toMediaType()))
                .apply {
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
        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
        }
    }
}
