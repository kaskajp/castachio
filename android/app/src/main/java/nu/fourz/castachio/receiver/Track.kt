package nu.fourz.castachio.receiver

import java.nio.ByteBuffer

internal data class Track(val title: String = "", val artist: String = "") {
    companion object {
        private const val HEADER_BYTES = 8
        private const val MAX_FIELD_BYTES = 1024

        fun read(data: ByteArray): Track {
            val tags = ByteBuffer.wrap(data)
            var title = ""
            var artist = ""
            while (tags.remaining() >= HEADER_BYTES) {
                val name = String(ByteArray(4).also(tags::get), Charsets.US_ASCII)
                val size = tags.int
                if (size !in 0..tags.remaining()) break
                if (name == "mlit" || name == "mlcl" || name == "mcon") {
                    tags.limit(tags.position() + size)
                    continue
                }
                if (size <= MAX_FIELD_BYTES && (name == "minm" || name == "asar")) {
                    val text = String(data, tags.position(), size, Charsets.UTF_8).trim()
                    if (name == "minm") title = text else artist = text
                }
                tags.position(tags.position() + size)
            }
            return Track(title, artist)
        }
    }
}
