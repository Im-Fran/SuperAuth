# Fase 7: pruebas

2026-12-29. `./gradlew build`: 96 pruebas, 0 fallos.

Contra la API real de desarrollo de relaysniff, con un bot de protocolo que llega con IP de ejemplo mediante PROXY protocol: `185.220.101.1` (Tor) y `1.1.1.1` (hosting). Base de datos MariaDB 11.

| Caso | Resultado |
|---|---|
| Velocity 4.4.1, Tor | Expulsado antes de entrar, también la segunda vez (caché) |
| Velocity, hosting | Entra |
| BungeeCord, Tor y hosting | Igual que en Velocity |
| Paper sin proxy, Tor y hosting | Igual que en Velocity |
| Paper detrás de Velocity o BungeeCord | No consulta y lo avisa al arrancar |
| URL a un puerto cerrado | Se entra, con un aviso en el log |
| `antivpn.enabled: false` y `/superauth reload` en Paper | Tor entra |

**Sin probar:** un cliente de Minecraft real, la URL de producción (el dominio aún no resuelve), IPv6 contra el servicio y el límite de consultas (429 solo en pruebas automáticas).
