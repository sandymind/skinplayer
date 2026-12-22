package id.my.sandymind.skinplayer.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import com.google.android.gms.cast.framework.CastContext
import id.my.sandymind.skinplayer.cast.CastServer
import id.my.sandymind.skinplayer.cast.CastState
import id.my.sandymind.skinplayer.sync.SyncManager
import id.my.sandymind.skinplayer.ui.Prefs
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import id.my.sandymind.skinplayer.MainActivity
import id.my.sandymind.skinplayer.library.MusicLibrary

/** Hosts the player so music keeps going in the background, with notification, lock screen and headset controls. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var local: ExoPlayer
    /** Plays on a Cast device; the session switches to it while a cast is on. */
    private var cast: CastPlayer? = null
    private var castBase: String? = null
    private var castSpectrum: CastSpectrum? = null
    private lateinit var queue: QueueStore
    private val castQueue = CastQueue<MediaItem> { it.mediaId }
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val savePosition = object : Runnable {
        override fun run() {
            session?.player?.let { if (it.isPlaying) queue.saveState(it) }
            handler.postDelayed(this, 5_000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val player: ExoPlayer = ExoPlayer.Builder(this, spectrumRenderers(this))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // pause when headphones are unplugged
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.repeatMode = Player.REPEAT_MODE_ALL
        queue = QueueStore(this)
        queue.load()?.let { saved ->
            player.setMediaItems(saved.items, saved.index, saved.positionMs)
            player.shuffleModeEnabled = saved.shuffle
            player.repeatMode = saved.repeat
            player.prepare() // ready to continue, but stays paused
        }
        PlayStats.init(this)
        SyncManager.init(this)
        CastState.eqDelayMs = Prefs(this).castEqDelay
        local = player
        val listener = object : Player.Listener {
            // Leaving a song: finished or heard for a while counts as played, an early "next" as a skip.
            override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                val id = old.mediaItem?.mediaId ?: return
                if (old.mediaItemIndex == new.mediaItemIndex && reason != Player.DISCONTINUITY_REASON_AUTO_TRANSITION) return
                when (reason) {
                    Player.DISCONTINUITY_REASON_AUTO_TRANSITION -> PlayStats.record(id, heard = true)
                    Player.DISCONTINUITY_REASON_SEEK, Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT ->
                        PlayStats.record(id, heard = old.positionMs >= PlayStats.HEARD_MS)
                    // A new list picked while this one played: heard if it ran long enough, never a skip.
                    Player.DISCONTINUITY_REASON_REMOVE -> if (old.positionMs >= PlayStats.HEARD_MS) PlayStats.record(id, heard = true)
                }
            }

            // While music plays, the Sync button in MediaTools on the PC is heard with the app closed too.
            override fun onIsPlayingChanged(isPlaying: Boolean) = SyncManager.setActive("play", isPlaying)

            override fun onEvents(p: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_TIMELINE_CHANGED)) itemsOf(p)?.let(queue::saveItems)
                if (events.containsAny(
                        Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED,
                    )) queue.saveState(p)
            }
        }
        player.addListener(listener)
        // Without Google Play services there is no casting; the phone just plays.
        cast = runCatching { CastPlayer(CastContext.getSharedInstance(this)) }.getOrNull()?.apply {
            addListener(listener)
            setSessionAvailabilityListener(object : SessionAvailabilityListener {
                override fun onCastSessionAvailable() = toCast()
                override fun onCastSessionUnavailable() = toLocal()
            })
        }
        handler.postDelayed(savePosition, 5_000)

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setCallback(object : MediaSession.Callback {
                override fun onSetMediaItems(
                    mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
                    startIndex: Int, startPositionMs: Long,
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    if (mediaSession.player === cast) castQueue.set(mediaItems.map { MusicLibrary.resolve(it) })
                    return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
                }

                // Items from a controller arrive without their URI: rebuild them from the mediaId.
                override fun onAddMediaItems(
                    mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> =
                    Futures.immediateFuture(mediaItems.map { MusicLibrary.resolve(it) }.let { items ->
                        // While casting, the device fetches songs from the phone's little web server.
                        val base = castBase?.takeIf { mediaSession.player === cast } ?: return@let items
                        castQueue.add(items)
                        items.map { forCast(it, base) }
                    }.toMutableList())

                // Headset play button or the system's "resume" card after the service was gone.
                override fun onPlaybackResumption(
                    mediaSession: MediaSession, controller: MediaSession.ControllerInfo,
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val saved = queue.load()
                        ?: return Futures.immediateFailedFuture(UnsupportedOperationException("Nothing to resume"))
                    return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(saved.items, saved.index, saved.positionMs))
                }
            })
            .build()
    }

    /** The whole queue of [p]; null when a Cast device's list says nothing useful about it. */
    private fun itemsOf(p: Player): List<MediaItem>? {
        if (p !== cast) return (0 until p.mediaItemCount).map { p.getMediaItemAt(it) }
        val t = p.currentTimeline
        val w = Timeline.Window()
        return castQueue.resolve((0 until t.windowCount).map { t.getWindow(it, w); w.uid to w.mediaItem.mediaId })
    }

    private fun forCast(item: MediaItem, base: String): MediaItem {
        val id = item.mediaId
        return item.buildUpon()
            .setUri(CastServer.audioUrl(base, id))
            .setMimeType(contentResolver.getType(android.net.Uri.parse(id)) ?: "audio/mpeg")
            .setMediaMetadata(item.mediaMetadata.buildUpon().setArtworkUri(android.net.Uri.parse(CastServer.artUrl(base, id))).build())
            .build()
    }

    /** Moves the queue, the song and its position to the Cast device. */
    private fun toCast() {
        val c = cast ?: return
        val s = session ?: return
        val base = CastServer.start(this) ?: return
        castBase = base
        val phone = (0 until local.mediaItemCount).map { local.getMediaItemAt(it) }
        castQueue.set(phone)
        val items = phone.map { forCast(it, base) }
        if (items.isNotEmpty()) {
            c.repeatMode = local.repeatMode // sent along with the list; set afterwards it is lost
            c.setMediaItems(items, local.currentMediaItemIndex, local.currentPosition.coerceAtLeast(0))
            c.playWhenReady = local.playWhenReady
            c.prepare()
        }
        local.pause()
        s.player = c
        castSpectrum = CastSpectrum(this, c).also { it.start() }
        CastState.device = runCatching { CastContext.getSharedInstance(this).sessionManager.currentCastSession?.castDevice?.friendlyName }.getOrNull() ?: "TV"
    }

    /** Back to the phone, paused where the Cast device was. */
    private fun toLocal() {
        val c = cast ?: return
        val s = session ?: return
        castSpectrum?.stop(); castSpectrum = null
        if (s.player === c) {
            // The device names only a few songs, or none once it has gone: go on from what was saved while casting.
            queue.load()?.let { saved ->
                val same = c.currentMediaItem?.mediaId == saved.items[saved.index].mediaId
                local.setMediaItems(saved.items, saved.index, if (same) c.currentPosition.coerceAtLeast(0) else saved.positionMs)
                local.repeatMode = saved.repeat
                local.prepare()
            }
            local.pause()
            s.player = local
        }
        castBase = null
        CastServer.stop()
        CastState.device = null
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    // Swiping the app away while paused ends the service; while playing, it keeps going.
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(savePosition)
        session?.player?.let { queue.saveState(it) }
        castSpectrum?.stop(); castSpectrum = null
        cast?.run { setSessionAvailabilityListener(null); release() }
        SyncManager.setActive("play", false)
        CastServer.stop()
        CastState.device = null
        local.release()
        session?.release()
        session = null
        super.onDestroy()
    }
}
