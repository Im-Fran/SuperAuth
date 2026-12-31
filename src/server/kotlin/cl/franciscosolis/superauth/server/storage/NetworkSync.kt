package cl.franciscosolis.superauth.server.storage

import cl.franciscosolis.simplecoreapi.module.requireModule
import cl.franciscosolis.simplecoreapi.modules.database.Database
import cl.franciscosolis.simplecoreapi.modules.files.FilesModule
import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import cl.franciscosolis.superauth.global.network.Shared
import cl.franciscosolis.superauth.global.network.merge
import cl.franciscosolis.superauth.server.ServerPlatform
import cl.franciscosolis.superauth.server.languages.Messages
import java.io.File
import java.util.logging.Level
import kotlin.time.Duration.Companion.seconds
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

/** What stays with each server: how it connects, where players log in and whom it trusts. */
fun isLocalSetting(key: String): Boolean =
    key.startsWith("database.") || key.startsWith("session.") || key.startsWith("network.") || key == "auth-spawn" || key == "premium.autologin"

/**
 * Keeps `config.yml` and `lang/` the same on every server of a database. The files stay what the
 * plugin reads; this writes into them what changed elsewhere, and shares what changes in them.
 */
class NetworkSync(
    private val platform: ServerPlatform,
    private val database: Database,
    config: YamlFile,
    /** Applies a change of the settings. It starts the login of whoever is at it again. */
    private val reload: () -> Unit,
    /** Applies a change of texts alone, which interrupts nobody. */
    private val retext: () -> Unit,
) {

    private class Document(val id: String, val path: File, val file: YamlFile, val keys: Set<String>)

    private val folder = platform.plugin.dataFolder
    private val shared = Shared(database)
    private val documents: List<Document>
    private var known: Map<String, String>? = null
    private var revision: String? = null
    private var modified = emptyList<Long>()

    init {
        // Writes the files of `lang/`, so that there is something to compare.
        Messages(platform, null)
        documents = listOf(
            Document(CONFIG, File(folder, "config.yml"), config, Settings.DEFAULTS.keys.filterNot(::isLocalSetting).toSet()),
        ) + Messages.DEFAULTS.map { (locale, texts) ->
            val path = "lang/${locale.language}.yml"
            Document(path, File(folder, path), requireModule<FilesModule>().yaml(folder, path), texts.keys)
        }
    }

    /** Before the settings are read: takes what is shared, and shares what nobody has yet. Blocks. */
    fun start() {
        revision = shared.revision()
        shared.put(apply(shared.all()).first)
        schedule()
    }

    private fun schedule() {
        if (platform.plugin.isEnabled) platform.runLater(INTERVAL, ::check)
    }

    private fun check() {
        val seen = revision
        database.async { shared.revision().let { now -> now to if (now == seen) null else shared.all() } }
            .whenComplete { result, error ->
                platform.run {
                    if (error != null) {
                        warn(error)
                        return@run schedule()
                    }
                    val (now, remote) = result
                    if (remote == null && modified == timestamps()) return@run schedule()
                    runCatching { apply(remote ?: known.orEmpty()) }.fold(
                        { (share, took) ->
                            revision = now
                            if (CONFIG in took) reload() else if (took.isNotEmpty()) retext()
                            database.async { shared.put(share) }.whenComplete { _, failed ->
                                if (failed != null) warn(failed)
                                platform.run(::schedule)
                            }
                        },
                        {
                            // A file edited by hand may not be valid yet.
                            warn(it)
                            schedule()
                        },
                    )
                }
            }
    }

    /** Writes into the files what is new in [remote]. Returns what to share and the documents that changed. */
    private fun apply(remote: Map<String, String>): Pair<Map<String, String>, Set<String>> {
        val local = documents.flatMap { document ->
            document.file.reload()
            document.keys.mapNotNull { key -> document.file[key]?.let { "${document.id}:$key" to Yaml().dump(it) } }
        }.toMap()
        val (share, take) = merge(local, known, remote)
        documents.forEach { document ->
            val changes = take.filterKeys { it.substringBefore(':') == document.id }
            if (changes.isEmpty()) return@forEach
            changes.forEach { (name, value) -> document.file.set(name.substringAfter(':'), Yaml(SafeConstructor(LoaderOptions())).load<Any>(value)) }
            document.file.save()
        }
        known = remote + share
        modified = timestamps()
        return share to take.keys.map { it.substringBefore(':') }.toSet()
    }

    private fun timestamps() = documents.map { it.path.lastModified() }

    private fun warn(error: Throwable) =
        platform.plugin.logger.log(Level.WARNING, "Could not synchronize the settings with the database", error)

    private companion object {
        const val CONFIG = "config"
        val INTERVAL = 3.seconds
    }
}
