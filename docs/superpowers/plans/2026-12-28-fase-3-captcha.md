# Fase 3: captcha

**Meta:** un bot no puede registrarse ni probar claves sin leer una imagen.

**Spec:** [diseño](../specs/2026-12-28-superauth-design.md), sección "Captcha".

## Decisiones
- Código de 5 caracteres dibujado en un mapa que el jugador tiene en la mano. Con método `gui` son solo cifras (el teclado no tiene letras); en los demás, letras y cifras sin las ambiguas. Sin distinguir mayúsculas.
- Se pide antes de la clave: siempre al registrarse y, al iniciar sesión, con probabilidad `captcha.login-probability` (1.0). Una sesión reanudada no lo pide.
- Hasta resolverlo, `register`, `login` y el PIN se rechazan. Se rechazan también mientras la base aún no responde.
- Un inventario y un diálogo tapan el mapa, así que la respuesta no se abre sola: clic con el mapa abre el diálogo (se puede cerrar para volver a mirar) o el teclado (igual), según el método. `/captcha <código>` sirve siempre.
- Error: código nuevo. Al tercero (`captcha.attempts`), expulsión.
- El objeto que el mapa reemplaza viaja **dentro** del mapa (PDC), así se recupera aunque el servidor se caiga. Mientras lo tiene no puede soltarlo, moverlo ni cambiar de ranura, diga lo que diga `blocked-actions`.
- Un solo `MapView` para todos, guardado en `captcha-map.id`, con dibujo por jugador: el mundo no acumula archivos de mapa.

## Tareas
1. `CaptchaChallenges` (lógica) y el dibujo del código. Pruebas: acierto, error con código nuevo, agotado, mayúsculas, trazos dentro del mapa.
2. `CaptchaMap`: entregar y devolver el objeto reemplazado. Pruebas con MockBukkit.
3. Bloqueo forzado en `BlockListener` y estado `captchaPassed`.
4. `CaptchaPrompt`, comando, teclado, ajustes, textos y enganche en la conexión.
5. Prueba en Paper real con el bot, documentación.

## Review Focus
- Comando `register` enviado antes de que responda la base: debe rechazarse.
- Desconexión, recarga o apagado con el mapa en la mano: el objeto original vuelve.
- Mano vacía al entrar: queda vacía después.
