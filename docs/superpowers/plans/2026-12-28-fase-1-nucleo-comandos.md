# Fase 1: autenticación por comandos — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Un servidor Paper donde los jugadores se registran e identifican por comando y no pueden hacer nada antes.

**Architecture:** La lógica (cuentas, intentos, sesiones) vive en `auth/` sin Bukkit y se prueba con SQLite real y un reloj inyectado. `paper/` solo traduce eventos y comandos a esa lógica.

**Tech Stack:** Kotlin 2.5.0, Java 25, Paper 26.3, SimpleCoreAPI 0.3.0-SNAPSHOT, JUnit 6 + kotlin-test.

**Spec:** [../specs/2026-12-28-superauth-design.md](../specs/2026-12-28-superauth-design.md)

## Global Constraints

- SimpleCoreAPI y Paper son `compileOnly`; no se añade ninguna dependencia al jar.
- Toda consulta a la base y todo hash corre fuera del hilo principal (`Database.async`); el resultado vuelve con `TasksModule.runFor`.
- SQL siempre parametrizado y portable entre SQLite y MariaDB.
- Claves: 8 a 64 caracteres. Nombres: `[A-Za-z0-9_]{3,16}`, comparados con `lowercase(Locale.ROOT)`.
- Intentos: 5 por cuenta+IP → 15 min; 20 por cuenta → 60 min. Sesión: 300 s. Tiempo máximo: 60 s. Recordatorio: cada 3 s.
- Ninguna clave en logs ni mensajes. Textos en `es` y `en`, con MiniMessage, vía `TranslationsModule`.
- Si algo de la base falla: no se entra ni se autentica.
- Commits con Conventional Commits, en la rama `im-fran/feat/auth-core`.

## Review Focus

1. `/minecraft:msg x login`, `/superauth:login`, `/LOGIN` antes de autenticarse: solo pasan los comandos de autenticación, exactos (tarea 5).
2. Dos `/login` seguidos o el jugador sale mientras se calcula el hash: un solo intento en curso y nada aplicado a quien ya salió (tarea 6).
3. Segunda conexión con el nombre de alguien conectado: se rechaza la nueva, no se expulsa al legítimo (tarea 5).
4. `/reload` o plugin activado con jugadores dentro: todos quedan sin autenticar (tarea 6).
5. Jugador que muere, cambia de mundo o entra a un portal sin autenticarse: sigue bloqueado y no pierde objetos (tarea 7).

## Estructura

| Archivo (bajo `src/main/kotlin/cl/franciscosolis/superauth/`) | Responsabilidad |
|---|---|
| `auth/UserRepository.kt` | Cuentas (existe; gana `lastIp`) |
| `auth/AttemptLimiter.kt` | Intentos fallidos y bloqueos |
| `auth/SessionStore.kt` | Sesiones |
| `auth/AuthService.kt` | Registro, login, cambio de clave |
| `auth/Rules.kt` | Nombre válido, rechazo de conexión, comando permitido |
| `paper/AuthState.kt` | Quién está autenticado y el paso a autenticado |
| `paper/AuthCommands.kt`, `ConnectionListener.kt`, `BlockListener.kt`, `LogFilter.kt`, `Messages.kt`, `Settings.kt` | Lo que dice su nombre |

---

### Task 1: Repositorio e IP en las cuentas

**Files:** Modify `auth/UserRepository.kt`; Modify `src/test/kotlin/.../auth/AuthStorageTest.kt`.

**Interfaces:**
- Produces: `data class User(name: String, passwordHash: String, method: AuthMethod, premium: Boolean = false, lastIp: String? = null)`; `find`, `save`, `delete` sin cambios de firma.

- [ ] **Step 1:** Si no hay repositorio: `git init -b main`, commit inicial `chore: proyecto base` y `git switch -c im-fran/feat/auth-core`.
- [ ] **Step 2: Test.** En `accounts ignore the case of the name`, guardar con `lastIp = "203.0.113.7"` y afirmar que `find` lo devuelve.
- [ ] **Step 3:** `./gradlew test` → FAIL (no existe `lastIp`).
- [ ] **Step 4:** Añadir la columna `last_ip VARCHAR(45)` al `CREATE TABLE` (no hay instalaciones: se edita la migración) y a las tres sentencias.
- [ ] **Step 5:** `./gradlew test` → PASS. Commit `feat: guardar la última IP de la cuenta`.

