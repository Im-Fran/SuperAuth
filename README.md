<div align="center">

# 🔐 SuperAuth

**Authentication for offline-mode Minecraft servers: Paper, Spigot, Velocity and BungeeCord.**

[![License](https://img.shields.io/github/license/Im-Fran/SuperAuth)](LICENSE)
[![CI](https://img.shields.io/github/actions/workflow/status/Im-Fran/SuperAuth/ci.yml?label=CI)](https://github.com/Im-Fran/SuperAuth/actions/workflows/ci.yml)

**English** · [Español](README.es.md)

</div>

---

## 📖 Overview

On a server in offline mode anyone can join with any name. SuperAuth makes players prove that the account is theirs before they can do anything: they solve a captcha and then register or log in through a native dialog, a PIN typed in an anvil or a command.

It is written in Kotlin on top of [SimpleCoreAPI](https://github.com/Im-Fran/SimpleCoreAPI). On a proxy it adds premium mode, so that the owner of a Mojang account gets in without a password.

**Status:** tried on real Paper 26.3 and Spigot 26.3 servers with bots, not with a Minecraft client. No release has been published yet.

---

## ✨ Features

- **Three ways to log in:** a dialog that Escape does not close, a 4 digit PIN typed in an anvil, or chat commands
- **Captcha** drawn on a map in the player's hand
- **Premium mode:** no password for the owner of a Mojang account
- **AntiVPN** that rejects Tor, proxies and VPNs
- **Under attack mode** with a queue, playtime requirement and per IP range limits
- **Auth worlds:** a separate place to log in, with the inventory set aside meanwhile
- **Scripts, titles, PlaceholderAPI and events** to hang your own logic from authentication
- **In-game administration:** users, configuration, texts and scripts
- **SQLite, MySQL or MariaDB**, with migration between them
- English and Spanish

---

## 🧩 Paper and Spigot

There is one jar per server type. Both share the same code, database and configuration.

| | Paper | Spigot |
|---|:---:|:---:|
| Accounts, captcha, dialog, PIN, commands, sessions | ✅ | ✅ |
| Menus, configuration and script editors | ✅ | ✅ |
| Auth worlds, scripts, events, PlaceholderAPI | ✅ | ✅ |
| AntiVPN and under attack mode | ✅ | ✅ |
| Premium mode behind a proxy | ✅ | ✅ |
| Premium mode **without** a proxy | ✅ | ❌ Paper only |
| [Faces in the player list](#-faces-in-the-player-list) | ✅ | ❌ Paper only |
| Proxy forwarding | Velocity `modern` or BungeeCord | BungeeCord (legacy) only |

Other differences on Spigot:

- Any game mode change to a player who has not logged in is refused, because Spigot does not say who asked for it. Paper only refuses the game mode switcher.
- Menus, dialogs, titles and kick messages take legacy text: colors and styles work, `<click>` and `<hover>` only work in chat messages.

---

## 📋 Requirements

- **Java 25**
- **Paper** or **Spigot** 26.3+
- **SimpleCoreAPI** `0.3.0-SNAPSHOT` installed on the server
- For premium mode behind a proxy: Velocity 4.4 or BungeeCord, and MySQL or MariaDB

---

## 🚀 Installation

```bash
git clone https://github.com/Im-Fran/SuperAuth.git
cd SuperAuth
./gradlew build
```

Two jars are built in `build/libs/`:

| Jar | For |
|---|---|
| `SuperAuth-<version>.jar` | Paper, Velocity and BungeeCord |
| `SuperAuth-<version>-spigot.jar` | Spigot |

Copy the right one and SimpleCoreAPI to `plugins/`, then start the server.

> If SimpleCoreAPI is missing, SuperAuth does not load and **the server is left without authentication**. Check the startup log. If SuperAuth loads but cannot start, it shuts the server down.

---

## 🎮 Usage

### Login methods

`auth.method` chooses how new accounts are created. Each account keeps the method it was created with.

| Value | What the player sees |
|---|---|
| `dialog` (default) | A native dialog that Escape does not close |
| `gui` | An anvil where a 4 digit PIN is typed, with the progress in its title |
| `commands` | A reminder in chat |

`/register` still works for whoever has no dialog in front of them, and creates a `commands` account.

### Commands

| Command | Aliases | What it does |
|---|---|---|
| `/register <password> <password>` | `/reg`, `/r` | Creates the account |
| `/login <password>` | `/l` | Logs in |
| `/changepassword <current> <new>` | | Changes the password or PIN and closes the sessions |
| `/pin` | `/auth` | Opens the PIN anvil |
| `/captcha [code]` | | Answers the captcha; without a code it opens the dialog or anvil |

If another plugin already uses one of those names, before logging in only the `/superauth:<name>` form works.

### Captcha

Before the password, the player gets a map in their hand with a 5 character code (digits only with `gui`). Clicking opens the dialog or anvil to type it, which they can close to look again; `/captcha <code>` always works. It is asked when registering and on every login (`captcha.login-probability`), but not on a resumed session. The third mistake kicks. The item they had in their hand comes back afterwards.

---

## 💎 Premium mode

### Behind a proxy (Paper and Spigot)

The owner of a Mojang account can join without a password:

1. Logged in, they type `/premium` and `/premium confirm`. The proxy kicks them.
2. They join again within 5 minutes from the same IP. The proxy demands Mojang's verification; if they pass it, the account becomes premium, and if not, nothing changes.
3. From then on no password is needed. `/cracked` and `/cracked confirm` bring it back.

Switching mode **changes the UUID**: inventory and data do not follow the player. The premium account stays bound to the Mojang account that verified it, not just to the name.

To set it up:

- Install SuperAuth and SimpleCoreAPI on the proxy (Velocity or BungeeCord) and on the authentication server, all with the **same MySQL or MariaDB database** (`database.type: mysql`).
- Turn on IP forwarding and close direct access to the servers. Paper takes Velocity's `modern`; Spigot only takes BungeeCord style forwarding (`player-info-forwarding-mode = "legacy"` on Velocity, `settings.bungeecord: true` in `spigot.yml`).
- On the authentication server, `premium.autologin: true`. It is off by default: if anyone can reach the server without going through a BungeeCord style proxy, they can impersonate a premium player.
- On the proxy, `auth-server` with the name of that server. **It is mandatory: without it the proxy does not start.**

Until they log in, the player can only be on `auth-server`. SuperAuth on the authentication server is enough; to protect the others too, see [Protecting more servers of a network](#-protecting-more-servers-of-a-network).

Proxy configuration (`config.yml`):

| Key | Default | |
|---|---|---|
| `database.*` | `mysql` | The same database as the servers |
| `language` | `auto` | As on the servers |
| `auth-server` | empty | Mandatory: the server where they log in |
| `database.ssl-mode` | empty | See [Remote database](#remote-database) |
| `premium.require-permission` | `false` | With `true`, `superauth.premium` / `superauth.cracked` are needed |
| `antivpn.*` | on | See [AntiVPN](#-antivpn) |
| `attack.*` | | See [Under attack mode](#-under-attack-mode) |

### Without a proxy (Paper only)

On a Paper server with `online-mode=false` and no proxy, with `premium.autologin: true` (only an operator can turn it on), `/premium` works like this:

1. The player types `/premium confirm` and joins again within 5 minutes.
2. The server asks them for encryption and asks Mojang whether they own that name, as it would in online mode. If not, it disconnects them; the request is used up and on the next join they use their password.
3. From then on they get in without a password, with their skin. **They keep their offline UUID**, so no inventory or permissions are lost. `/cracked confirm` turns it off.

- If Mojang does not answer, premium accounts cannot join meanwhile.
- It uses internal classes of Paper: tried with 26.3. If a new version changes them, it says so in the log on startup and premium accounts use their password again.
- It does not work for Bedrock (Geyser).
- The idea comes from [FastLogin](https://github.com/TuxCoding/FastLogin) (MIT); SuperAuth does not use its code or need it, and you should not install both.

---

## 🕸 Protecting more servers of a network

SuperAuth on the authentication server is enough while nobody can reach the others directly. To protect them too, and to manage the plugin from any of them, install SuperAuth and SimpleCoreAPI on each one, with the **same MySQL or MariaDB database** as the proxy.

- **Passes:** when the proxy moves a player who has authenticated, it leaves a one time pass in the database (name and IP, valid 15 seconds). The server they arrive at consumes it and lets them in, operators included. Who connects to that server directly has no pass and has to type their password, after the captcha.
- **Shared settings:** the servers keep `config.yml` and the texts of `lang/` the same through the database, so a change made in the menus of one reaches the others in a few seconds. A change of settings starts the login of whoever is at it again; a change of texts does not. The first server to start shares its own; after that the database wins when a server starts, and a file edited by hand is shared while the server runs.
- **Not shared:** `database.*`, `session.*`, `network.*`, `premium.autologin`, the place to log in and the scripts stay with each server. The proxy keeps its own configuration.
- On each protected server set `network.auth-server` to the name of the authentication server: who arrives without a pass is sent there instead of being asked on the spot. Logging in there leaves a pass for the way back. Leave it empty on the authentication server itself.
- On the protected servers leave `premium.autologin: false` and set `session.enabled: false`: with direct access, the IP of a session can be faked. Premium players arrive with a pass anyway.

A pass is not a replacement for closing direct access to the servers: keep the firewall.

---

## 🛡 Administration

`/superauth` (or `/sauth`) opens **My account**: change the password and, with premium mode set up, turn it on or off. Whoever has `superauth.admin.info` also sees the user panel, with search.

| Command | Permission `superauth.admin.` | What it does |
|---|---|---|
| `/superauth info <name>` | `info` | Method, premium, last IP and whether they are online |
| `/superauth unregister <name>` | `unregister` | Deletes the account and kicks |
| `/superauth setpassword <name> <password>` | `setpassword` | Changes the password without the current one and kicks whoever is using it |
| `/superauth forcelogin <name>` | `forcelogin` | Lets them in without password or captcha |
| `/superauth premium <name>` | `premium` | Asks for premium mode: Mojang verifies their next connection (5 min, from their last IP) |
| `/superauth cracked <name>` | `cracked` | Removes premium mode |
| `/superauth attack [on\|off\|auto]` | `attack` | [Under attack mode](#-under-attack-mode) |
| `/superauth scripts` | `scripts` | [Script](#scripts) editor |
| `/superauth lobby [island\|sanctuary\|crystal\|here\|off\|rebuild]` | `lobby` | [Auth worlds](#-auth-worlds) |
| `/superauth config` | `config` | [Configuration editor](#configuring-from-the-game) |
| `/superauth reload` | `reload` | Reads configuration and texts again without disconnecting anyone |
| `/superauth migrate <sqlite\|mysql>` | `migrate` | Copies the accounts to the other database, without overwriting existing ones |

Operators have them all (`superauth.admin.*`). Only an operator or the console can act on the account of an operator or of someone with administration permissions. The account remembers that someone was staff, on any server sharing the database: a newly given permission protects once the person joins, and removing it does not clear the mark (only an operator or the console can act on it).

With a proxy, the kicks of `unregister`, `setpassword`, `premium` and `cracked` reach whoever is on another server, as long as someone is connected to the server where the command is typed.

`reload` does not change the database: that takes a restart. To migrate, write the details of the other database in `database.*`, run `reload` and `migrate`, change `database.type` and restart.

### Configuring from the game

In `/superauth`, the **Administration** button opens a menu with users, configuration, texts, scripts, under attack mode and reload; each entry asks for its permission.

- **Configuration** (`superauth.admin.config`): a menu per section (login, security, captcha, under attack, AntiVPN, commands and database), plus the place to log in. Settings have a name and a description instead of their key: switches turn with a click, choices are all in sight, and numbers go up with a left click and down with a right one (shift to type them). Each change is saved and applied right away; `database.*` applies on restart.
- **Texts** (same permission): those of `lang/es.yml` and `lang/en.yml`, by category. Each one is named after where it is read and shows how it looks, in color; left click changes it and right click brings back the original.
- Without being an operator, the permission only covers `language`, `titles.enabled`, `tab.show-heads`, `auth.reminder-seconds`, the texts. Everything else needs OP.
- With a proxy, only the configuration of this server is edited from here, not the proxy's.

---

## ⚙️ Configuration

`plugins/SuperAuth/config.yml`:

| Key | Default | |
|---|---|---|
| `language` | `auto` | `auto` follows each player's game; `en` or `es` sets one for everyone |
| `database.type` | `sqlite` | `mysql` to share accounts between servers |
| `auth.method` | `dialog` | `dialog`, `gui` or `commands` |
| `premium.autologin` | `false` | No password for verified premium accounts |
| `tab.show-heads` | `true` | [Paper only](#-faces-in-the-player-list) |
| `titles.enabled` | `true` | Title on login |
| `antivpn.*` | on | Without a proxy only; see [AntiVPN](#-antivpn) |
| `attack.*` | | Without a proxy only; see [Under attack mode](#-under-attack-mode) |
| `captcha.enabled` / `login-probability` / `attempts` | `true` / `1.0` / `3` | The probability only applies to logins, from `0` to `1` |
| `password.min-length` / `max-length` | `8` / `64` | |
| `attempts.max-per-ip` / `lock-minutes` | `5` / `15` | Per account and IP |
| `attempts.max-per-account` / `account-lock-minutes` | `20` / `60` | Does not affect the owner's last IP |
| `session.enabled` / `seconds` | `true` / `300` | Join again from the same IP without a password |
| `auth.max-seconds` / `reminder-seconds` | `60` / `3` | |
| `ip.block-changes` | `false` | Reject an IP other than the last one |
| `commands.<captcha\|register\|login\|changepassword\|pin\|superauth>.name` / `.aliases` | | |
| `blocked-actions` | all | `movement`, `chat`, `interact`, `block-break`, `block-place`, `damage`, `item-drop`, `item-pickup`, `inventory` |

Texts are in `plugins/SuperAuth/lang/`, in [MiniMessage](https://docs.papermc.io/adventure/minimessage/format/) on both Paper and Spigot.

### Remote database

If MySQL or MariaDB is on another machine (or another container), TLS with a verifiable certificate is required by default. To change it, `database.ssl-mode`: `disable` (no TLS), `trust` (TLS without verifying the certificate), `verify-ca` or `verify-full`.

---

## 🧱 Extending

### Titles, placeholders and events

**Titles:** a title is shown on getting in (`titles.enabled`, `title.*` texts in `lang/`).

**PlaceholderAPI:** `%superauth_authenticated%`, `%superauth_registered%`, `%superauth_method%`, `%superauth_premium%`.

**Events** (`cl.franciscosolis.superauth.api`, the same on Paper and Spigot): `BeforeRegisterEvent`, `BeforeLoginEvent` and `BeforeCaptchaEvent`, cancellable (the first two reject the attempt; the last one skips the captcha); `AfterRegisterEvent`, `AfterLoginEvent` (with `reason`) and `AfterCaptchaEvent`. A Paper plugin using them declares `SuperAuth` as a dependency with `join-classpath: true`; a Spigot one uses `depend: [SuperAuth]`.

### Scripts

Actions that run depending on the phase, editable in game with `/superauth scripts` (permission `superauth.admin.scripts`) or as files in `plugins/SuperAuth/scripts/` followed by `/superauth reload`.

```yaml
enabled: true
phase: during        # before: on arrival · during: while logging in · after: once in
when: any            # any, register or login
permission: ''       # only for who has it
every: 10            # seconds to repeat while the phase lasts; 0 is once
actions:
  - "msg <yellow>Log in to play"
```

A new server comes with ten examples, all turned off, covering every phase for everyone, for who registers and for who logs in. Their messages are samples in English: edit them before turning one on.

| Action | What it does |
|---|---|
| `msg <text>` | Message in MiniMessage format |
| `cmd <command>` / `console <command>` | Run by the player / the console |
| `teleport <world> <x> <y> <z> [yaw pitch]` | Teleports |
| `lastlocation` | Goes back to where they were before the first `teleport` while not logged in |
| `server <name>` | Sends them to another server of the proxy |
| `wait <seconds>` | Waits before the next one |
| `resourcepack <url> [sha1]` | Offers a resource pack |

Variables: `{player}`, `{world}`, `{x}`, `{y}`, `{z}`, `{yaw}`, `{pitch}` and PlaceholderAPI placeholders. In `console`, if a value is not a single word (letters, numbers, `_ . : -`), the action does not run. For clickable messages use MiniMessage tags: `msg <click:run_command:'/spawn'>Go to spawn</click>`. Before logging in, `server` only works for going to the authentication server, and buttons only for authentication commands.

**Only an operator (or whoever edits the files) can create, change, try or delete a script with `cmd`, `console` or `<click`**: otherwise the permission to edit scripts would be worth as much as the console.

---

## 🌍 Auth worlds

A separate place where players log in, with no inventory or effects; once logged in they get everything back (inventory, effects, game mode) and return to where they were. Chosen in game with `/superauth lobby` (no argument opens a menu; there is also a button in `/superauth`):

| Option | Place |
|---|---|
| `island` | Floating island with a tree and a pond |
| `sanctuary` | Closed stone hall |
| `crystal` | Glass platform at night |
| `here` | The point where you are standing |
| `off` | Each one wherever they are (default) |

- The lobbies are generated by code in the `superauth_<name>` worlds. They are built if the blocks of the entrance are missing; a world that does not load is set aside (`.broken-…`) and created again. `rebuild` rebuilds the one in use without deleting what you added.
- Only who has `superauth.admin.lobby` and is logged in can build in them.
- What is set aside is stored in the player's own data: it survives a server crash. **Before removing the plugin**, stop or restart the server normally so that it is given back. The same applies before moving a server from Paper to Spigot or back: each stores items in its own format.
- Who gets in by session or in premium mode is not moved. It is saved in `auth-spawn` of `config.yml`.

---

## 👤 Faces in the player list

**Paper only.** On an `online-mode=false` server the client does not draw faces next to names. With `tab.show-heads: true` (default), **whoever joins as premium** sees the list as on a premium server, from their next join: premium accounts with their skin and the others with the default face. Whoever joins without premium sees it as usual. Going back with `/cracked` also loses the skin. Only that changes: the client also applies its block list, as on a premium server.

---

## 🚧 AntiVPN

Before letting someone in, SuperAuth asks [relaysniff](https://github.com/Im-Fran/relaysniff) about their IP and kicks whoever arrives through Tor, a proxy or a VPN. **Player IPs are sent to that service**; local and private ones are not.

| Key | Default | |
|---|---|---|
| `antivpn.enabled` | `true` | |
| `antivpn.url` | `https://relaysniff-dev.franciscosolis.cl` | This is the development environment: change to `https://relaysniff.franciscosolis.cl` once it is deployed |
| `antivpn.block` | `tor`, `proxy`, `vpn` | `hosting` also exists |

With a proxy, **the proxy** makes the query: install SuperAuth on it and set these keys there. The server behind does not query and says so on startup.

Answers are kept for 1 hour. If the service does not answer in 2 seconds or answers something else, the last answer about that IP applies and, if there is none, **they are let in**; a warning stays in the log (one every 5 minutes). The service takes 30 queries every 10 seconds and 120 per minute: during a flood of different IPs, the excess gets in unchecked.

---

## 🚨 Under attack mode

`/superauth attack on|off|auto` (permission `superauth.admin.attack`; with no argument it says the mode). In `auto`, the initial one, it turns on by itself when many connections arrive and off when they stop. Repeating name and IP counts as one connection per minute. When it turns on it only says so in the log, and the command without argument says whether it is active. While active:

- **Only accounts with playtime get in.** Strangers and recent accounts are rejected.
- **Each IP range** (/24, or /64 on IPv6) has a maximum of players inside and of joins per minute.
- **Who does not fit gets a number in the queue** and keeps their turn if they join again in time.

| Key | Default | |
|---|---|---|
| `attack.auto.connections-per-minute` | `60` | How many turn `auto` on |
| `attack.auto.minutes` | `10` | Stays on that long after the last flood |
| `attack.min-playtime-minutes` | `30` | |
| `attack.range.max-online` / `max-per-minute` | `3` / `5` | Per range |
| `attack.queue-seconds` | `60` | Time to come back without losing the turn |

Like AntiVPN, **the proxy applies it if there is one**: put these keys in its `config.yml`. The command is typed on a server and the proxy reads it from the shared database. The `auto` state and the queue live in memory: a restart or `reload` clears them. Playtime is what the server counts, saved to the database on join and quit; with a proxy, the time each player spends connected and logged in is added. Accounts are recognized by name: whoever uses a veteran's name still needs their password.

---

## 🔒 Security

- **Operators:** until they log in, an operator **loses OP** and gets it back on getting in or leaving: the server lets an operator change game rules, read data or edit command blocks without any command. It is written to `suspended-ops.txt` in case the server crashes. It comes back with the same level and `bypassesPlayerLimit` of `ops.json`; if that is not possible, **it does not come back** and the log asks for `/op`. A `/deop` meanwhile is respected; a plugin that removes OP without that command is not noticed. Permissions given by a permissions plugin are not removed; limit them to logged in accounts.
- **Name taken:** if someone connects with your name and does not log in, joining from your last IP kicks them (except from a local IP, which everyone may share). From another IP you have to wait for `auth.max-seconds`.
- **Captcha:** it stops generic bots, not one written against SuperAuth: the font is Minecraft's and a program reading the map can recognize it. Attempt limits are still what defends passwords.
- **PIN:** the anvil shows the digits as they are typed, so whoever sees the screen reads them. There are 10,000 combinations. With the default limits, whoever changes IP can try 480 a day against one account. Use `dialog` if that is too many.
- **Sessions:** whoever shares the owner's public IP can get into their account for `session.seconds`. Turn them off with `session.enabled: false` if there are shared networks (schools, internet cafés).
- **Behind a proxy:** turn on IP forwarding. Without it everyone looks like the same IP. Servers must not be reachable from outside, above all with the BungeeCord style forwarding Spigot uses, and on Velocity `log-command-executions` must stay `false` so passwords do not end up in its logs.

To report a vulnerability, read the [security policy](.github/SECURITY.md) first.

---

## 🤝 Contributing

See [CONTRIBUTING.md](.github/CONTRIBUTING.md). The project is developed in English.

---

## 📄 License

Licensed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE).

---

<div align="center">
Made with ☕ by <a href="https://franciscosolis.cl">Fran</a>
</div>
