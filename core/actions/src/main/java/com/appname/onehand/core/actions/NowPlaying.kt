package com.appname.onehand.core.actions

import android.content.ComponentName
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import com.appname.onehand.core.data.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NowPlayingState(
    val active: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val packageName: String? = null,
    val playing: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val positionUpdatedAt: Long = 0L,
    val speed: Float = 1f,
    val art: Bitmap? = null,
) {
    fun currentPosition(now: Long = SystemClock.elapsedRealtime()): Long {
        if (!playing) return positionMs
        val p = positionMs + ((now - positionUpdatedAt) * speed).toLong()
        return if (durationMs > 0) p.coerceIn(0L, durationMs) else p
    }
}

/** Bridges the notification listener (media sessions, clearing notifications) to the rest of the app. */
object NowPlayingBridge {
    private val main = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(NowPlayingState())
    val state: StateFlow<NowPlayingState> = _state.asStateFlow()

    @Volatile
    internal var listener: NotificationListenerService? = null

    private var controller: MediaController? = null

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() {
            setController(null)
        }
    }

    val connected: Boolean get() = listener != null

    fun clearAllNotifications(): Boolean {
        val l = listener ?: return false
        return runCatching { l.cancelAllNotifications(); true }.getOrDefault(false)
    }

    /**
     * Clears every notification that can be cleared. When the listener is not connected (it was killed, or access was just
     * granted) it is asked to reconnect and waited for. Ongoing notifications (music, calls) stay, like the system's own button.
     */
    suspend fun clearAllNotifications(context: android.content.Context): Boolean {
        if (listener == null) {
            runCatching { NotificationListenerService.requestRebind(ComponentName(context, MediaNotificationListener::class.java)) }
            repeat(15) { if (listener == null) kotlinx.coroutines.delay(200) }
        }
        val l = listener ?: return false
        return runCatching {
            l.cancelAllNotifications()
            // Some devices ignore the bulk call: cancel what is left one by one.
            val left = l.activeNotifications.orEmpty().filter { it.isClearable }
            if (left.isNotEmpty()) l.cancelNotifications(left.map { it.key }.toTypedArray())
            true
        }.getOrDefault(false)
    }

    internal fun onSessions(controllers: List<MediaController>) {
        val best = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull()
        if (best?.sessionToken != controller?.sessionToken) setController(best)
    }

    private fun setController(c: MediaController?) {
        controller?.unregisterCallback(callback)
        controller = c
        c?.registerCallback(callback, main)
        publish()
    }

    private fun publish() {
        val c = controller
        if (c == null) {
            _state.value = NowPlayingState()
            return
        }
        val md = c.metadata
        val pb = c.playbackState
        _state.value = NowPlayingState(
            active = true,
            title = md?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
            artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty(),
            packageName = c.packageName,
            playing = pb?.state == PlaybackState.STATE_PLAYING,
            durationMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
            positionMs = pb?.position ?: 0L,
            positionUpdatedAt = pb?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
            speed = pb?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
            art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART),
        )
    }

    fun playPause() {
        val c = controller ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
    }

    fun next() = controller?.transportControls?.skipToNext()
    fun previous() = controller?.transportControls?.skipToPrevious()
    fun seekTo(ms: Long) = controller?.transportControls?.seekTo(ms)

    internal fun attach(service: NotificationListenerService, manager: MediaSessionManager?, component: ComponentName) {
        listener = service
        runCatching { onSessions(manager?.getActiveSessions(component).orEmpty()) }
            .onFailure { AppLog.log("Media", "Cannot read sessions: ${it.message}") }
    }

    internal fun detach() {
        listener = null
        setController(null)
    }
}

/** Notification listener: needed for "Clear notifications" and the Now playing module. */
class MediaNotificationListener : NotificationListenerService() {
    private var manager: MediaSessionManager? = null
    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        NowPlayingBridge.onSessions(list.orEmpty())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        val component = ComponentName(this, MediaNotificationListener::class.java)
        manager = getSystemService(MediaSessionManager::class.java)
        runCatching { manager?.addOnActiveSessionsChangedListener(sessionsListener, component) }
        NowPlayingBridge.attach(this, manager, component)
        NotificationBridge.attach(this)
    }

    override fun onNotificationPosted(sbn: android.service.notification.StatusBarNotification?) = NotificationBridge.refresh()

    override fun onNotificationRemoved(sbn: android.service.notification.StatusBarNotification?) = NotificationBridge.refresh()

    override fun onListenerDisconnected() {
        runCatching { manager?.removeOnActiveSessionsChangedListener(sessionsListener) }
        NowPlayingBridge.detach()
        NotificationBridge.detach()
        super.onListenerDisconnected()
    }
}
