package nu.fourz.castachio.receiver

import android.view.Surface
import io.github.seancheung.airplayer.bridge.NativeBridge
import nu.fourz.castachio.Receiver
import java.io.File
import java.io.IOException

/** Owns one foreground AirPlayer instance and its matching DNS-SD records. */
class AirPlayReceiver(
    private val name: String,
    deviceId: String,
    playback: Receiver.Playback,
    privateDirectory: File
) : Receiver {
    private val address = deviceId.split(':').map { it.toInt(16).toByte() }.toByteArray()
    private val identity = File(privateDirectory, "airplay.pem")
    private val session = PlaybackSession(playback)
    private var handle = 0L
    private var listening = false

    @Throws(IOException::class)
    override fun start(): List<Receiver.Service> {
        check(handle == 0L)
        require(address.size == 6)
        var started = false
        try {
            handle = NativeBridge.nativeInit(session, address, name, identity.path,
                nohold = false, requirePin = true)
            if (handle == 0L) throw IOException("Could not initialize AirPlay")
            NativeBridge.nativeSetDisplaySize(handle, 1920, 1080, 60)
            NativeBridge.nativeSetHlsEnabled(handle, true)
            NativeBridge.nativeSetCodecs(handle, alac = true, aac = true)
            val port = NativeBridge.nativeStart(handle, 7000)
            if (port <= 0) throw IOException("Could not listen for AirPlay")
            listening = true
            val services = listOf(
                service("_airplay._tcp", port, NativeBridge.nativeGetServerName(handle),
                    NativeBridge.nativeGetAirplayTxtRecords(handle)),
                service("_raop._tcp", port, NativeBridge.nativeGetRaopServiceName(handle),
                    NativeBridge.nativeGetRaopTxtRecords(handle))
            )
            started = true
            return services
        } catch (error: LinkageError) {
            throw IOException("AirPlay runtime unavailable on this device", error)
        } finally {
            if (!started) close()
        }
    }

    private fun service(type: String, port: Int, label: String?, records: Map<String, String>?): Receiver.Service {
        if (label.isNullOrBlank() || records.isNullOrEmpty()) {
            throw IOException("Missing discovery data for $type")
        }
        return Receiver.Service(label, type, port, records)
    }

    override fun setSurface(surface: Surface?) = session.setSurface(surface)

    override fun close() {
        if (listening) NativeBridge.nativeStop(handle)
        listening = false
        if (handle != 0L) NativeBridge.nativeDestroy(handle)
        handle = 0L
        session.release()
    }
}
