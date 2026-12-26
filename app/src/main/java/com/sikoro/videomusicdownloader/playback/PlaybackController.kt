package com.sikoro.videomusicdownloader.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Thin controller used by the UI. The actual player lives in [PlaybackService]. */
class PlaybackController(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var controller: MediaController? = null

    val connected = MutableStateFlow(false)
    val isPlaying = MutableStateFlow(false)
    val positionMs = MutableStateFlow(0L)
    val durationMs = MutableStateFlow(0L)
    val currentMediaId = MutableStateFlow<String?>(null)
    val shuffle = MutableStateFlow(false)
    val repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val volume = MutableStateFlow(1f)

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlayingValue: Boolean) {
            isPlaying.value = isPlayingValue
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromPlayer()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            currentMediaId.value = mediaItem?.mediaId
            syncFromPlayer()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            shuffle.value = shuffleModeEnabled
        }

        override fun onRepeatModeChanged(repeatModeValue: Int) {
            repeatMode.value = repeatModeValue
        }

        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer()
        }
    }

    init {
        connect()
        scope.launch {
            while (isActive) {
                val c = controller
                if (c != null) {
                    try {
                        positionMs.value = c.currentPosition.coerceAtLeast(0L)
                        val dur = c.duration
                        durationMs.value = if (dur > 0) dur else 0L
                    } catch (_: Exception) {
                        // Controller may be releasing.
                    }
                }
                delay(500)
            }
        }
    }

    fun connect() {
        if (controller != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                try {
                    val c = future.get()
                    c.addListener(listener)
                    controller = c
                    connected.value = true
                    syncFromPlayer()
                } catch (_: Exception) {
                    connected.value = false
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun syncFromPlayer() {
        val c = controller ?: return
        isPlaying.value = c.isPlaying
        shuffle.value = c.shuffleModeEnabled
        repeatMode.value = c.repeatMode
        volume.value = c.volume
        val id = c.currentMediaItem?.mediaId
        if (id != null) currentMediaId.value = id
    }

    fun playTracks(entries: List<Pair<String, String>>, startIndex: Int, titles: Map<String, Pair<String, String>>) {
        val c = controller ?: return
        val items = entries.map { (mediaId, uri) ->
            val meta = titles[mediaId]
            val metadata = MediaMetadata.Builder()
                .setTitle(meta?.first ?: "")
                .setArtist(meta?.second ?: "")
                .build()
            MediaItem.Builder()
                .setMediaId(mediaId)
                .setUri(Uri.parse(uri))
                .setMediaMetadata(metadata)
                .build()
        }
        if (items.isEmpty()) return
        c.setMediaItems(items, startIndex.coerceIn(0, items.lastIndex), 0L)
        c.prepare()
        c.play()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.mediaItemCount == 0) return
            c.play()
        }
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        controller?.seekToPreviousMediaItem()
    }

    fun seekTo(millis: Long) {
        controller?.seekTo(millis.coerceAtLeast(0L))
    }

    fun stop() {
        val c = controller ?: return
        c.stop()
        c.clearMediaItems()
        currentMediaId.value = null
        isPlaying.value = false
        positionMs.value = 0L
        durationMs.value = 0L
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setVolume(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        controller?.volume = clamped
        volume.value = clamped
    }

    fun currentQueueIds(): List<String> {
        val c = controller ?: return emptyList()
        val ids = mutableListOf<String>()
        for (i in 0 until c.mediaItemCount) {
            c.getMediaItemAt(i).mediaId?.let { ids.add(it) }
        }
        return ids
    }

    fun removeFromQueue(mediaId: String) {
        val c = controller ?: return
        for (i in 0 until c.mediaItemCount) {
            if (c.getMediaItemAt(i).mediaId == mediaId) {
                c.removeMediaItem(i)
                break
            }
        }
    }

    fun clearQueue() {
        val c = controller ?: return
        c.clearMediaItems()
        c.stop()
        currentMediaId.value = null
        isPlaying.value = false
        positionMs.value = 0L
        durationMs.value = 0L
    }

    fun release() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        connected.value = false
    }
}
