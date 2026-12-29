# Mundos de autenticación

Aprobado el 2026-12-29. Solo backend Paper (Spigot queda fuera).

## Qué
Un administrador elige dónde se identifican los jugadores: uno de 3 lobbies generados por código o un punto propio del servidor. Allí están sin inventario ni efectos; al identificarse recuperan inventario, efectos, modo de juego y lugar.

## Enfoques
- **Generar por código (elegido):** sin binarios en el jar y regenerable.
- Estructuras `.nbt` en el jar: pequeñas, pero son archivos que se editan a mano.

## Decisiones
- `/superauth lobby [isla|santuario|cristal|here|off|rebuild]` (permiso `superauth.admin.lobby`) y botón en el panel. Sin argumento, menú. Se guarda en `auth-spawn` de `config.yml` y aplica al momento.
- Lo apartado se guarda en los datos del propio jugador, en la misma escritura que vacía el inventario: una caída no lo borra ni lo duplica. Al salir sin identificarse se devuelve.
- Solo se aparta a quien tiene que identificarse; quien entra por sesión o premium no se mueve.
- Los mundos `superauth_<lobby>` son vacíos y solo un administrador puede construir en ellos. Se construyen si faltan los bloques del punto de entrada; si el mundo no carga, se borra y se crea de nuevo. `rebuild` los reconstruye conservando lo que no pise la plantilla.
- Si el lobby o el mundo del punto no existen, el jugador se queda donde está, con su inventario.
