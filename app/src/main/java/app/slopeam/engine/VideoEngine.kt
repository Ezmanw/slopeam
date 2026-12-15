package app.slopeam.engine

import java.io.File

enum class Quality(val label: String, val frames: Int, val size: Int, val steps: Int) {
    DRAFT("Draft", 8, 192, 4),
    STANDARD("Standard", 12, 256, 6),
    HIGH("High", 16, 320, 8),
}

data class GenerationRequest(
    val prompt: String,
    val quality: Quality,
    val seed: Long = System.nanoTime(),
    val maxSlop: Boolean = false,
)

sealed interface GenerationEvent {
    data class Progress(val stage: Stage, val fraction: Float) : GenerationEvent
    data class Done(val video: File) : GenerationEvent
    data class Failed(val message: String) : GenerationEvent
}

enum class Stage { LOADING, VIDEO, AUDIO, MUXING }

/**
 * One pipeline: prompt -> video frames -> audio -> MP4.
 * Real implementations wrap pretrained models (LiteRT / ONNX Runtime). No training.
 */
interface VideoEngine {
    suspend fun generate(request: GenerationRequest, onEvent: (GenerationEvent) -> Unit)
}
