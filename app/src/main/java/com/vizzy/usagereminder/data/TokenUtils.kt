package com.vizzy.usagereminder.data

import org.json.JSONObject
import java.util.Base64

data class TokenProfile(
    val accountId: String? = null,
    val email: String? = null,
    val planType: String? = null,
)

object TokenUtils {
    private const val AUTH_CLAIM = "https://api.openai.com/auth"
    private const val PROFILE_CLAIM = "https://api.openai.com/profile"

    fun parseJwtPayload(token: String?): JSONObject? {
        if (token.isNullOrBlank()) return null
        val parts = token.split(".")
        if (parts.size != 3) return null
        return try {
            val decoded = Base64.getUrlDecoder().decode(parts[1])
            JSONObject(String(decoded, Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    fun extractProfile(accessToken: String?, idToken: String? = null): TokenProfile {
        val access = parseJwtPayload(accessToken)
        val id = parseJwtPayload(idToken)
        fun auth(payload: JSONObject?): JSONObject? = payload?.optJSONObject(AUTH_CLAIM)
        fun profile(payload: JSONObject?): JSONObject? = payload?.optJSONObject(PROFILE_CLAIM)

        val accountId = str(auth(access)?.opt("chatgpt_account_id"))
            ?: str(auth(id)?.opt("chatgpt_account_id"))
        val planType = (str(auth(access)?.opt("chatgpt_plan_type"))
            ?: str(auth(id)?.opt("chatgpt_plan_type")))?.lowercase()
        val email = (str(profile(access)?.opt("email"))
            ?: str(profile(id)?.opt("email")))?.lowercase()
        return TokenProfile(accountId = accountId, email = email, planType = planType)
    }

    private fun str(value: Any?): String? = (value as? String)?.trim()?.ifBlank { null }
}