### Task 2: Límite de intentos

**Files:** Create `auth/AttemptLimiter.kt`; Test `auth/AttemptLimiterTest.kt`.

**Interfaces:**
- Produces: `class AttemptLimiter(database: Database, limits: Limits, clock: () -> Long = System::currentTimeMillis)`; `data class Limits(perIp: Int = 5, ipLock: Duration = 15.minutes, perAccount: Int = 20, accountLock: Duration = 60.minutes)`; `lockedFor(name: String, ip: String): Duration?`; `fail(name: String, ip: String)`; `succeed(name: String, ip: String)`.

- [ ] **Step 1: Tests**

```kotlin
// limiter sobre SQLite en @TempDir, clock = { now }
`locks an ip after five failures`: 4 × fail("Fran","a") → lockedFor == null; 5.º → 15.minutes; lockedFor("fran","b") == null
`lock expires`: now += 15 min → lockedFor == null, y un solo fail no vuelve a bloquear
`locks the account after twenty failures from any ip`: 20 fails con IP distintas → lockedFor("Fran","nueva") == 60.minutes
`success clears that ip only`: 4 fails en "a", succeed("Fran","a"), 4 fails → null
`survives a restart`: otro AttemptLimiter sobre la misma base ve el bloqueo
```

- [ ] **Step 2:** `./gradlew test` → FAIL.
- [ ] **Step 3:** Implementar. Migración propia (`namespace = "superauth-attempts"`): `superauth_attempts(name_key VARCHAR(16), ip VARCHAR(45), failures INTEGER, updated_at BIGINT, PRIMARY KEY (name_key, ip))`; la fila de la cuenta usa `ip = '*'`. Un contador vence cuando pasa su tiempo de bloqueo desde `updated_at`. `fail` usa `transaction`. `succeed` borra solo la fila de esa IP.
- [ ] **Step 4:** `./gradlew test` → PASS. Commit `feat: límite persistente de intentos`.

### Task 3: Sesiones

**Files:** Create `auth/SessionStore.kt`; Test `auth/SessionStoreTest.kt`.

**Interfaces:**
- Produces: `class SessionStore(database: Database, duration: Duration, clock: () -> Long)`; `open(name: String, ip: String)`; `isValid(name: String, ip: String): Boolean`; `close(name: String)`.

- [ ] **Step 1: Tests:** válida misma IP (también con otra capitalización); inválida otra IP; inválida tras `duration`; inválida tras `close`; con `duration = Duration.ZERO` nunca es válida (sesiones desactivadas).
- [ ] **Step 2:** FAIL. **Step 3:** tabla `superauth_sessions(name_key VARCHAR(16), ip VARCHAR(45), expires_at BIGINT, PRIMARY KEY (name_key, ip))`, `namespace = "superauth-sessions"`. **Step 4:** PASS. Commit `feat: sesiones por cuenta e IP`.

### Task 4: AuthService

**Files:** Create `auth/AuthService.kt`; Test `auth/AuthServiceTest.kt`.

**Interfaces:**
- Consumes: tareas 1-3 y `PasswordHasher.hash/verify`.
- Produces:

```kotlin
class AuthService(users: UserRepository, attempts: AttemptLimiter, sessions: SessionStore, passwordLength: IntRange = 8..64)
fun register(name: String, password: String, confirmation: String, ip: String): AuthResult
fun login(name: String, password: String, ip: String): AuthResult
fun changePassword(name: String, current: String, new: String, ip: String): AuthResult
fun resume(name: String, ip: String): Boolean      // hay sesión válida y la cuenta existe
fun disconnect(name: String, ip: String)           // renueva la sesión de quien salió autenticado
sealed interface AuthResult {
    data object Success; data object WrongPassword; data object NotRegistered; data object AlreadyRegistered
    data object Mismatch; data object BadLength; data class Locked(val remaining: Duration)
}
```

