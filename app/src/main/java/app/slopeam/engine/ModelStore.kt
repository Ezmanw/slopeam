package app.slopeam.engine

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ModelMeta(
    val frames: Int, val size: Int, val text: String, val maxTokens: Int,
    val bos: Int, val sep: Int, val hashOffset: Long, val hashBuckets: Long, val maxBytes: Int,
    val shift: Float, val cfgScale: Float, val fps: Int,
)

class ModelPack(val meta: ModelMeta, val model: File)

/** Downloads model packs from this repo's GitHub releases into app storage, once. */
class ModelStore(context: Context) {
    private val dir = File(context.filesDir, "models/$RELEASE").apply { mkdirs() }

    fun ensure(onProgress: (Float) -> Unit): ModelPack {
        val json = fetch("movetoy.json") {}
        val m = JSONObject(json.readText())
        val meta = ModelMeta(
            frames = m.getInt("frames"), size = m.getInt("size"), text = m.getString("text"),
            maxTokens = m.getInt("max_tokens"), bos = m.getInt("bos"), sep = m.getInt("sep"),
            hashOffset = m.getLong("hash_offset"), hashBuckets = m.getLong("hash_buckets"),
            maxBytes = m.getInt("max_bytes"), shift = m.getDouble("shift").toFloat(),
            cfgScale = m.getDouble("cfg_scale").toFloat(), fps = m.getInt("fps"),
        )
        val model = fetch(m.getJSONObject("files").getString("int8"), onProgress)
        return ModelPack(meta, model)
    }

    private fun fetch(name: String, onProgress: (Float) -> Unit): File {
        val target = File(dir, name)
        if (target.exists() && target.length() > 0) return target
        val part = File(dir, "$name.part")
        val conn = URL("$BASE/$name").openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        try {
            if (conn.responseCode !in 200..299) error("Model download failed (${conn.responseCode})")
            val total = conn.contentLengthLong.takeIf { it > 0 }
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total != null) onProgress(done.toFloat() / total)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        part.renameTo(target)
        return target
    }

    companion object {
        const val RELEASE = "models-movetoy-v2"
        const val BASE = "https://github.com/Ezmanw/slopeam/releases/download/$RELEASE"
    }
}
