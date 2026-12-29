# Fase 6: acciones, eventos, placeholders y títulos

**Spec:** [diseño](../specs/2026-12-28-superauth-design.md), sección "Extensiones".

## Decisiones
- `actions.before-register|before-login|after-register|after-login`: listas de `tipo valor` (`msg`, `cmd`, `console`, `teleport`, `server`, `wait`, `lastlocation`, `resourcepack`). `before-*` corre al pedirle que se identifique; `after-*` al entrar, también por sesión, premium o `forcelogin` (como login).
- Una secuencia `before` se corta si el jugador se identifica durante un `wait`.
- La posición anterior a un `teleport` sin identificar se guarda en el jugador (PDC): sobrevive a desconexiones y caídas, y `lastlocation` vuelve a ella.
- `{player}`, `{world}`, `{x}`, `{y}`, `{z}`, `{yaw}`, `{pitch}` y placeholders de PlaceholderAPI. En `msg`, los valores entran como texto plano: nadie puede inyectar formato.
- `server` usa el canal `BungeeCord` y espera a que el proxy sepa que está identificado.
- Eventos en `cl.franciscosolis.superauth.paper.api`: `Before*` cancelables (`Register` y `Login` rechazan el intento; `Captcha` lo omite) y `After*`.
- `%superauth_authenticated|registered|method|premium%`.
- Títulos al entrar, con los textos en `lang/`; `titles.enabled`.

## Tareas
1. `parseAction` y sustitución de variables, con pruebas. 2. Ejecutor, títulos, eventos y placeholders. 3. Prueba en Paper y documentación.
