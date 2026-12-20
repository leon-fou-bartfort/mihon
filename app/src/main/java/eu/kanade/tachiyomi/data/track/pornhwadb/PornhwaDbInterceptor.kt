package eu.kanade.tachiyomi.data.track.pornhwadb

import okhttp3.Interceptor
import okhttp3.Response

internal data class ApiKeyOverride(val apiKey: String)

class PornhwaDbInterceptor(
    private val apiKeyProvider: () -> String,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val key = (original.tag(ApiKeyOverride::class.java)?.apiKey ?: apiKeyProvider()).trim()
        if (key.isEmpty()) {
            throw PornhwaDbApiException(
                statusCode = 401,
                code = CODE_MISSING_API_KEY,
                message = "Not authenticated with PornhwaDB",
            )
        }

        val request = original.newBuilder()
            .header("X-API-Key", key)
            .header("Accept", "application/json")
            .header("User-Agent", MINIMAL_USER_AGENT)
            .removeHeader("Cookie")
            .build()

        return chain.proceed(request)
    }

    companion object {
        const val CODE_MISSING_API_KEY = "MISSING_API_KEY"
        private const val MINIMAL_USER_AGENT = "Kahon"
    }
}

class PornhwaDbApiException(
    val statusCode: Int,
    val code: String,
    override val message: String,
    val requestId: String? = null,
    val requiredScope: String? = null,
    val retryAfterSeconds: Long? = null,
) : Exception(message) {

    val isAuthFailure: Boolean
        get() = statusCode == 401 || code == "ACCOUNT_SUSPENDED" || code == "API_KEY_DISABLED"

    val isInsufficientScope: Boolean
        get() = statusCode == 403 && code == "INSUFFICIENT_SCOPE"

    val isRateLimited: Boolean
        get() = statusCode == 429

    val isPreconditionFailed: Boolean
        get() = statusCode == 412

    val isNotFound: Boolean
        get() = statusCode == 404
}
