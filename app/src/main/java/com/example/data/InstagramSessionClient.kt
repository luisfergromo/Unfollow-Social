package com.example.data

import android.webkit.CookieManager
import com.example.model.InstagramAccount
import com.example.model.InstagramSession
import com.example.model.SessionSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class RateLimitException(message: String) : IOException(message)
class SessionExpiredException(message: String) : IOException(message)

sealed interface UnfollowResult {
    data object Success : UnfollowResult
    data object RateLimited : UnfollowResult
    data object SessionExpired : UnfollowResult
    data class Failed(val reason: String) : UnfollowResult
}

data class ProfileSummary(
    val username: String,
    val fullName: String,
    val avatarUrl: String?
)

class InstagramSessionClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    fun extractActiveSession(userAgent: String): InstagramSession? {
        val cookieManager = CookieManager.getInstance()
        val rawCookies = listOfNotNull(
            cookieManager.getCookie(INSTAGRAM_BASE_URL),
            cookieManager.getCookie("https://instagram.com/")
        ).joinToString("; ")

        if (rawCookies.isBlank()) return null

        val cookieMap = linkedMapOf<String, String>()
        rawCookies.split(";").forEach { entry ->
            val trimmed = entry.trim()
            val eqIndex = trimmed.indexOf('=')
            if (eqIndex > 0) {
                val key = trimmed.substring(0, eqIndex).trim()
                val value = trimmed.substring(eqIndex + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    cookieMap[key] = value
                }
            }
        }

        val userId = cookieMap["ds_user_id"]?.takeIf { it.isNotBlank() } ?: return null
        val sessionId = cookieMap["sessionid"]?.takeIf { it.isNotBlank() } ?: return null
        if (sessionId.equals("deleted", ignoreCase = true)) return null

        val csrfToken = cookieMap["csrftoken"].orEmpty()
        val normalizedCookieHeader = cookieMap.entries.joinToString("; ") { "${it.key}=${it.value}" }

