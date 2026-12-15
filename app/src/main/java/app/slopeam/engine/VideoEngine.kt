package app.slopeam.engine

import android.net.Uri
import java.io.File

enum class Quality(val label: String, val framesPerChunk: Int, val size: Int, val steps: Int) {
    DRAFT("Draft", 8, 192, 4),
    STANDARD("Standard", 12, 256, 6),
    HIGH("High", 16, 320, 8),
}

const val MIN_DURATION_SEC = 2
const val MAX_DURATION_SEC = 30
const val CHUNK_SEC = 3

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
