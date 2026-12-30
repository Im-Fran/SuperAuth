package cl.franciscosolis.superauth.server.managers

import cl.franciscosolis.superauth.server.storage.save
import java.io.File
import java.util.Locale
import org.bukkit.configuration.file.YamlConfiguration

/** When a script runs: on arriving, while being asked to authenticate, or once in. */
enum class Phase { BEFORE, DURING, AFTER }

/** Who it runs for: who is registering, who is logging in, or both. */
enum class When { ANY, REGISTER, LOGIN }

/** A file of `scripts/`. */
data class Script(
    val name: String,
    val phase: Phase,
    val on: When = When.ANY,
    /** Only for who has it; anyone when empty. */
    val permission: String = "",
    /** Seconds until it runs again while the phase lasts, or `0` to run once. */
    val every: Int = 0,
    val enabled: Boolean = false,
    /** Lines of `type value`. Those that are not actions are kept, and ignored. */
    val actions: List<String> = emptyList(),
) {
    /** Runs commands, or has a button that makes whoever clicks it run one. */
    val needsOperator: Boolean
        get() = actions.any { line ->
            val text = line.trim().lowercase(Locale.ROOT)
            text.substringBefore(' ') in setOf("cmd", "console") || "<click" in text
        }
}

/**
 * Whether who is not an operator may replace [old] with [new]; `null` stands for no script. Without
 * this the permission to edit scripts would be worth the console.
 */
fun mayChange(isOp: Boolean, old: Script?, new: Script?): Boolean =
    isOp || old?.needsOperator != true && new?.needsOperator != true

private val SCRIPT_NAME = Regex("[a-z0-9_-]{1,32}")

fun isScriptName(name: String): Boolean = SCRIPT_NAME.matches(name)

/**
 * What a new server finds in `scripts/`, all turned off: one for every phase and for whom, using
 * every kind of action, to copy from.
 */
val EXAMPLE_SCRIPTS: List<Script> = listOf(
    Script(
        "arrive-welcome", Phase.BEFORE,
        actions = listOf("msg <gray>Welcome, {player}!", "resourcepack https://example.com/pack.zip"),
    ),
    Script("arrive-new-player", Phase.BEFORE, When.REGISTER, actions = listOf("teleport world 0.5 64 0.5 0 0")),
    Script("arrive-returning", Phase.BEFORE, When.LOGIN, actions = listOf("wait 1", "msg <gray>Good to see you again, {player}.")),
    Script("waiting-reminder", Phase.DURING, every = 10, actions = listOf("msg <yellow>Log in to play")),
    Script("waiting-new-player", Phase.DURING, When.REGISTER, actions = listOf("wait 3", "msg <aqua>Use a password you use nowhere else")),
    Script("waiting-returning", Phase.DURING, When.LOGIN, every = 20, actions = listOf("msg <gray>Forgot your password? Ask a moderator")),
    Script("joined-go-back", Phase.AFTER, actions = listOf("lastlocation")),
    Script("joined-first-kit", Phase.AFTER, When.REGISTER, actions = listOf("console give {player} bread 8", "msg <green>Enjoy your starter kit")),
    Script("joined-to-lobby", Phase.AFTER, When.LOGIN, actions = listOf("wait 1", "server lobby")),
    Script("joined-vip-help", Phase.AFTER, permission = "superauth.example.vip", actions = listOf("cmd help")),
)

/** The scripts of [folder]. Only for the main thread. */
class ScriptStore(private val folder: File, private val warn: (String) -> Unit) {

    private val scripts = sortedMapOf<String, Script>()

    init {
        if (!folder.exists() && folder.mkdirs()) EXAMPLE_SCRIPTS.forEach(::write)
        reload()
    }

    fun all(): List<Script> = scripts.values.toList()

    fun get(name: String): Script? = scripts[name]

    fun reload() {
        scripts.clear()
        folder.listFiles { file -> file.extension == "yml" }.orEmpty().forEach { file ->
            runCatching { read(file) }
                .onSuccess { scripts[it.name] = it }
                .onFailure { warn("scripts/${file.name} was ignored: ${it.message}") }
        }
    }

    /** @return `false` if the name of [script] cannot be that of a file. */
    fun save(script: Script): Boolean {
        if (!isScriptName(script.name)) return false
        write(script)
        scripts[script.name] = script
        check(script)
        return true
    }

    fun delete(name: String) {
        if (scripts.remove(name) != null) File(folder, "$name.yml").delete()
    }

    private fun read(file: File): Script {
        val name = file.nameWithoutExtension
        require(isScriptName(name)) { "the name may only have a-z, 0-9, _ and -" }
        val yaml = YamlConfiguration().apply { load(file) }
        return Script(
            name = name,
            phase = Phase.valueOf(yaml.getString("phase").orEmpty().uppercase(Locale.ROOT)),
            on = When.valueOf(yaml.getString("when", "any")!!.uppercase(Locale.ROOT)),
            permission = yaml.getString("permission", "")!!,
            every = yaml.getInt("every").coerceAtLeast(0),
            enabled = yaml.getBoolean("enabled", true),
            actions = yaml.getStringList("actions"),
        ).also(::check)
    }

    private fun check(script: Script) = script.actions.filter { parseAction(it) == null }
        .forEach { warn("scripts/${script.name}.yml: not an action, ignored: $it") }

    private fun write(script: Script) {
        val yaml = YamlConfiguration()
        yaml.set("enabled", script.enabled)
        yaml.set("phase", script.phase.name.lowercase(Locale.ROOT))
        yaml.set("when", script.on.name.lowercase(Locale.ROOT))
        yaml.set("permission", script.permission)
        yaml.set("every", script.every)
        yaml.set("actions", script.actions)
        yaml.save(File(folder, "${script.name}.yml"))
    }
}
