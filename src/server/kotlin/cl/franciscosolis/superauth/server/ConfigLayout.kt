package cl.franciscosolis.superauth.server

import org.bukkit.Material

/** One setting, or a few that go together, and how the menu of its section shows it. */
sealed interface Control {
    /** The keys of `config.yml` it changes. */
    val keys: List<String>

    data class Toggle(val slot: Int, val key: String, val icon: Material) : Control {
        override val keys get() = listOf(key)
    }

    /** Left click adds [step], right click takes it away, shift click types it. */
    data class Number(val slot: Int, val key: String, val icon: Material, val step: Double = 1.0) : Control {
        override val keys get() = listOf(key)
    }

    data class Input(val slot: Int, val key: String, val icon: Material, val secret: Boolean = false) : Control {
        override val keys get() = listOf(key)
    }

    /** One of [options]: every one is in sight, and the one in use glints. */
    data class Choice(val key: String, val label: Int, val options: List<Option>) : Control {
        override val keys get() = listOf(key)
    }

    /** A list made of any of [options]. */
    data class Flags(val key: String, val label: Int, val options: List<Option>) : Control {
        override val keys get() = listOf(key)
    }

    /** A list of actions. */
    data class Lines(val slot: Int, val key: String, val icon: Material) : Control {
        override val keys get() = listOf(key)
    }

    /** The name and the aliases of a command. */
    data class Command(val slot: Int, val id: String, val icon: Material) : Control {
        override val keys get() = listOf("commands.$id.name", "commands.$id.aliases")
    }
}

data class Option(val slot: Int, val value: String, val icon: Material)

/** A section of the configuration: a menu of its own, reached from [slot] of the first one. */
data class Section(val id: String, val slot: Int, val icon: Material, val rows: Int, val controls: List<Control>)

