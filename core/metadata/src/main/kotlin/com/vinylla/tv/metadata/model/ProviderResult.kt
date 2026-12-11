package com.vinylla.tv.metadata.model

sealed class MetadataError {
    object Timeout : MetadataError()
    data class ScriptError(val code: Int, val msg: String) : MetadataError()
    object NoResult : MetadataError()
    data class Network(val msg: String) : MetadataError()
    object Unsupported : MetadataError()
}

data class ProviderResult<T>(val data: T?, val error: MetadataError? = null)
