# Modo bajo ataque y scripts: pruebas

2026-12-29. `./gradlew build`: 113 pruebas, 0 fallos.

Con bots de protocolo que llegan con IP de ejemplo mediante PROXY protocol, y MariaDB 11.

| Caso | Resultado |
|---|---|
| Ataque en Paper, Velocity 4.4.1 y BungeeCord: desconocido y cuenta sin tiempo | Rechazados |
| Cuenta con tiempo de juego | Entra |
| Rango lleno (`max-online: 1`) | Posición 1 en la fila; entra al liberarse |
| `attack off` | Entra el desconocido |
| `auto` en Velocity con umbral 4 | Entran tres; desde la cuarta conexión, rechazados |
| Scripts `before`, `during` con `every`, `after` con `when: register` | Cada uno en su fase; `during` para al registrarse |
| `reload` con un script repetitivo | Sigue un solo bucle |
| Editor: crear, añadir acciones, mover, borrar, activar, repetir, probar | El archivo queda como se esperaba |
| Línea que no es una acción; nombre `../evil` | Rechazados |
| `/superauth scripts` sin permiso | No abre |

**Sin probar:** un cliente de Minecraft real (aspecto de menús y diálogos, botones clicables), el editor por alguien con permiso pero sin OP (la regla solo en pruebas automáticas), `server` desde un script y el encendido automático en Paper solo.