val CONFIG_SECTIONS: List<Section> = listOf(
    Section(
        "login", 10, Material.TRIPWIRE_HOOK, 6,
        listOf(
            Control.Choice(
                "auth.method", 4,
                listOf(
                    Option(12, "dialog", Material.WRITABLE_BOOK),
                    Option(13, "gui", Material.CHEST),
                    Option(14, "commands", Material.OAK_SIGN),
                ),
            ),
            Control.Choice("language", 22, listOf(Option(21, "en", Material.PAPER), Option(23, "es", Material.MAP))),
            Control.Number(29, "auth.max-seconds", Material.CLOCK, 15.0),
            Control.Number(30, "auth.reminder-seconds", Material.BELL),
            Control.Toggle(31, "titles.enabled", Material.NAME_TAG),
            Control.Toggle(32, "tab.show-heads", Material.PLAYER_HEAD),
            Control.Toggle(33, "premium.autologin", Material.GOLD_INGOT),
        ),
    ),
    Section(
        "security", 11, Material.IRON_DOOR, 6,
        listOf(
            Control.Number(10, "password.min-length", Material.STICK),
            Control.Number(11, "password.max-length", Material.BLAZE_ROD, 8.0),
            Control.Toggle(13, "session.enabled", Material.COMPASS),
            Control.Number(14, "session.seconds", Material.CLOCK, 60.0),
            Control.Toggle(16, "ip.block-changes", Material.IRON_BARS),
            Control.Number(19, "attempts.max-per-ip", Material.TARGET),
            Control.Number(20, "attempts.lock-minutes", Material.CLOCK, 5.0),
            Control.Number(22, "attempts.max-per-account", Material.PLAYER_HEAD, 5.0),
            Control.Number(23, "attempts.account-lock-minutes", Material.CLOCK, 5.0),
            Control.Flags(
                "blocked-actions", 31,
                listOf(
                    Option(36, "movement", Material.LEATHER_BOOTS),
                    Option(37, "chat", Material.PAPER),
                    Option(38, "interact", Material.LEVER),
                    Option(39, "block-break", Material.STONE),
                    Option(40, "block-place", Material.BRICKS),
                    Option(41, "damage", Material.REDSTONE),
                    Option(42, "item-drop", Material.DROPPER),
                    Option(43, "item-pickup", Material.HOPPER),
                    Option(44, "inventory", Material.CHEST),
                ),
            ),
        ),
    ),
    Section(
        "captcha", 12, Material.FILLED_MAP, 3,
        listOf(
            Control.Toggle(11, "captcha.enabled", Material.FILLED_MAP),
            Control.Number(13, "captcha.login-probability", Material.RABBIT_FOOT, 0.1),
            Control.Number(15, "captcha.attempts", Material.TARGET),
        ),
    ),
    Section(
        "actions", 13, Material.REPEATER, 3,
        listOf(
            Control.Lines(10, "actions.before-register", Material.OAK_DOOR),
            Control.Lines(12, "actions.after-register", Material.EMERALD),
            Control.Lines(14, "actions.before-login", Material.IRON_DOOR),
            Control.Lines(16, "actions.after-login", Material.DIAMOND),
        ),
    ),
    Section(
        "attack", 14, Material.SHIELD, 4,
        listOf(
            Control.Number(10, "attack.auto.connections-per-minute", Material.REDSTONE_TORCH, 10.0),
            Control.Number(11, "attack.auto.minutes", Material.CLOCK, 5.0),
            Control.Number(13, "attack.min-playtime-minutes", Material.EXPERIENCE_BOTTLE, 10.0),
            Control.Number(15, "attack.range.max-online", Material.PLAYER_HEAD),
            Control.Number(16, "attack.range.max-per-minute", Material.OAK_DOOR),
            Control.Number(22, "attack.queue-seconds", Material.HOPPER, 15.0),
        ),
    ),
    Section(
        "antivpn", 15, Material.ENDER_EYE, 5,
        listOf(
            Control.Toggle(11, "antivpn.enabled", Material.ENDER_EYE),
            Control.Input(15, "antivpn.url", Material.LODESTONE),
            Control.Flags(
                "antivpn.block", 22,
                listOf(
                    Option(28, "tor", Material.ENDER_PEARL),
                    Option(30, "proxy", Material.COMPARATOR),
                    Option(32, "vpn", Material.ENDER_CHEST),
                    Option(34, "hosting", Material.FURNACE),
                ),
            ),
        ),
    ),
    Section(
        "commands", 16, Material.OAK_SIGN, 3,
        listOf(
            Control.Command(10, "register", Material.WRITABLE_BOOK),
            Control.Command(11, "login", Material.TRIPWIRE_HOOK),
            Control.Command(12, "changepassword", Material.NAME_TAG),
            Control.Command(13, "pin", Material.STONE_BUTTON),
            Control.Command(14, "captcha", Material.FILLED_MAP),
            Control.Command(15, "superauth", Material.COMMAND_BLOCK),
        ),
    ),
    Section(
        "database", 4, Material.CHEST, 5,
        listOf(
            Control.Choice("database.type", 4, listOf(Option(12, "sqlite", Material.BOOK), Option(14, "mysql", Material.BOOKSHELF))),
            Control.Input(19, "database.host", Material.LODESTONE),
            Control.Input(20, "database.port", Material.OAK_DOOR),
            Control.Input(21, "database.name", Material.NAME_TAG),
            Control.Input(23, "database.username", Material.PLAYER_HEAD),
            Control.Input(24, "database.password", Material.IRON_BARS, secret = true),
            Control.Choice(
                "database.ssl-mode", 31,
                listOf(
                    Option(29, "", Material.COMPASS),
                    Option(30, "disable", Material.GRAY_DYE),
                    Option(32, "trust", Material.YELLOW_DYE),
                    Option(33, "verify-ca", Material.LIGHT_BLUE_DYE),
                    Option(34, "verify-full", Material.LIME_DYE),
                ),
            ),
        ),
    ),
)

/** The name of [value] in the texts: an empty one has no key of its own. */
fun optionKey(key: String, value: String) = "option.$key.${value.ifEmpty { "auto" }}"
