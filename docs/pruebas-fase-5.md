# Fase 5: pruebas

2026-12-28. `./gradlew build`: 80 pruebas, 0 fallos.

Paper 26.3 con SQLite y un bot de protocolo; MariaDB 11 como destino de `migrate`.

| Caso | Resultado |
|---|---|
| `/superauth` de un jugador | "Mi cuenta", sin el botón de administración |
| Subcomando sin permiso | Rechazado |
| Cambiar clave desde "Mi cuenta", primero con la actual errónea | Reaparece el diálogo; con la correcta, cambia |
| Panel: lista, poner clave, eliminar con confirmación | Funcionan |
| `setpassword` a alguien conectado | Se le expulsa y entra con la nueva |
| `premium <nombre>` | Petición guardada y expulsión |
| `forcelogin` | Entra |
| `reload` con un comando renombrado | El nombre nuevo funciona, nadie pierde la sesión |
| `info` desde la consola | Funciona |
| `migrate mysql` dos veces | 4 copiadas; después 0 copiadas y 4 ya estaban |
| Claves en el log | Ninguna |

**Encontrado y corregido:**
- Cambiar la clave ajena no expulsaba a quien ya estaba dentro (revisión de seguridad del commit).
- Alguien con un solo permiso podía actuar sobre un operador, sobre un administrador desconectado o, en MySQL, escribiendo su nombre con acentos (revisiones de seguridad).
- `superauth setpassword` sin barra y con más palabras se publicaba en el chat (revisión de seguridad).
- Tras renombrar `login` con `reload`, `/login <clave>` quedaba en el log.
- Al recargar con jugadores conectados, Paper registraba una `ConcurrentModificationException` al enviar los comandos. Tras reenviarlos un segundo después no volvió a salir en una repetición; al ser una carrera, puede reaparecer.

**Sin probar:** un cliente de Minecraft (aspecto de los menús), la búsqueda y las páginas del panel, el botón de premium de "Mi cuenta", `migrate` de MySQL a SQLite y la protección del equipo en el servidor (solo en pruebas automáticas).
