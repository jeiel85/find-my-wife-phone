package io.github.jeiel85.findmywifephone.ring

/** What the phone does while nothing sounds yet. */
enum class LeadStep { QUIET, FLASH, VIBRATE }

/**
 * The time between a ring request and its sound: [flash] seconds of the blinking camera flash, then
 * [vibrate] seconds in which it also vibrates (0 = without that step, both chosen in settings).
 *
 * The owner can decline all this time and always gets at least [least] seconds: when the chosen steps
 * are shorter, the last one goes on until then.
 */
class Lead(flash: Int, vibrate: Int, least: Int) {
    val total = maxOf(least, flash + vibrate)
    val flashes = flash > 0
    val vibrates = vibrate > 0
    /** The last step goes on longer than chosen. */
    val stretched = flash + vibrate in 1 until least
    /** Seconds after the start; null = never. */
    private val vibrateAt = if (vibrate > 0) flash else null

    fun step(secondsLeft: Int): LeadStep = when {
        vibrateAt != null && total - secondsLeft >= vibrateAt -> LeadStep.VIBRATE
        flashes -> LeadStep.FLASH
        else -> LeadStep.QUIET
    }

    /** How long each step really lasts, in order. */
    val steps: List<Pair<LeadStep, Int>> = listOf(
        LeadStep.QUIET to if (flashes || vibrateAt != null) 0 else total,
        LeadStep.FLASH to if (flashes) vibrateAt ?: total else 0,
        LeadStep.VIBRATE to if (vibrateAt != null) total - vibrateAt else 0,
    ).filter { it.second > 0 }
}
