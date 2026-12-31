package com.edayaz.tv

import android.content.Context
import android.view.ContextThemeWrapper
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.SessionProvider

internal class EdayazCastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions =
        CastOptions.Builder()
            .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
            .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

internal object TvCastSupport {
    fun isConnected(context: Context): Boolean = runCatching {
        CastContext.getSharedInstance(context).sessionManager.currentCastSession?.isConnected == true
    }.getOrDefault(false)

    fun routeButton(context: Context): MediaRouteButton {
        // Never inherit the Compose/Activity window theme here. On Android 16 its
        // colorBackground can resolve to transparent (#00000000), which makes
        // MediaRouterThemeHelper.calculateContrast throw during MediaRouteButton init.
        // Start from the application context and apply a dedicated opaque theme.
        val appContext = context.applicationContext
        val themedContext = ContextThemeWrapper(appContext, R.style.CastButtonTheme).apply {
            theme.applyStyle(R.style.CastButtonTheme, true)
        }
        return MediaRouteButton(themedContext).also { button ->
            CastButtonFactory.setUpMediaRouteButton(themedContext, button)
        }
    }

    fun play(context: Context, url: String, title: String): Boolean = runCatching {
        val session = CastContext.getSharedInstance(context).sessionManager.currentCastSession
        val client = session?.remoteMediaClient ?: return false
        val lower = url.lowercase(java.util.Locale.ROOT)
        val contentType = when {
            lower.substringBefore('?').endsWith(".mpd") -> "application/dash+xml"
            lower.substringBefore('?').endsWith(".mp4") -> "video/mp4"
            lower.substringBefore('?').endsWith(".m3u8") -> "application/x-mpegURL"
            else -> "application/x-mpegURL"
        }
        val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_TV_SHOW).apply {
            putString(MediaMetadata.KEY_TITLE, title)
        }
        val info = MediaInfo.Builder(url)
            .setStreamType(MediaInfo.STREAM_TYPE_LIVE)
            .setContentType(contentType)
            .setMetadata(metadata)
            .build()
        client.load(info, true)
        true
    }.getOrDefault(false)

    fun pause(context: Context) {
        runCatching { CastContext.getSharedInstance(context).sessionManager.currentCastSession?.remoteMediaClient?.pause() }
    }
    fun resume(context: Context) {
        runCatching { CastContext.getSharedInstance(context).sessionManager.currentCastSession?.remoteMediaClient?.play() }
    }
    fun toggle(context: Context) {
        runCatching {
            val client = CastContext.getSharedInstance(context).sessionManager.currentCastSession?.remoteMediaClient ?: return
            if (client.isPlaying) client.pause() else client.play()
        }
    }
    fun adjustVolume(context: Context, delta: Float) {
        runCatching {
            val session = CastContext.getSharedInstance(context).sessionManager.currentCastSession ?: return
            session.volume = (session.volume + if (delta < 0f) 0.05 else -0.05).coerceIn(0.0, 1.0)
        }
    }
}
