package nu.fourz.castachio.receiver

import nu.fourz.castachio.Receiver
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal class PlaybackSessionTest {
    private val player = RecordingPlayer()
    private val session = PlaybackSession(player)

    @Test
    fun videoFramesReachThePlayerWhileAudioIsBlocked() {
        val writing = CountDownLatch(1)
        val writable = CountDownLatch(1)
        val receiver = PlaybackSession(player, TestAudio {
            writing.countDown()
            writable.await()
        })
        receiver.onConnectionInit()
        val threads = Executors.newFixedThreadPool(2)
        try {
            val audio = threads.submit { receiver.onAudioData(byteArrayOf(1), 8, 0, 0) }
            assertTrue(writing.await(1, TimeUnit.SECONDS))
            val video = threads.submit { receiver.onVideoData(byteArrayOf(1), 0, false) }
            video.get(1, TimeUnit.SECONDS)
            assertTrue(player.videoVisible)
            writable.countDown()
            audio.get(1, TimeUnit.SECONDS)
        } finally {
            writable.countDown()
            threads.shutdownNow()
        }
    }

    @Test
    fun lateAudioCannotRestartPlaybackDuringDirectVideoOrAfterDisconnect() {
        var writes = 0
        val receiver = PlaybackSession(player, TestAudio { writes++ })
        receiver.onConnectionInit()
        receiver.onVideoPlay("https://example.test/clip.mp4", 0f)
        receiver.onAudioData(byteArrayOf(1), 8, 0, 0)
        assertEquals(0, writes)
        receiver.onVideoStop()
        receiver.onAudioData(byteArrayOf(1), 8, 1, 1)
        assertEquals(1, writes)
        receiver.onConnectionDestroy()
        receiver.onAudioData(byteArrayOf(1), 8, 2, 2)
        assertEquals(1, writes)
    }

    @Test
    fun pairingCodeSurvivesTheInitialDisconnectUntilAudioStarts() {
        session.onConnectionInit()
        session.onDisplayPin("0123")
        session.onConnectionDestroy()
        session.onAudioOnly(true)
        assertEquals("0123", player.displayedCode)

        session.onConnectionInit()
        session.onAudioFormat(2, 352, false)
        assertEquals("", player.displayedCode)
        session.onConnectionDestroy()
        assertNull(player.track)
    }

    @Test
    fun lateMirrorCallbacksCannotRestartPlaybackAfterTheLastSocketCloses() {
        session.onConnectionInit()
        session.onVideoSize(1920f, 1080f, 1920f, 1080f)
        session.onConnectionDestroy()
        session.onVideoData(byteArrayOf(1), 0, false)
        session.onAudioOnly(true)
        assertFalse(player.videoVisible)
        assertNull(player.track)
    }

    @Test
    fun metadataFromAClosingStreamCannotReachTheNextSender() {
        session.onConnectionInit()
        session.onAudioOnly(true)
        session.onConnectionDestroy()
        session.onMetadata(tag("minm", "Previous track".toByteArray()))
        session.onConnectionInit()
        session.onAudioOnly(true)
        assertEquals(Track(), player.track)
    }

    @Test
    fun aMutedSenderCannotSilenceTheNextSender() {
        val output = TestAudio {}
        val receiver = PlaybackSession(player, output)
        receiver.onConnectionInit()
        receiver.onVolumeChange(-144f)
        assertEquals(-144f, output.volumeDb)
        receiver.onConnectionDestroy()
        receiver.onVolumeChange(-144f)
        receiver.onConnectionInit()
        receiver.onAudioFormat(2, 352, false)
        assertEquals(0f, output.volumeDb)
    }

    @Test
    fun musicUpdatesInsideAListingReplaceThePreviousTrack() {
        session.onConnectionInit()
        session.onAudioOnly(true)
        session.onMetadata(tag("mlit", tag("minm", "First".toByteArray()) + tag("asar", "Guest".toByteArray())))
        session.onMetadata(tag("mcon", tag("mlcl", tag("mlit", tag("minm", "Next".toByteArray())))))
        assertEquals(Track("Next"), player.track)
    }

    @Test
    fun directVideoCannotLeakMusicMetadataIntoALaterAudioStream() {
        session.onConnectionInit()
        session.onVideoPlay("https://example.test/clip.mp4", 0f)
        session.onMetadata(tag("minm", "Stale".toByteArray()))
        session.onVideoStop()
        session.onAudioOnly(true)
        assertEquals(Track(), player.track)
    }

    @Test
    fun metadataBeforeAudioAppearsOnlyForItsSender() {
        session.onConnectionInit()
        session.onMetadata(tag("mlit", tag("minm", "Låt".toByteArray()) + tag("asar", "Åsa".toByteArray())))
        assertNull(player.track)
        session.onAudioFormat(2, 352, false)
        assertEquals(Track("Låt", "Åsa"), player.track)

        session.onConnectionDestroy()
        session.onConnectionInit()
        session.onAudioOnly(true)
        assertEquals(Track(), player.track)
    }

    @Test
    fun malformedMetadataCannotReadBeyondItsContainer() {
        val invalid = tag("mlit", tag("minm", "Song".toByteArray()).dropLast(1).toByteArray())
        assertEquals(Track(), Track.read(invalid + tag("asar", "Other".toByteArray())))
    }

    @Test
    fun closingAuxiliaryConnectionKeepsTheMovieUntilLastDisconnect() {
        session.onConnectionInit()
        session.onConnectionInit()
        session.onVideoPlay("https://example.test/clip.mp4", 3.5f)
        session.onAudioOnly(true)
        session.onConnectionDestroy()
        assertEquals(3.5, player.position)
        assertNull(player.track)
        session.onConnectionDestroy()
        assertNull(player.position)
    }

    @Test
    fun directPlaybackReportsSenderTimelineAndCompletion() {
        session.onVideoPlay("https://example.test/clip.mp4", 0f)
        session.onVideoScrub(4.5f)
        session.onVideoRate(0f)
        assertArrayEquals(doubleArrayOf(12.0, 4.5, 0.0, 1.0, 0.0, 0.0, 1.0, 0.0, 12.0),
            session.onVideoPlaybackInfo())
        session.onVideoRate(1f)
        assertEquals(1.0, session.onVideoPlaybackInfo()[2])
        player.finished = true
        assertEquals(-1.0, session.onVideoPlaybackInfo()[0])
    }

    private fun tag(name: String, data: ByteArray): ByteArray =
        ByteBuffer.allocate(8 + data.size).put(name.toByteArray()).putInt(data.size).put(data).array()

    private class TestAudio(private val write: () -> Unit) : AudioOutput {
        var volumeDb = 0f
        override fun feedAudio(data: ByteArray, ct: Int, ntpTimeNs: Long) = write()
        override fun setVolume(volume: Float) { volumeDb = volume }
        override fun release() = Unit
    }

    private class RecordingPlayer : Receiver.Playback {
        var videoVisible = false
        var displayedCode = ""
        var track: Track? = null
        var position: Double? = null
        var finished = false
        var playing = false

        override fun audio(title: String, artist: String) { track = Track(title, artist) }
        override fun play(url: String, startSeconds: Double) { position = startSeconds }
        override fun stop() {
            videoVisible = false
            position = null
            track = null
            displayedCode = ""
        }
        override fun pause() { playing = false }
        override fun resume() { playing = true }
        override fun seek(seconds: Double) { position = seconds }
        override fun status() = Receiver.Status(position ?: -1.0, if (finished) -1.0 else 12.0, playing, !finished)
        override fun error(message: String) = throw AssertionError(message)
        override fun connected() = Unit
        override fun video(width: Int, height: Int) { videoVisible = true }
        override fun pin(code: String) { displayedCode = code }
    }
}