- [ ] **Step 1: Tests:** registro correcto guarda hash (≠ clave) e IP; `AlreadyRegistered` sin tocar la cuenta; `Mismatch`; `BadLength` con 7 y 65 caracteres, `Success` con 8 y 64; login `NotRegistered` / `WrongPassword` / `Success` (abre sesión); 5 claves malas → `Locked`, y la clave **correcta** también responde `Locked`; `changePassword` exige la actual, cuenta los fallos en el limitador y deja `resume == false`.
- [ ] **Step 2:** FAIL. **Step 3:** Implementar; `login` consulta `lockedFor` antes de verificar. **Step 4:** PASS. Commit `feat: registro, login y cambio de clave`.

### Task 5: Reglas de conexión y de comandos

**Files:** Create `auth/Rules.kt`; Test `auth/RulesTest.kt`.

**Interfaces:**
- Produces: `enum class JoinRefusal { BAD_NAME, ALREADY_ONLINE, WRONG_CASE }`; `fun refuseJoin(name: String, online: Collection<String>, registeredName: String?): JoinRefusal?`; `fun isAllowedCommand(message: String, allowed: Set<String>): Boolean`.

- [ ] **Step 1: Tests**

```kotlin
val allowed = setOf("login", "l", "register")
assertTrue(isAllowedCommand("/login secret", allowed)); assertTrue(isAllowedCommand("/LOGIN x", allowed))
assertTrue(isAllowedCommand("/superauth:login x", allowed))
listOf("/op x login", "/loginx", "/essentials:l x", "/minecraft:msg a register", "/", "login").forEach {
    assertFalse(isAllowedCommand(it, allowed), it)
}
assertEquals(BAD_NAME, refuseJoin("a b", emptyList(), null)); assertEquals(BAD_NAME, refuseJoin("ab", emptyList(), null))
assertEquals(ALREADY_ONLINE, refuseJoin("fran", listOf("Fran"), "Fran"))
assertEquals(WRONG_CASE, refuseJoin("fran", emptyList(), "Fran"))
assertNull(refuseJoin("Fran", emptyList(), "Fran"))
```

- [ ] **Step 2:** FAIL. **Step 3:** Solo se admite el prefijo de espacio de nombres `superauth:`. **Step 4:** PASS. Commit `feat: reglas de conexión y de comandos permitidos`.

### Task 6: Conexión y comandos en Paper

**Files:** Create `paper/{Settings,Messages,AuthState,ConnectionListener,AuthCommands}.kt`; Modify `paper/SuperAuthPaper.kt`, `src/main/resources/paper-plugin.yml` (permiso no requerido).

**Interfaces:**
- Consumes: `AuthService`, `refuseJoin`.
- Produces: `class AuthState { fun isAuthenticated(id: UUID): Boolean; fun authenticate(player: Player); fun forget(id: UUID); fun begin(id: UUID): Boolean; fun end(id: UUID) }` (`begin` devuelve `false` si ya hay una operación en curso); `class Settings(config: YamlFile)` con los valores de Global Constraints y las claves `password.min-length`, `password.max-length`, `attempts.*`, `session.enabled`, `session.seconds`, `auth.max-seconds`, `auth.reminder-seconds`, `ip.block-changes` (false), `commands.<register|login|changepassword>.name` y `.aliases`, `blocked-actions`.

Comportamiento:
- `AsyncPlayerPreLoginEvent`: `refuseJoin`, luego (si `ip.block-changes`) comparar `lastIp`; cualquier excepción → rechazar.
- Entrar: sin autenticar; si `resume` → autenticado. Si no, recordatorio cada 3 s (registro o login según la cuenta) y kick a los 60 s.
- Salir: `disconnect` solo si estaba autenticado; `forget`.
- `onEnable` trata a los conectados como recién entrados.
- Comandos con `CommandModule.registerCommand(plugin, name, aliases) { sender, args -> }`; consola rechazada; número de argumentos incorrecto → mensaje de uso.

