package com.vinylla.tv.metadata.http

/** 单测用网络出口：按 URL/body 返回固定文本，绝不打真网。 */
internal class FakeProviderHttp(
    private val handler: (url: String, body: String?, contentType: String) -> String,
) : ProviderHttp {

    override suspend fun get(url: String, headers: Map<String, String>): String =
        handler(url, null, "")

    override suspend fun post(
        url: String,
        body: String,
        headers: Map<String, String>,
        contentType: String,
    ): String = handler(url, body, contentType)
}
