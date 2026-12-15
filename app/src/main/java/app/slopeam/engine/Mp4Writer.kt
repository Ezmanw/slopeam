package app.slopeam.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File

/** Encodes bitmaps to H.264 MP4 with plain MediaCodec + YUV Images (works on API 21+). */
class Mp4Writer(private val file: File, private val width: Int, private val height: Int, private val fps: Int) {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    private val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var frameIndex = 0L

    init {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, maxOf(250_000, width * height * fps / 2))
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
    }

    fun add(bitmap: Bitmap) {
        val index = waitInput()
        val image = codec.getInputImage(index) ?: error("Encoder gave no input image")
        val px = IntArray(width * height)
        bitmap.getPixels(px, 0, width, 0, 0, width, height)
        val (yP, uP, vP) = image.planes
        for (y in 0 until height) for (x in 0 until width) {
            val c = px[y * width + x]
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            val yy = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
            yP.buffer.put(y * yP.rowStride + x * yP.pixelStride, yy.coerceIn(0, 255).toByte())
            if (y % 2 == 0 && x % 2 == 0) {
                val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                val cy = y / 2; val cx = x / 2
                uP.buffer.put(cy * uP.rowStride + cx * uP.pixelStride, u.coerceIn(0, 255).toByte())
                vP.buffer.put(cy * vP.rowStride + cx * vP.pixelStride, v.coerceIn(0, 255).toByte())
            }
        }
        codec.queueInputBuffer(index, 0, width * height * 3 / 2, frameIndex * 1_000_000L / fps, 0)
        frameIndex++
        drain(false)
    }

    fun finish() {
        val index = waitInput()
        codec.queueInputBuffer(index, 0, 0, frameIndex * 1_000_000L / fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(true)
        codec.stop(); codec.release()
        if (track >= 0) muxer.stop()
        muxer.release()
    }

    private fun waitInput(): Int {
        while (true) {
            val i = codec.dequeueInputBuffer(10_000)
            if (i >= 0) return i
            drain(false)
        }
    }

    private fun drain(endOfStream: Boolean) {
        while (true) {
            val i = codec.dequeueOutputBuffer(info, 10_000)
            when {
                i == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) return
                i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    track = muxer.addTrack(codec.outputFormat); muxer.start()
                }
                i >= 0 -> {
                    val buf = codec.getOutputBuffer(i)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && track >= 0) {
                        buf.position(info.offset); buf.limit(info.offset + info.size)
                        muxer.writeSampleData(track, buf, info)
                    }
                    codec.releaseOutputBuffer(i, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }
}
