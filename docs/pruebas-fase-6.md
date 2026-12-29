# Fase 6: pruebas

2026-12-29. `./gradlew build`: 87 pruebas, 0 fallos.

Paper 26.3 detrás de Velocity 4.4.1, con MariaDB 11, un bot de protocolo y un plugin de prueba que escucha los eventos.

| Caso | Resultado |
|---|---|
| Línea de `actions` mal escrita | Aviso en consola y se ignora |
| `before-*` con `msg` y `teleport` | Se ejecutan al pedir la clave |
| `after-register` con `console`, `wait`, `msg`, `lastlocation` | En orden; vuelve a la posición original |
| `after-login` tras desconectarse y volver | `lastlocation` devuelve a la posición original |
| `server lobby` | El proxy permite el cambio (el "lobby" de la prueba es el mismo servidor, que rechaza el nombre repetido) |
| Eventos antes y después | Llegan al otro plugin |
| `BeforeCaptchaEvent` cancelado | Sin captcha |
| `BeforeLoginEvent` cancelado | "Ahora no está permitido" |

**Encontrado y corregido:**
- Las variables de `msg` se mostraban sin reemplazar.
- Un placeholder que el jugador controle podía añadir argumentos a un comando de consola (revisión de seguridad). Esta corrección solo se probó con pruebas automáticas.

**Sin probar:** PlaceholderAPI (ni los `%superauth_*%` ni los placeholders dentro de las acciones), `cmd`, `resourcepack`, el aspecto de los títulos y `reload` con acciones.
