package com.vizzy.usagereminder.data

import org.json.JSONObject

fun JSONObject.optStringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return (opt(key) as? String)?.trim()?.ifBlank { null }
}

fun JSONObject.numberOrNull(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    val value = when (val raw = opt(key)) {
        is Number -> raw.toDouble()
        is String -> raw.trim().toDoubleOrNull()
        else -> null
    } ?: return null
    return value.takeIf { it.isFinite() }
}

fun JSONObject.longOrNull(key: String): Long? = numberOrNull(key)?.toLong()

fun JSONObject.intOrNull(key: String): Int? = numberOrNull(key)?.toInt()

fun JSONObject.boolOrNull(key: String): Boolean? {
    if (!has(key) || isNull(key)) return null
    return opt(key) as? Boolean
}
