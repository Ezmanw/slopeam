package app.slopeam.engine

import android.net.Uri
import java.io.File

/**
 * Default video model: Movetoy (51M params, MIT). It renders 32x32, 16 frames, ~2 s per run,
 * then we upscale. Fewer sampling steps = blobbier, wronger, better.
 */
enum class Quality(val label: String, val steps: Int, val outWidth: Int, val outHeight: Int) {
    BIG_SLOP("Big Slop", 4, 192, 128),
    DRAFT("Draft", 8, 192, 128),
    STANDARD("Standard", 16, 256, 256),
    HIGH("High", 24, 320, 320),
}

const val MODEL_SIZE_PX = 32
const val FRAMES_PER_CHUNK = 16

const val MIN_DURATION_SEC = 2
const val MAX_DURATION_SEC = 30
const val CHUNK_SEC = 2

data class GenerationRequest(
    val prompt: String,
    val quality: Quality,
    val durationSec: Int = CHUNK_SEC,
    /** Optional user video: its last frame seeds the first chunk. */
    val inputVideo: Uri? = null,
    val seed: Long = System.nanoTime(),
    val maxSlop: Boolean = false,
) {
    /** Long clips are built chunk by chunk, each seeded from the previous chunk's last frame,
     *  so errors pile up and it gets worse the longer it runs. That's the point. */
    val chunks: Int get() = (durationSec + CHUNK_SEC - 1) / CHUNK_SEC
}

sealed interface GenerationEvent {
    data class Progress(val stage: Stage, val fraction: Float, val chunk: Int = 0) : GenerationEvent
    data class Done(val video: File) : GenerationEvent
    data class Failed(val message: String) : GenerationEvent
}

enum class Stage { LOADING, VIDEO, AUDIO, MUXING }

/**
 * One pipeline: (prompt and/or input video) -> video chunks -> audio -> MP4.
 * Real implementations wrap pretrained models (LiteRT / ONNX Runtime). No training.
 */
interface VideoEngine {
    suspend fun generate(request: GenerationRequest, onEvent: (GenerationEvent) -> Unit)
}
