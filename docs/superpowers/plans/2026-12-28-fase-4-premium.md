# Fase 4: premium en proxies

**Meta:** el dueño de una cuenta de Mojang entra sin clave; los demás siguen como hasta ahora.

**Spec:** [diseño](../specs/2026-12-28-superauth-design.md), sección "Premium". Estado: **plan sin aprobar**.

**Arquitectura:** el proxy (Velocity o BungeeCord) decide quién entra en online mode leyendo la base MySQL que comparte con los servidores. El backend y el proxy se hablan por `MessagingModule`.

## Flujo
1. Ya autenticado, el jugador escribe `/premium` y luego `/premium confirm`. El aviso dice que cambia su UUID (inventario y datos) y que sin esa cuenta de Mojang no podrá completar la verificación.
2. El proxy guarda una **verificación pendiente** (nombre e IP, 5 minutos) y lo expulsa.
3. En la siguiente conexión desde esa IP el proxy consume la pendiente y exige online mode. Si Mojang lo verifica, la cuenta queda premium. Si falla, no cambia nada y la conexión posterior vuelve a ser normal.
4. Desde entonces el proxy exige online mode a ese nombre, y Paper lo autentica sin clave ni captcha si la cuenta es premium **y** su UUID es versión 4.
5. `/cracked` y `/cracked confirm` lo devuelven a clave.

## Decisiones (revísalas)
- **Verificación antes de marcar premium** (pasos 2 y 3). Sin ella, quien no es dueño del nombre se queda fuera de su cuenta y el dueño real en Mojang podría entrar en ella.
- **`premium.autologin` desactivado por defecto** en cada backend. Se activa a mano cuando el backend solo es accesible desde el proxy: el forwarding de BungeeCord no va firmado y cualquiera que llegue directo podría hacerse pasar por premium.
- **SuperAuth solo necesita estar en el servidor de autenticación.** El proxy no deja cambiar de servidor hasta que ese backend avisa. Instalado en varios, los demás piden clave salvo sesión abierta (nunca a operadores).
- **`auth-server` opcional.** Si está, se entra por él; si no, el jugador se queda en el primero al que llegue.
- **Comandos sin autenticar:** el proxy no ejecuta los suyos (`/server`, `/glist`...), los deja pasar al backend, que ya los filtra.
- **Permisos:** `/premium` y `/cracked` para todos; con `premium.require-permission: true` exigen `superauth.premium` / `superauth.cracked`.
- **Si la base falla** en el proxy, no se entra.

## Tareas
1. **Datos:** `UserRepository.setPremium(name, premium)` y `PremiumRequests(database, clock)` con `request(name, ip)` / `consume(name, ip): Boolean`. Pruebas en SQLite: caduca, se consume una vez, otra IP no sirve.
2. **Reglas del proxy,** sin API de proxy (`proxy/ProxyRules`): qué hacer en el prelogin, si un cambio de servidor se permite, qué hace un comando sin autenticar, y la doble confirmación. Pruebas de cada una.
3. **Aviso backend → proxy:** el backend envía `auth` al autenticar, reintentando mientras el canal no esté anunciado; ajustes `premium.autologin`. Prueba del mensaje y de la condición de autologin.
4. **Velocity:** `PreLoginEvent` (asíncrono), `PostLoginEvent`, `ServerPreConnectEvent`, `CommandExecuteEvent`, `/premium`, `/cracked`, textos es/en.
5. **BungeeCord:** lo mismo con `PreLoginEvent` (`registerIntent`), `ServerConnectEvent` y `ChatEvent`.
6. **Prueba real:** MariaDB en Docker, Velocity, BungeeCord y Paper con el bot. Documentación.

## Review Focus
- Base caída o lenta durante el prelogin: conexión rechazada, nunca offline "por si acaso".
- Un cliente que envía el mensaje de autenticado: se descarta (lo hace SimpleCoreAPI) y el proxy solo acepta los que vienen del backend.
- Reconexión al proxy: el estado de autenticado no sobrevive a la desconexión.
- Jugador premium con el autologin desactivado: entra por clave, como antes.
- Cambio de servidor forzado por otro plugin antes de autenticarse: también se niega.

## Lo que no se podrá probar aquí
Entrar con una cuenta real de Mojang. El bot comprueba que el proxy **pide** la verificación y que sin ella no se entra; el éxito (pasos 3 y 4) lo tienes que probar tú.
