package cl.franciscosolis.superauth.server.guis.auth

import cl.franciscosolis.superauth.global.PIN_LENGTH


/** A code of digits as it is typed. With [confirm], a new PIN has to be typed twice. */
class PinEntry(private val confirm: Boolean, val length: Int = PIN_LENGTH) {

    private var first: String? = null

    val confirming: Boolean get() = first != null

    /** How far [text] has got, one dot per digit, or crosses when it can no longer be a code. */
    fun progress(text: String): String {
        if (text.length > length || text.any { it !in '0'..'9' }) return "✖".repeat(length)
        return "●".repeat(text.length) + "○".repeat(length - text.length)
    }

    fun accepts(text: String): Boolean = text.length == length && text.all { it in '0'..'9' }

    /** The PIN and its confirmation, once there is something to check. [code] has to be accepted. */
    fun submit(code: String): Pair<String, String>? {
        require(accepts(code))
        val previous = first
        if (confirm && previous == null) {
            first = code
            return null
        }
        first = null
        return (previous ?: code) to code
    }
}
