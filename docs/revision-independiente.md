# Revisión independiente

2026-12-29, sobre `ca3ab4e`. Un revisor sin contexto previo leyó todo `src/main`.

## Corregido
| Gravedad | Fallo | Corrección |
|---|---|---|
| Crítico | Sin `auth-server`, un impostor expulsado, o con otro último servidor, jugaba sin clave | El proxy no arranca sin él |
| Crítico | Quien usara el nombre de un operador conservaba el OP antes de identificarse | Se quita el OP hasta identificarse; sin cambio de modo ni teletransporte de espectador |
| Importante | Con proxy, el modo bajo ataque rechazaba a los veteranos | El proxy suma el tiempo conectado |
| Importante | MySQL remoto sin certificado verificable apagaba el servidor | `database.ssl-mode` |
| Importante | Ocupar un nombre dejaba fuera a su dueño | Desde la última IP de la cuenta se expulsa a quien no se identificó |

`./gradlew build`: 123 pruebas, 0 fallos. Con bots en Paper solo, Velocity y BungeeCord: OP retirado y devuelto, dueño que recupera su nombre, tiempo sumado. En Velocity, el proxy se apaga sin `auth-server`.

**Sin probar en vivo:** los paquetes de F3+F4, espectador y reglas del juego con un cliente real; `ssl-mode` contra un MySQL remoto.

## Pendiente (menores)
1. El modo `auto` no avisa en el log al encenderse ni dice si está activo, y los reintentos lo prolongan.
2. `setpassword` y `unregister` solo expulsan en el servidor donde se escriben.
3. Bajar `password.max-length` deja fuera del diálogo a quien tenga una clave más larga.
4. Con un mundo con espacios en el nombre, `lastlocation` pierde la posición.
5. Posible interbloqueo en MySQL si dos jugadores entran a la vez (inferido, sin reproducir).
6. Tras `reload`, quien se está identificando conserva el temporizador anterior.
