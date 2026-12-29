# Premium verificado en Paper sin proxy

Estado: aprobado el 2026-12-29.

Tomado de FastLogin (MIT, commit 9486138): pedir cifrado solo a las cuentas marcadas, nada mientras el plugin no esté listo, y la skin del perfil verificado. No se copia código. FastLogin rehace la criptografía y reenvía un paquete falso; aquí se encarga el propio `handleKey` de Paper.

## Objetivo
En un Paper `online-mode=false` sin proxy, una cuenta que active `/premium` entra sin clave **solo** si Mojang confirma que quien se conecta es su dueño.

## Cómo funciona Paper 26.3 (visto con `javap`)
- Con `online-mode=false`, `ServerLoginPacketListenerImpl.handleHello` crea el perfil sin pedir cifrado.
- `handleKey` hace toda la verificación (desafío, cifrado y `hasJoinedServer` de Mojang) y no comprueba `online-mode`: basta con que el estado sea `KEY`.
- Si Mojang no confirma, el propio servidor desconecta.

## Enfoques
| Enfoque | A favor | En contra |
|---|---|---|
| **A. Gancho propio que solo pide el cifrado (recomendado)** | Sin dependencias; la criptografía y Mojang los hace Paper | Usa clases internas: hay que probar cada versión |
| B. ProtocolLib o PacketEvents | API de paquetes mantenida | Otro plugin obligatorio y sigue necesitando las internas |
| C. Integrar FastLogin | Ya existe | Depende de su ritmo de actualización |
| D. Iniciar sesión con Microsoft por enlace | Sin tocar el protocolo | Exige una app de Azure aprobada por Mojang y que el jugador confíe en ella |

## Diseño (A)
1. Con `ChannelInitializeListenerHolder`, un manejador Netty ve el primer paquete (`ServerboundHelloPacket`).
2. Si el nombre es de una cuenta premium, o pidió `/premium` hace menos de 5 minutos desde esa IP, pone el estado en `KEY` y envía `ClientboundHelloPacket`. Si no, deja pasar el paquete.
3. Paper verifica con Mojang. En `AsyncPlayerPreLoginEvent` la verificación se reconoce por el UUID de Mojang (versión 4; sin ella es la versión 3 derivada del nombre).
4. Se guarda el UUID de Mojang en la cuenta y **se devuelve el UUID offline** al perfil: inventario, permisos y datos se conservan, y llega la skin.
5. La cuenta entra sin clave. Si el UUID de Mojang no es el guardado, se rechaza.

`/premium` y `/cracked` pasan a existir en Paper, con la misma confirmación que en el proxy y sus mismos textos.

## Seguridad
- **Falla cerrado:** el autologin exige el UUID de Mojang de esa conexión. Si el gancho no se carga (cambio de Paper), la función se desactiva, avisa en el log y las cuentas premium usan su clave.
- Quien no sea premium y active `/premium` por error recibe "sesión no válida" una vez; la petición se gasta y al volver a entrar usa su clave.
- Si Mojang no responde, las cuentas premium no pueden entrar mientras dure.
- Solo sin proxy y con `premium.autologin: true` (solo un operador puede cambiarlo).

## Fuera
Spigot, Bedrock/Geyser, y cambiar el UUID al de Mojang.

## Prueba
Con bots: se pide el cifrado solo a quien corresponde y un cliente sin sesión es rechazado. El éxito completo necesita una cuenta premium real, o un servidor de sesión falso si authlib deja redirigirlo (sin comprobar).
