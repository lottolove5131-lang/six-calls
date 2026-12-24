package sixcalls

import kotlinx.browser.localStorage

/** Short synthesized cues. The game says everything on screen too, so sound can stay off. */
object Sound {
    private var context: dynamic = null
    var on = try {
        localStorage.getItem("six-calls/sound") != "off"
    } catch (_: Throwable) {
        true
    }
        private set

    fun toggle() {
        on = !on
        try {
            localStorage.setItem("six-calls/sound", if (on) "on" else "off")
        } catch (_: Throwable) {
        }
    }

    fun tick() = notes(0.06, 880.0)
    fun go() = notes(0.09, 330.0, 440.0)
    fun taken() = notes(0.12, 523.0, 659.0, 784.0)
    fun trap() = notes(0.1, 294.0, 233.0, 294.0)
    fun held() = notes(0.16, 220.0, 165.0)

    private fun notes(length: Double, vararg pitches: Double) {
        if (!on) return
        try {
            if (context == null) context = js("new (window.AudioContext || window.webkitAudioContext)()")
            context.resume()
            pitches.forEachIndexed { index, pitch ->
                val start = (context.currentTime as Double) + index * length
                val tone = context.createOscillator()
                val gain = context.createGain()
                tone.type = "triangle"
                tone.frequency.value = pitch
                gain.gain.setValueAtTime(0.16, start)
                gain.gain.exponentialRampToValueAtTime(0.001, start + length * 1.8)
                tone.connect(gain)
                gain.connect(context.destination)
                tone.start(start)
                tone.stop(start + length * 2)
            }
        } catch (_: Throwable) {
        }
    }
}
