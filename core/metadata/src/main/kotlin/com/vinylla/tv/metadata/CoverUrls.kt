package com.vinylla.tv.metadata

object CoverUrls {
    fun of(img: String): String? = img.takeIf { it.isNotBlank() }
}
