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
            _gen.value = GenState(running = true, status = EasterEggs.normalStatus[0])
            engine.generate(GenerationRequest(prompt, quality, durationSec, inputVideo, maxSlop = maxSlop.value)) { e ->
                _gen.value = when (e) {
                    is GenerationEvent.Progress -> {
                        val status = if (Math.random() < EasterEggs.JOKE_CHANCE / 10)
                            EasterEggs.jokeStatus(swearing.value)
                        else if (e.fraction <= 0.1f) EasterEggs.normalStatus[e.stage.ordinal]
                        else _gen.value.status
                        val overall = (e.stage.ordinal + e.fraction) / Stage.entries.size
                        _gen.value.copy(status = status, progress = overall)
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
