package nu.fourz.castachio.receiver

import android.view.Surface
import io.github.seancheung.airplayer.bridge.RaopCallbackHandler
import io.github.seancheung.airplayer.renderer.VideoRenderer
import nu.fourz.castachio.Receiver

private const val UNITY_GAIN_DB = 0f

/** Native callbacks arrive on separate control, audio and video threads. */
internal class PlaybackSession(
    private val player: Receiver.Playback,
    private val audio: AudioOutput = StreamAudio()
) : RaopCallbackHandler {
    private val video = VideoRenderer()
    // AudioTrack.write can block for multiple video frames. Never hold the session lock while feeding it.
    private val audioLock = Any()
    private var streamAudioEnabled = false
    private var connections = 0
    private var track = Track()
    private var mode = Mode.IDLE
    private enum class Mode { IDLE, PAIRING, MUSIC, FRAMES, DIRECT }

    fun setSurface(surface: Surface?) = video.setSurface(surface)

    @Synchronized
    override fun onConnectionInit() {
        connections++
        if (connections == 1 && mode != Mode.DIRECT) {
            synchronized(audioLock) { streamAudioEnabled = true }
        }
    }

    @Synchronized
    override fun onConnectionDestroy() {
        if (connections == 0) return
        connections--
        if (connections > 0) return
        // iOS closes the PIN request socket while the password prompt is still open.
        if (mode == Mode.PAIRING) {
            synchronized(audioLock) { streamAudioEnabled = false }
            return
        }
        release()
        player.pin("")
        player.stop()
    }

    @Synchronized
    fun release() {
        mode = Mode.IDLE
        track = Track()
        synchronized(audioLock) {
            streamAudioEnabled = false
            audio.release()
            // AirPlayer keeps its last volume across release, even when the sender was muted.
            if (connections == 0) audio.setVolume(UNITY_GAIN_DB)
        }
        video.release()
    }

    @Synchronized
    override fun onDisplayPin(pin: String) {
        if (mode != Mode.IDLE && mode != Mode.PAIRING) return
        mode = Mode.PAIRING
        player.pin(pin)
    }

    @Synchronized
    override fun onAudioFormat(ct: Int, spf: Int, usingScreen: Boolean) {
        if (!acceptsStream()) return
        if (!usingScreen) return onAudioOnly(true)
        if (mode == Mode.PAIRING) {
            mode = Mode.IDLE
            player.pin("")
        }
        if (mode == Mode.IDLE) player.connected()
    }

    // UxPlay reports the last control socket closed before joining the audio and mirror threads.
    private fun acceptsStream() = connections > 0 && mode != Mode.DIRECT

    @Synchronized
    override fun onAudioOnly(audioOnly: Boolean) {
        if (!acceptsStream() || !audioOnly || mode == Mode.MUSIC) return
        if (mode == Mode.PAIRING) player.pin("")
        if (mode == Mode.FRAMES) video.release()
        mode = Mode.MUSIC
        player.audio(track.title, track.artist)
    }

    @Synchronized
    override fun onMetadata(data: ByteArray) {
        if (!acceptsStream()) return
        val next = Track.read(data)
        if (next == track) return
        track = next
        if (mode == Mode.MUSIC) player.audio(track.title, track.artist)
    }

    override fun onAudioData(data: ByteArray, ct: Int, ntpTimeNs: Long, seqNum: Int) {
        synchronized(audioLock) {
            if (streamAudioEnabled) audio.feedAudio(data, ct, ntpTimeNs)
        }
    }

    override fun onVolumeChange(volume: Float) = synchronized(audioLock) {
        if (streamAudioEnabled) audio.setVolume(volume)
    }

    @Synchronized
    override fun onVideoSize(srcW: Float, srcH: Float, w: Float, h: Float) {
        if (!acceptsStream() || w <= 0 || h <= 0) return
        mode = Mode.FRAMES
        video.setResolution(w.toInt(), h.toInt())
        player.pin("")
        player.video(w.toInt(), h.toInt())
    }

    @Synchronized
    override fun onVideoData(data: ByteArray, ntpTimeNs: Long, isH265: Boolean) {
        if (!acceptsStream()) return
        if (mode != Mode.FRAMES) onVideoSize(0f, 0f, 1920f, 1080f)
        video.feedFrame(data, ntpTimeNs, isH265)
    }

    @Synchronized
    override fun onVideoPlay(location: String, startPosition: Float) {
        release()
        mode = Mode.DIRECT
        player.pin("")
        player.play(location, startPosition.toDouble().coerceAtLeast(0.0))
    }

    @Synchronized
    override fun onVideoStop() {
        if (mode != Mode.DIRECT) return
        mode = Mode.IDLE
        synchronized(audioLock) { streamAudioEnabled = connections > 0 }
        player.stop()
    }

    override fun onVideoRate(rate: Float) = if (rate > 0) player.resume() else player.pause()
    override fun onVideoScrub(position: Float) = player.seek(position.toDouble().coerceAtLeast(0.0))
    override fun onVideoPlaylistRemove() = player.status().positionSeconds.coerceAtLeast(0.0).toFloat()

    override fun onVideoPlaybackInfo(): DoubleArray {
        val status = player.status()
        val ready = if (status.ready) 1.0 else 0.0
        val rate = if (status.playing) 1.0 else 0.0
        val duration = status.durationSeconds
        val position = when {
            duration < 0 -> 0.0
            status.ready -> status.positionSeconds
            else -> -1.0
        }
        // AirPlayer reads nine ordered doubles, with negative duration signaling completion.
        return doubleArrayOf(duration, position, rate, ready, 1 - ready, 0.0, ready, 0.0, duration.coerceAtLeast(0.0))
    }

    override fun onConnectionReset(reason: Int) = Unit
    override fun onCoverArt(data: ByteArray) = Unit
    override fun onProgress(start: Long, curr: Long, end: Long) = Unit
    override fun onDacpId(dacpId: String, activeRemote: String) = Unit
    override fun onPhoto(data: ByteArray, assetKey: String, action: String, transition: String) = Unit
}
