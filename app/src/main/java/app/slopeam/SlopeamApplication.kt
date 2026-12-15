package app.slopeam

import android.app.Application
import java.io.File

/** Saves any crash to a file so the next launch can show it. */
class SlopeamApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching { crashFile(this).writeText(e.stackTraceToString()) }
            previous?.uncaughtException(thread, e)
        }
    }

    companion object {
        fun crashFile(app: Application) = File(app.filesDir, "last_crash.txt")
    }
}