- [ ] **Step 1: Test** (`paper/AuthStateTest.kt`): `begin` dos veces → `true`, `false`; tras `end` → `true`; `forget` borra autenticación y operación en curso.
- [ ] **Step 2:** FAIL. **Step 3:** Implementar. Antes de aplicar un resultado asíncrono, comprobar `player.isOnline` (`runFor` ya lo cubre con `retired`, que llama `end`).
- [ ] **Step 4:** `./gradlew build` → PASS. Commit `feat: registro y login en Paper`.

### Task 7: Bloqueo sin autenticar

**Files:** Create `paper/BlockListener.kt`; Modify `paper/SuperAuthPaper.kt`; Modify `build.gradle.kts` y Test `paper/BlockListenerTest.kt`.

**Interfaces:** Consumes: `AuthState.isAuthenticated`, `isAllowedCommand`.

`blocked-actions` (todas activas por defecto): `movement` (permite girar la cámara y caer), `chat`, `interact`, `block-break`, `block-place`, `damage` (recibir y causar), `item-drop`, `item-pickup`, `inventory`. Los comandos se bloquean siempre. Prioridad `LOWEST`, y `ignoreCancelled = false`.

- [ ] **Step 1: Test** con MockBukkit (`org.mockbukkit.mockbukkit:mockbukkit-v26.3:4.134.1`, solo test, como SimpleCoreAPI): para un jugador sin autenticar se cancelan `BlockBreakEvent`, `PlayerDropItemEvent`, `PlayerCommandPreprocessEvent("/spawn")` y no `"/login x"`; autenticado, nada se cancela; muerte sin autenticar conserva el inventario.
- [ ] **Step 2:** FAIL. **Step 3:** Implementar, incluidos `PlayerSwapHandItemsEvent`, `PlayerPortalEvent`, `InventoryOpenEvent`, `InventoryClickEvent`, `AsyncChatEvent`, `EntityDamageEvent`, `PlayerDeathEvent` (keep inventory). El aviso por escribir `login `/`register ` sin barra vale también autenticado.
- [ ] **Step 4:** PASS. Commit `feat: bloquear acciones sin autenticar`.

### Task 8: Ocultar claves de los logs

**Files:** Create `paper/LogFilter.kt`; Test `paper/LogFilterTest.kt`; Modify `build.gradle.kts` (`compileOnly` y test de `log4j-core`, en la versión de `log4j-api` que resuelve `paper-api`), `paper/SuperAuthPaper.kt`.

**Interfaces:** Produces: `class LogFilter(commands: Set<String>) : AbstractFilter { fun hides(message: String): Boolean }`.

- [ ] **Step 1: Test:** `hides` es `true` para `"Fran issued server command: /login secret"`, `/REGISTER a a`, `/superauth:l x`, `/changepassword a b`; `false` para `/spawn` y para un chat `"<Fran> usa /login"`.
- [ ] **Step 2:** FAIL. **Step 3:** Añadirlo al logger raíz en `onEnable` y quitarlo en `onDisable`; devolver `DENY` cuando `hides`. **Step 4:** PASS. Commit `feat: no registrar comandos con clave`.

### Task 9: README y prueba en servidor real

**Files:** Modify `README.md`; Create `docs/pruebas-fase-1.md`.

- [ ] **Step 1:** README: instalación, comandos, `config.yml`; advertir que en el proxy `log-command-executions` debe seguir en `false`.
- [ ] **Step 2:** Prueba manual en Paper 26.3 con `online-mode=false` (descargar el servidor requiere permiso del usuario). Anotar resultado de: registrar; reentrar dentro y fuera de 300 s; 5 claves malas; 60 s sin identificarse; segundo cliente con el mismo nombre; moverse, romper, comandos; `/reload confirm` con un jugador dentro (debe quedar sin autenticar); revisar `latest.log` sin claves.
- [ ] **Step 3:** `./gradlew build` → PASS. Commit `docs: instalación y pruebas de la fase 1`.
