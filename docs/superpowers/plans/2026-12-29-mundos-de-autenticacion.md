# Mundos de autenticación: plan

**Spec:** ../specs/2026-12-29-mundos-de-autenticacion-design.md
**Ejecución:** en la sesión, con TDD.

## Tarea 1: apartar y devolver (`paper/AuthSpawn.kt`)
- `parseSpawn(String): Spawn?` — `lobby:isla` o `mundo x y z yaw pitch`.
- `Stash(plugin).hide(player, destino): Boolean`, `restore(player)`, `holds(player)`.
- Tests: ida y vuelta de inventario, efectos, lugar y modo; ocultar dos veces conserva lo original; sin nada guardado no hace nada.

## Tarea 2: lobbies (`paper/Lobbies.kt`)
- `enum Lobby(isla, santuario, cristal)` con `blocks(): Map<Pos, Material>`; entrada en `0, 65, 0`.
- `Lobbies.world(lobby)`: carga o crea, construye si falta, borra y reintenta si no carga; `rebuild(lobby)`.
- Tests: cada lobby tiene suelo bajo la entrada, dos bloques libres encima y es distinto.

## Tarea 3: conexión
- `ConnectionListener`: ocultar antes de las acciones `before-*`; devolver al salir (tras el captcha) y si ya no hay punto.
- `PaperAuth.authenticate`: devolver antes de las acciones `after-*`. `onDisable`: devolver a todos.
- `AdminAction.LOBBY`, comando, menú, textos es/en, permiso, `auth-spawn: ''` por defecto.

## Tarea 4: prueba en Paper y documentación
Con bots: los 3 lobbies, punto propio, salir sin identificarse, caída del servidor, borrar el mundo.
