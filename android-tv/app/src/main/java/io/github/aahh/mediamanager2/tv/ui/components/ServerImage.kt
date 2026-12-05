package io.github.aahh.mediamanager2.tv.ui.components

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.decode.DataSource
import kotlinx.coroutines.launch
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.crossfade
import coil3.size.Scale
import io.github.aahh.mediamanager2.tv.api.ServerClient
import io.github.aahh.mediamanager2.tv.ui.browse.SpeedExperiments

/** The logcat tag of every TV Home timing line (`adb logcat -s HomeTiming`). */
const val TIMING_TAG = "HomeTiming"

/**
 * Pictures from our own server (`/api/images/…`): posters, fanart and Plex list collages. They load through the
 * server client's OkHttp, so they carry the session cookie and keep its https-only rule.
 */
class ServerImages(private val context: Context, private val client: ServerClient) {
    val loader: ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { client.http })) }
        .crossfade(true)
        .build()

    /**
     * The full address of a server path, or an https address as given (library posters come straight from TMDB or
     * TheTVDB; the cookie jar sends the session to our server only). Null for anything else.
     */
    fun url(path: String): String? = when {
        path.startsWith("https://") -> path
        path.startsWith("/") && !path.startsWith("//") -> client.url(path).toString()
        else -> null
    }

    /**
     * Loads [path] into the image cache ahead of time, at [width] × [height] pixels, cropped to fill when [fill] or fitted
     * otherwise, through the same loader and address [ServerImage] uses, and logs how long it took under [kind]. Returns
     * whether it loaded.
     */
    suspend fun prefetch(path: String, width: Int, height: Int, fill: Boolean, kind: String): Boolean {
        val url = url(path) ?: return false
        val start = SystemClock.uptimeMillis()
        val request = ImageRequest.Builder(context).data(url).size(width, height).scale(if (fill) Scale.FILL else Scale.FIT).build()
        val ok = loader.execute(request) is SuccessResult
        Log.i(TIMING_TAG, "$kind prefetch ms=${SystemClock.uptimeMillis() - start} ok=$ok path=$path")
        return ok
    }
}

/** Set by the navigation once there is a server; null before then, when pictures show nothing. */
val LocalServerImages = staticCompositionLocalOf<ServerImages?> { null }

/**
 * A picture from our server at [path], filling [modifier]; nothing while it loads, when it fails or when [path] is null.
 * With [timing] set, logs how long the load took from when that path was first composed. With [fadeIn] set, the
 * loader's 200 ms fade is off and the picture fades in over 200 ms only if [fadeIn] returns true when it arrives from
 * the network or disk (one from memory never fades, as with the loader's fade). The request stays the same either way,
 * so a load in progress is never restarted.
 */
@Composable
fun ServerImage(
    path: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    onSuccess: () -> Unit = {},
    onError: () -> Unit = {},
    timing: String? = null,
    fadeIn: (() -> Boolean)? = null,
) {
    val images = LocalServerImages.current ?: return
    val url = path?.let(images::url) ?: return
    val start = remember(path) { SystemClock.uptimeMillis() }
    fun log(ok: Boolean) {
        if (timing != null) Log.i(TIMING_TAG, "$timing load ms=${SystemClock.uptimeMillis() - start} ok=$ok path=$path")
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var alpha by remember(url) { mutableFloatStateOf(1f) }
    AsyncImage(
        model = if (fadeIn == null) url else remember(url) { ImageRequest.Builder(context).data(url).crossfade(false).build() },
        contentDescription = null,
        imageLoader = images.loader,
        modifier = if (fadeIn == null) modifier else modifier.graphicsLayer {
            this.alpha = alpha
            // One picture is one draw (crossfade off above), so alpha on the draw gives the same pixels as a buffer; see HomeRows.kt's picture.
            if (SpeedExperiments.fixA) compositingStrategy = CompositingStrategy.ModulateAlpha
        },
        alignment = alignment,
        contentScale = contentScale,
        onSuccess = { state ->
            log(true)
            if (fadeIn?.invoke() == true && state.result.dataSource != DataSource.MEMORY_CACHE) {
                alpha = 0f
                scope.launch { animate(0f, 1f, animationSpec = tween(200, easing = LinearEasing)) { value, _ -> alpha = value } }
            }
            onSuccess()
        },
        onError = {
            log(false)
            onError()
        },
    )
}
