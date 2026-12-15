package app.slopeam.engine

import kotlinx.coroutines.delay

/** Fakes progress so the UI can be built before real models are wired in. */
class PlaceholderEngine : VideoEngine {
    override suspend fun generate(request: GenerationRequest, onEvent: (GenerationEvent) -> Unit) {
        for (stage in Stage.entries) {
            val ticks = if (stage == Stage.VIDEO) 10 * request.chunks else 10
            for (i in 1..ticks) {
                delay(10L * request.quality.steps)
                onEvent(GenerationEvent.Progress(stage, i / ticks.toFloat(), chunk = (i - 1) / 10))
            }
        }
        onEvent(GenerationEvent.Failed("No model installed yet. Placeholder engine only."))
    }
}
