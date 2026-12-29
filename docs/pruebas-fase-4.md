# Fase 4: pruebas

2026-12-28. `./gradlew build`: 70 pruebas, 0 fallos.

Velocity 4.4.1 y BungeeCord (última compilación) delante de Paper 26.3, con MariaDB 11 y un bot de protocolo. Salvo que se diga, mismo resultado en los dos.

| Caso | Resultado |
|---|---|
| Base inaccesible al arrancar | Paper y Velocity se apagan (BungeeCord no se probó así) |
| `/premium confirm` identificado | Aviso, petición guardada y expulsión |
| Siguiente conexión | El proxy pide la verificación de Mojang |
| Conexión tras una verificación fallida | Normal: pide la clave y la cuenta no es premium |
| `/cracked confirm` | Quita el modo premium y expulsa |
| Cuenta premium por el proxy | Pide la verificación de Mojang |
| Cuenta premium, UUID verificada, directo al backend | Entra sin clave |
| Cuenta premium, otra UUID de Mojang | Pide la clave |
| Cambio de servidor forzado desde la consola del proxy | Ignorado antes de identificarse, permitido después |
| Base colgada durante el prelogin | No entra. Velocity avisa a los 10 s; BungeeCord corta a los 30 s sin mensaje |

El caso "directo al backend" usa el bot haciéndose pasar por el proxy, solo con Velocity.

**Encontrado y corregido:** BungeeCord mostraba `<red>` y `<yellow>` tal cual. La revisión de seguridad del commit avisó de que el premium se reconocía solo por el nombre, que en Mojang puede cambiar de dueño: ahora exige la UUID verificada.

**Sin probar:** una cuenta real de Mojang, es decir, que la verificación salga bien a través del proxy y marque la cuenta. Tampoco un cliente de Minecraft ni `premium.require-permission`.

## Cómo probar lo que falta
1. Con tu cuenta de Mojang, entra por el proxy, regístrate y escribe `/premium confirm`.
2. Vuelve a entrar: debe aparecer "Cuenta premium verificada" sin pedir clave.
3. `/cracked confirm` y vuelve a entrar: debe pedir la clave.
