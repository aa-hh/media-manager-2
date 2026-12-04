package io.github.aahh.mediamanager2.tv.ui

import android.content.Context
import io.github.aahh.mediamanager2.tv.api.PreferencesCookieStore
import io.github.aahh.mediamanager2.tv.api.ServerClient
import io.github.aahh.mediamanager2.tv.api.ServerCookieJar
import io.github.aahh.mediamanager2.tv.log.LogBuffer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException

/**
 * The server address the TV signed in to and the client for it, kept in app-private preferences (backup is off). The
 * address is set on the Address screen, at first launch and after Log out, which keeps the old one to offer again.
 * It also holds the app's log for Get logs, which records each failed request to the server by path and status, and
 * the time this TV last signed in.
 */
class AppSession(context: Context) {
    private val preferences = context.getSharedPreferences("server", Context.MODE_PRIVATE)

    val log = LogBuffer(File(context.filesDir, "logs"))

    // Path and status only: never the query, headers or body. Pictures, cancelled requests and requests to any other
    // host (posters straight from TMDB or TheTVDB go through this client too) are left out.
    private val http = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            val path = request.url.encodedPath
            val server = address?.toHttpUrlOrNull()?.host
            val quiet = path.startsWith("/api/images") || (server != null && request.url.host != server)
            val response = try {
                chain.proceed(request)
            } catch (e: IOException) {
                if (!quiet && !chain.call().isCanceled()) log.log("http", "${request.method} $path failed: ${e.javaClass.simpleName}")
                throw e
            }
            if (response.code >= 400 && !quiet && !chain.call().isCanceled()) log.log("http", "${request.method} $path ${response.code}")
            response
        }
        .build()

    val address: String? get() = preferences.getString(KEY_ADDRESS, null)

    val signedInAt: Long? get() = if (preferences.contains(KEY_SIGNED_IN_AT)) preferences.getLong(KEY_SIGNED_IN_AT, 0L) else null

    var client: ServerClient? = address?.let(::clientFor)
        private set

    fun rememberSignIn(now: Long = System.currentTimeMillis()) {
        preferences.edit().putLong(KEY_SIGNED_IN_AT, now).apply()
    }

    /** [origin] comes from `normaliseAddress`, so it is https. */
    fun useAddress(origin: String): ServerClient {
        preferences.edit().putString(KEY_ADDRESS, origin).apply()
        return ServerClient(origin, ServerCookieJar(origin.toHttpUrl(), PreferencesCookieStore(preferences)), base = http).also { client = it }
    }

    // An address saved by an older build that is no longer accepted (http) counts as none, so the TV asks again.
    private fun clientFor(origin: String): ServerClient? = runCatching {
        ServerClient(origin, ServerCookieJar(origin.toHttpUrl(), PreferencesCookieStore(preferences)), base = http)
    }.getOrNull()

    private companion object {
        const val KEY_ADDRESS = "address"
        const val KEY_SIGNED_IN_AT = "signed_in_at"
    }
}
