package cl.franciscosolis.superauth.server

import cl.franciscosolis.superauth.auth.PIN_LENGTH

/** The digits typed on a PIN pad. With [confirm], a new PIN has to be typed twice. */
class PinEntry(private val confirm: Boolean, val length: Int = PIN_LENGTH) {

    private val digits = StringBuilder()
    private var first: String? = null

    val typed: Int get() = digits.length
    val confirming: Boolean get() = first != null

    fun press(digit: Int) {
        if (digits.length < length) digits.append(digit)
    }

    fun erase() {
        if (digits.isNotEmpty()) digits.setLength(digits.length - 1)
    }

    fun clear() {
        digits.setLength(0)
    }

    /** The PIN and its confirmation, once there is something to check. */
    fun submit(): Pair<String, String>? {
        if (digits.length < length) return null
        val pin = digits.toString()
        clear()
        val previous = first
        if (confirm && previous == null) {
            first = pin
            return null
        }
        first = null
        return (previous ?: pin) to pin
    }
}
