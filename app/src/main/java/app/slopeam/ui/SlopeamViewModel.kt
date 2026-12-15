package app.slopeam.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.slopeam.data.EasterEggs
import app.slopeam.data.Settings
import app.slopeam.engine.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import android.net.Uri
import java.io.File

data class GenState(
    val running: Boolean = false,
    val status: String = "",
    val progress: Float = 0f,
    val error: String? = null,
    val lastClip: File? = null,
)

class SlopeamViewModel(app: Application) : AndroidViewModel(app) {
    val settings = Settings(app)
    private val engine: VideoEngine = MovetoyEngine(app)
    private val clipsDir = File(app.filesDir, "clips").apply { mkdirs() }

    val swearing = settings.swearing.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val maxSlop = settings.maxSlopUnlocked.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _gen = MutableStateFlow(GenState())
    val gen: StateFlow<GenState> = _gen

    private val _clips = MutableStateFlow(
        clipsDir.listFiles { f -> f.extension == "mp4" }?.sortedByDescending { it.lastModified() } ?: emptyList()
    )
    val clips: StateFlow<List<File>> = _clips

    private var logoTaps = 0
    private var lastStatusKey = -1

    /** Returns true the moment Maximum Slop unlocks. */
    fun onLogoTap(): Boolean {
        if (maxSlop.value) return false
        logoTaps++
        if (logoTaps >= EasterEggs.LOGO_TAPS_FOR_MAX_SLOP) {
            viewModelScope.launch { settings.unlockMaxSlop() }
            return true
        }
        return false
    }

    fun setSwearing(on: Boolean) = viewModelScope.launch { settings.setSwearing(on) }

    fun generate(prompt: String, quality: Quality, durationSec: Int, inputVideo: Uri?) {
        if (_gen.value.running || (prompt.isBlank() && inputVideo == null)) return
        viewModelScope.launch {
            lastStatusKey = -1
            _gen.value = GenState(running = true, status = EasterEggs.normalStatus[0])
            engine.generate(GenerationRequest(prompt, quality, durationSec, inputVideo, maxSlop = maxSlop.value)) { e ->
                _gen.value = when (e) {
                    is GenerationEvent.Progress -> {
                        val cur = _gen.value
                        val overall = ((e.stage.ordinal + e.fraction) / Stage.entries.size).coerceIn(0f, 1f)
                        // New status line only when the stage or chunk changes, never per progress tick.
                        val key = e.stage.ordinal * 1000 + e.chunk
                        if (key != lastStatusKey) {
                            lastStatusKey = key
                            val base = EasterEggs.normalStatus[e.stage.ordinal] +
                                if (e.stage == Stage.VIDEO && e.chunk > 0) " (chunk ${e.chunk + 1})" else ""
                            val status = if (Math.random() < EasterEggs.JOKE_CHANCE) EasterEggs.jokeStatus(swearing.value) else base
                            cur.copy(status = status, progress = overall)
                        } else if (overall - cur.progress >= 0.005f) {
                            cur.copy(progress = overall)
                        } else cur
                    }
                    is GenerationEvent.Done -> {
                        _clips.value = listOf(e.video) + _clips.value
                        GenState(lastClip = e.video)
                    }
                    is GenerationEvent.Failed -> GenState(error = e.message)
                }
            }
        }
    }
}
