package cl.franciscosolis.superauth.server.managers

import cl.franciscosolis.superauth.server.memory.AuthState
import java.util.UUID

/** `%superauth_<params>%`. May be asked from any thread, so it only reads what is in memory. */
fun placeholder(state: AuthState, id: UUID, params: String): String? {
    fun answer(value: Boolean) = if (value) "yes" else "no"
    val profile = state.profiles[id]
    return when (params) {
        "authenticated" -> answer(state.isAuthenticated(id))
        "registered" -> answer(profile?.registered == true)
        "method" -> profile?.method?.name?.lowercase().orEmpty()
        "premium" -> answer(profile?.premium == true)
        else -> null
    }
}
