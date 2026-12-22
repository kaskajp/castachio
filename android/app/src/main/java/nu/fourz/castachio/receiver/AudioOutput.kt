package nu.fourz.castachio.receiver

import io.github.seancheung.airplayer.renderer.AudioRenderer

internal interface AudioOutput {
    fun feedAudio(data: ByteArray, ct: Int, ntpTimeNs: Long)
    fun setVolume(volume: Float)
    fun release()
}

internal class StreamAudio : AudioOutput {
    private val renderer = AudioRenderer()

    override fun feedAudio(data: ByteArray, ct: Int, ntpTimeNs: Long) =
        renderer.feedAudio(data, ct, ntpTimeNs)

    override fun setVolume(volume: Float) = renderer.setVolume(volume)
    override fun release() = renderer.release()
}
