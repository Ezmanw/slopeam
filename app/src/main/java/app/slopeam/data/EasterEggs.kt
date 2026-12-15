package app.slopeam.data

/** Rare joke lines. Swear lines only appear when the Swearing setting is on. */
object EasterEggs {
    const val LOGO_TAPS_FOR_MAX_SLOP = 7
    const val JOKE_CHANCE = 0.15

    val normalStatus = listOf(
        "Loading model…",
        "Generating frames…",
        "Generating audio…",
        "Encoding video…",
    )

    private val cleanJokes = listOf(
        "Adding extra fingers…",
        "Teaching the model what a hand is…",
        "Consulting the slop oracle…",
        "Making it worse on purpose…",
    )

    private val swearJokes = listOf(
        "This one might be shit, sorry…",
        "Bloody hell, that's a lot of frames…",
        "No idea what the fuck this will be…",
    )

    fun jokeStatus(swearing: Boolean): String =
        (if (swearing) cleanJokes + swearJokes else cleanJokes).random()

    fun emptyGallery(swearing: Boolean): String =
        if (swearing) "Nothing here yet. Go make some bloody slop."
        else "Nothing here yet. Go make some slop."
}