        return InstagramSession(
            userId = userId,
            username = userId,
            fullName = "",
            avatarUrl = null,
            csrfToken = csrfToken,
            cookieHeader = normalizedCookieHeader,
            userAgent = userAgent.ifBlank { DEFAULT_USER_AGENT },
            source = SessionSource.INSTAGRAM_WEB_SESSION
        )
    }

    fun clearWebCookies() {
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies(null)
        cookieManager.flush()
    }

    suspend fun fetchCurrentProfile(session: InstagramSession): ProfileSummary = withContext(Dispatchers.IO) {
        val request = baseRequestBuilder(
            url = "$INSTAGRAM_API_BASE/users/${session.userId}/info/",
            session = session
        ).get().build()

        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code == 429) {
                    throw RateLimitException("HTTP 429 al consultar perfil")
                }
                if (response.code == 401 || response.code == 403 || isSessionErrorPayload(body)) {
                    throw SessionExpiredException("Sesión expirada (${response.code})")
                }
                if (response.isSuccessful && body.isNotBlank()) {
                    val userObj = JSONObject(body).optJSONObject("user")
                    if (userObj != null) {
                        return@withContext ProfileSummary(
                            username = userObj.optString("username").ifBlank { session.userId },
                            fullName = userObj.optString("full_name"),
                            avatarUrl = userObj.optString("profile_pic_url").takeIf { it.isNotBlank() }
                        )
                    }
                }
            }
        } catch (e: RateLimitException) {
            throw e
        } catch (e: SessionExpiredException) {
            throw e
        } catch (_: Exception) {
            // Fall back to userId if profile metadata is temporarily unavailable
        }
        ProfileSummary(username = session.userId, fullName = "", avatarUrl = null)
    }

    suspend fun fetchFollowing(
        session: InstagramSession,
        onCountUpdate: (Int) -> Unit
    ): List<InstagramAccount> = fetchFriendshipList(
        session = session,
        endpointSegment = "following",
        onCountUpdate = onCountUpdate
    )

    suspend fun fetchFollowers(
        session: InstagramSession,
        onCountUpdate: (Int) -> Unit
    ): List<InstagramAccount> = fetchFriendshipList(
        session = session,
        endpointSegment = "followers",
        onCountUpdate = onCountUpdate
    )

    private suspend fun fetchFriendshipList(
        session: InstagramSession,
        endpointSegment: String,
        onCountUpdate: (Int) -> Unit
    ): List<InstagramAccount> = withContext(Dispatchers.IO) {
        val collected = linkedMapOf<String, InstagramAccount>()
        var nextMaxId: String? = null
        var pageCount = 0

        while (pageCount < MAX_PAGES) {
            coroutineContext.ensureActive()
            val url = buildString {
                append("$INSTAGRAM_API_BASE/friendships/${session.userId}/$endpointSegment/?count=100")
                if (!nextMaxId.isNullOrBlank()) {
                    append("&max_id=$nextMaxId")
                }
            }

            val request = baseRequestBuilder(url, session).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code == 429) {
                    throw RateLimitException("Instagram aplicó un límite temporal (429)")
                }
                if (response.code == 401 || response.code == 403 || isSessionErrorPayload(body)) {
                    throw SessionExpiredException("Sesión no válida o verificación requerida")
                }
                if (!response.isSuccessful) {
                    throw IOException("Error HTTP ${response.code} al leer $endpointSegment")
                }

                val json = JSONObject(body)
                val users = json.optJSONArray("users") ?: JSONArray()
                for (i in 0 until users.length()) {
                    val user = users.optJSONObject(i) ?: continue
                    val id = user.optString("pk").ifBlank { user.optString("id") }
                    val username = user.optString("username")
                    if (username.isBlank()) continue
                    val key = id.ifBlank { username.lowercase() }
                    collected[key] = InstagramAccount(
                        id = key,
                        username = username,
                        fullName = user.optString("full_name"),
                        avatarUrl = user.optString("profile_pic_url").takeIf { it.isNotBlank() },
                        isVerified = user.optBoolean("is_verified", false),
                        isPrivate = user.optBoolean("is_private", false)
                    )
                }

                onCountUpdate(collected.size)
                val rawNext = json.optString("next_max_id")
                nextMaxId = if (rawNext.isBlank() || rawNext == "null") null else rawNext
            }

            pageCount++
            if (nextMaxId == null) break
            delay(PAGE_DELAY_MS)
        }

        collected.values.toList()
    }

    suspend fun unfollowUser(
        session: InstagramSession,
        targetUserId: String
    ): UnfollowResult = withContext(Dispatchers.IO) {
        val url = "$INSTAGRAM_API_BASE/friendships/destroy/$targetUserId/"
        val emptyBody = "".toRequestBody("application/x-www-form-urlencoded; charset=utf-8".toMediaType())

        val request = baseRequestBuilder(url, session)
            .header("Origin", "https://www.instagram.com")
            .post(emptyBody)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code == 429) {
                    return@withContext UnfollowResult.RateLimited
                }
                if (response.code == 401 || response.code == 403 || isSessionErrorPayload(body)) {
                    return@withContext UnfollowResult.SessionExpired
                }
                if (!response.isSuccessful) {
                    return@withContext UnfollowResult.Failed("HTTP ${response.code}")
                }

                val json = runCatching { JSONObject(body) }.getOrNull()
                val statusOk = json?.optString("status") == "ok"
                val stillFollowing = json?.optJSONObject("friendship_status")?.optBoolean("following", false) ?: false
                if (statusOk && !stillFollowing) {
                    UnfollowResult.Success
                } else if (body.contains("feedback_required", ignoreCase = true)) {
                    UnfollowResult.RateLimited
                } else {
                    UnfollowResult.Failed("Instagram no confirmó el cambio")
                }
            }
        } catch (e: IOException) {
            UnfollowResult.Failed(e.message ?: "Error de conexión")
        }
    }

    private fun baseRequestBuilder(url: String, session: InstagramSession): Request.Builder {
        return Request.Builder()
            .url(url)
            .header("User-Agent", session.userAgent)
            .header("Cookie", session.cookieHeader)
            .header("X-CSRFToken", session.csrfToken)
            .header("X-IG-App-ID", IG_WEB_APP_ID)
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Referer", INSTAGRAM_BASE_URL)
            .header("Accept", "*/*")
    }

    private fun isSessionErrorPayload(body: String): Boolean {
        if (body.isBlank()) return false
        return body.contains("login_required", ignoreCase = true) ||
            body.contains("checkpoint_required", ignoreCase = true) ||
            body.contains("challenge_required", ignoreCase = true) ||
            body.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true)
    }

    companion object {
        const val INSTAGRAM_BASE_URL = "https://www.instagram.com/"
        const val INSTAGRAM_LOGIN_URL = "https://www.instagram.com/accounts/login/"
        private const val INSTAGRAM_API_BASE = "https://www.instagram.com/api/v1"
        private const val IG_WEB_APP_ID = "936619743392459"
        private const val MAX_PAGES = 60
        private const val PAGE_DELAY_MS = 650L
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
}
