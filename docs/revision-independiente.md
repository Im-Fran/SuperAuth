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

## Revisión automática posterior
Tres fallos en las correcciones anteriores, ya resueltos (129 pruebas):
- El OP volvía con el nivel por defecto, más alto que el de un operador de nivel bajo. Ahora vuelve igual; probado en Paper con niveles 1 y 2.
- Un `/deop` mientras estaba retirado no hacía nada y el OP volvía. Probado en Paper desde la consola.
- Desde una IP local, que todos comparten si el proxy no reenvía IP, se podía expulsar a quien se identificaba.

Una segunda pasada encontró que un `/deop` por RCON o dentro de `execute … run` no se veía; corregido y cubierto por pruebas (130). Un `/deop` dentro de una función o hecho por un plugin sin comando sigue sin detectarse.

## Menores, corregidos
| Fallo | Corrección | Comprobado |
|---|---|---|
| El modo `auto` no avisaba ni decía si estaba activo, y los reintentos lo prolongaban | Aviso en el log, `/superauth attack` dice si está activo, y repetir nombre e IP cuenta una vez por minuto | Pruebas; log y comando en Paper solo |
| `setpassword` y `unregister` solo expulsaban en el propio servidor (también `premium` y `cracked`) | Se pide al proxy con `KickPlayer`; sin nadie en el servidor para enviarlo, se avisa a quien escribió el comando | Pruebas; **sin probar con dos servidores** |
| Bajar `password.max-length` dejaba fuera del diálogo las claves más largas | Los campos de la clave actual admiten hasta 256 | Pruebas |
| `lastlocation` perdía la posición en mundos con espacios | Se leen los números desde el final | Pruebas |
| Posible interbloqueo en MySQL al entrar dos a la vez | `REPLACE INTO` en vez de `DELETE` e `INSERT` | Pruebas existentes; el interbloqueo no se reprodujo |
| Tras `reload`, quien se identificaba conservaba el temporizador anterior | Cada petición de clave anula los temporizadores anteriores | Pruebas; recarga en Paper solo |
