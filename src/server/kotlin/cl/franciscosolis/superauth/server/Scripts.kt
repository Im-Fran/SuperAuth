package cl.franciscosolis.superauth.server

import org.bukkit.configuration.file.YamlConfiguration
import java.io.File
import java.util.Locale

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
    /** Lines like those of `actions.*`. Those that are not actions are kept, and ignored. */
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

private val EXAMPLE = Script(
    name = "welcome",
    phase = Phase.AFTER,
    actions = listOf("wait 1", "msg <green>Welcome, {player}!"),
)

/** The scripts of [folder]. Only for the main thread. */
class ScriptStore(private val folder: File, private val warn: (String) -> Unit) {

    private val scripts = sortedMapOf<String, Script>()

    init {
        if (!folder.exists() && folder.mkdirs()) write(EXAMPLE)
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
