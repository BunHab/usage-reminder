package com.vizzy.usagereminder

import com.vizzy.usagereminder.data.TokenUtils
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class TokenUtilsTest {
    private fun jwt(payload: JSONObject): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val header = encoder.encodeToString("""{"alg":"RS256","typ":"JWT"}""".toByteArray())
        val body = encoder.encodeToString(payload.toString().toByteArray())
        return "$header.$body.signature"
    }

    @Test
    fun extractsProfileFromAccessToken() {
        val token = jwt(
            JSONObject()
                .put(
                    "https://api.openai.com/auth",
                    JSONObject()
                        .put("chatgpt_account_id", "acct_123")
                        .put("chatgpt_plan_type", " Plus "),
                )
                .put(
                    "https://api.openai.com/profile",
                    JSONObject().put("email", "  User@Example.com "),
                ),
        )

        val profile = TokenUtils.extractProfile(token)

        assertEquals("acct_123", profile.accountId)
        assertEquals("plus", profile.planType)
        assertEquals("user@example.com", profile.email)
    }

    @Test
    fun fallsBackToIdToken() {
        val accessToken = jwt(JSONObject().put("sub", "user-1"))
        val idToken = jwt(
            JSONObject()
                .put("https://api.openai.com/auth", JSONObject().put("chatgpt_account_id", "acct_id"))
                .put("https://api.openai.com/profile", JSONObject().put("email", "id@example.com")),
        )

        val profile = TokenUtils.extractProfile(accessToken, idToken)

        assertEquals("acct_id", profile.accountId)
        assertEquals("id@example.com", profile.email)
        assertNull(profile.planType)
    }

    @Test
    fun handlesInvalidTokens() {
        val profile = TokenUtils.extractProfile("not-a-jwt", "also.not.valid")
        assertNull(profile.accountId)
        assertNull(profile.email)
        assertNull(profile.planType)

        val twoParts = TokenUtils.extractProfile("a.b")
        assertNull(twoParts.accountId)
        assertNull(TokenUtils.parseJwtPayload(null))
        assertNull(TokenUtils.parseJwtPayload(""))
    }
}
