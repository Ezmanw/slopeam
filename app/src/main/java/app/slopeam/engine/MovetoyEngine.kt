package app.slopeam.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.Random
import kotlin.coroutines.coroutineContext

/**
 * Movetoy (32x32, 16 frames per 2 s chunk) run with ONNX Runtime.
 * Chunks after the first start from the previous chunk's last frame, partly re-noised,
 * so long clips drift and rot. A picked video's last frame seeds the first chunk the same way.
 */
class MovetoyEngine(private val context: Context) : VideoEngine {
    private val store = ModelStore(context)
    private val clipsDir = File(context.filesDir, "clips").apply { mkdirs() }

    override suspend fun generate(request: GenerationRequest, onEvent: (GenerationEvent) -> Unit) =
        withContext(Dispatchers.Default) {
            try {
                onEvent(GenerationEvent.Progress(Stage.LOADING, 0f))
                val pack = store.ensure { onEvent(GenerationEvent.Progress(Stage.LOADING, it * 0.9f)) }
                val meta = pack.meta
                val env = OrtEnvironment.getEnvironment()
                val opts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
                }
                val frames = mutableListOf<IntArray>()
                env.createSession(pack.model.path, opts).use { session ->
                    val ids = Tokenizer(meta).encode(request.prompt)
                    val rnd = Random(request.seed)
                    val n = 3 * meta.frames * meta.size * meta.size
                    var seedFrame: FloatArray? = request.inputVideo?.let { lastFrame(it, meta.size) }
                    val steps = request.quality.steps
                    val ts = schedule(steps, meta.shift)

                    for (chunk in 0 until request.chunks) {
                        val noise = FloatArray(n) { rnd.nextGaussian().toFloat() }
                        val start = if (seedFrame == null) 0 else (steps * 0.25f).toInt().coerceAtMost(steps - 1)
                        val x = if (seedFrame == null) noise else {
                            val t0 = ts[start]
                            val init = repeatFrame(seedFrame, meta)
                            FloatArray(n) { (1 - t0) * init[it] + t0 * noise[it] }
                        }
                        for (i in start until steps) {
                            coroutineContext.ensureActive()
                            val v = runStep(env, session, x, ts[i], ids, meta, request.maxSlop)
                            val dt = ts[i + 1] - ts[i]
                            for (k in x.indices) x[k] += dt * v[k]
                            val done = (chunk + (i - start + 1f) / (steps - start)) / request.chunks
                            onEvent(GenerationEvent.Progress(Stage.VIDEO, done, chunk))
                        }
                        frames += toFrames(x, meta)
                        seedFrame = lastFrameOf(x, meta)
                    }
                }

                onEvent(GenerationEvent.Progress(Stage.MUXING, 0f))
                val keep = (request.durationSec * meta.fps).coerceAtMost(frames.size)
                val q = request.quality
                val file = File(clipsDir, "slopeam-${System.currentTimeMillis()}.mp4")
                val writer = Mp4Writer(file, q.outWidth, q.outHeight, meta.fps)
                frames.take(keep).forEachIndexed { i, px ->
                    val small = Bitmap.createBitmap(px, meta.size, meta.size, Bitmap.Config.ARGB_8888)
                    val big = Bitmap.createScaledBitmap(small, q.outWidth, q.outHeight, true)
                    writer.add(big)
                    small.recycle(); big.recycle()
                    onEvent(GenerationEvent.Progress(Stage.MUXING, (i + 1f) / keep))
                }
                writer.finish()
                onEvent(GenerationEvent.Done(file))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                onEvent(GenerationEvent.Failed(e.message ?: e.javaClass.simpleName))
            }
        }

    private fun schedule(steps: Int, shift: Float) = FloatArray(steps + 1) {
        val u = 1f - it.toFloat() / steps
        shift * u / (1 + (shift - 1) * u)
    }

    private fun runStep(
        env: OrtEnvironment, session: OrtSession, x: FloatArray, t: Float, ids: LongArray,
        meta: ModelMeta, maxSlop: Boolean,
    ): FloatArray {
        val shape = longArrayOf(1, 3, meta.frames.toLong(), meta.size.toLong(), meta.size.toLong())
        val cfg = if (maxSlop) meta.cfgScale * 3 else meta.cfgScale
        OnnxTensor.createTensor(env, FloatBuffer.wrap(x), shape).use { xt ->
            OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(t)), longArrayOf(1)).use { tt ->
                OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong())).use { tok ->
                    OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(cfg)), longArrayOf(1)).use { cs ->
                        session.run(mapOf("x" to xt, "t" to tt, "tokens" to tok, "cfg_scale" to cs)).use { out ->
                            val buf = (out[0] as OnnxTensor).floatBuffer
                            return FloatArray(buf.remaining()).also { buf.get(it) }
                        }
                    }
                }
            }
        }
    }

    // Layout is [3, T, H, W] in [-1, 1].
    private fun toFrames(x: FloatArray, m: ModelMeta): List<IntArray> {
        val hw = m.size * m.size
        val plane = m.frames * hw
        fun c(v: Float) = ((v.coerceIn(-1f, 1f) + 1f) * 127.5f).toInt()
        return List(m.frames) { f ->
            IntArray(hw) { p ->
                val o = f * hw + p
                Color.rgb(c(x[o]), c(x[plane + o]), c(x[2 * plane + o]))
            }
        }
    }

    private fun lastFrameOf(x: FloatArray, m: ModelMeta): FloatArray {
        val hw = m.size * m.size
        val plane = m.frames * hw
        val last = (m.frames - 1) * hw
        return FloatArray(3 * hw) { i -> x[(i / hw) * plane + last + i % hw] }
    }

    private fun repeatFrame(frame: FloatArray, m: ModelMeta): FloatArray {
        val hw = m.size * m.size
        return FloatArray(3 * m.frames * hw) { i ->
            val ch = i / (m.frames * hw)
            frame[ch * hw + i % hw]
        }
    }

    private fun lastFrame(uri: Uri, size: Int): FloatArray? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            val durUs = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000
            val bmp = r.getFrameAtTime(maxOf(0L, durUs - 100_000), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null
            val small = Bitmap.createScaledBitmap(bmp, size, size, true)
            val px = IntArray(size * size).also { small.getPixels(it, 0, size, 0, 0, size, size) }
            val hw = size * size
            FloatArray(3 * hw) { i ->
                val c = px[i % hw]
                val v = when (i / hw) { 0 -> Color.red(c); 1 -> Color.green(c); else -> Color.blue(c) }
                v / 127.5f - 1f
            }
        } catch (_: Exception) {
            null
        } finally {
            r.release()
        }
    }
}
