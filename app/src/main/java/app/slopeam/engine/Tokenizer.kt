package app.slopeam.engine

import java.util.Locale
import java.util.zip.CRC32

/** Port of Movetoy's ByteTokenizer / HybridTokenizer (tiny_video/world.py). */
class Tokenizer(private val meta: ModelMeta) {
    private val word = Regex("[\\p{L}\\p{N}\\p{M}]+")

    fun encode(caption: String): LongArray {
        val bytes = caption.toByteArray(Charsets.UTF_8).map { it.toLong() and 0xFF }
        val ids = mutableListOf(meta.bos.toLong())
        if (meta.text == "hybrid") {
            val b = bytes.take(meta.maxBytes - 1)
            ids += b
            ids += meta.sep.toLong()
            val room = meta.maxTokens - 2 - b.size
            val words = word.findAll(caption).map { bucket(it.value) }.toList()
            ids += words.take(maxOf(0, room))
        } else {
            ids += bytes.take(meta.maxTokens - 1)
        }
        return ids.toLongArray()
    }

    private fun bucket(w: String): Long {
        val crc = CRC32().apply { update(w.lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8)) }.value
        return meta.hashOffset + crc % meta.hashBuckets
    }
}
