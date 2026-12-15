package app.slopeam.engine

import kotlinx.coroutines.delay

/** Fakes progress so the UI can be built before real models are wired in. */
class PlaceholderEngine : VideoEngine {
    override suspend fun generate(request: GenerationRequest, onEvent: (GenerationEvent) -> Unit) {
        for (stage in Stage.entries) {
            for (i in 1..10) {
                delay(120L * request.quality.steps / 4)
                onEvent(GenerationEvent.Progress(stage, i / 10f))
            }
        }
        onEvent(GenerationEvent.Failed("No model installed yet. Placeholder engine only."))
    }
}
