# Modo «bajo ataque» y scripts: diseño

Amplía el [diseño de SuperAuth](2026-12-28-superauth-design.md). Lo marcado **(mi decisión)** no se consultó.

## Modo bajo ataque
Se aplica en el prelogin, en el proxy si lo hay y si no en Paper (como el AntiVPN, y antes que él).

- **Activación:** `/superauth attack on|off|auto` (permiso `superauth.admin.attack`). `auto`, el inicial, lo enciende al llegar a `attack.auto.connections-per-minute` (60) y lo apaga `attack.auto.minutes` (10) después de la última vez **(mi decisión: los valores)**. El modo se guarda en la base, para que el proxy lo lea.
- **Quién entra:** solo cuentas con al menos `attack.min-playtime-minutes` (30) de juego. El tiempo es la estadística del servidor, que se guarda en la base al entrar y salir; el proxy suma además el tiempo conectado ya identificado **(mi decisión)**.
- **Límites por rango** (/24, /64): `attack.range.max-online` (3) y `attack.range.max-per-minute` (5).
- **Fila:** quien no cabe recibe su posición y conserva el turno si reintenta antes de `attack.queue-seconds` (60).

Una cuenta veterana se reconoce por el nombre: un atacante que lo use sigue necesitando la clave.

## Scripts
Un archivo por script en `plugins/SuperAuth/scripts/`, editable en el juego (`/superauth scripts`, permiso `superauth.admin.scripts`).

- **Fases:** `before` (al llegar), `during` (desde que se pide la clave hasta identificarse), `after` (ya dentro).
- **Condiciones:** `when` (`any`, `register`, `login`) y `permission`.
- **Repetición:** `every` segundos, mientras dure la fase.
- **Acciones:** las mismas líneas que `actions.*`, que siguen funcionando y se ejecutan antes. Los botones clicables son etiquetas `<click:…>` de MiniMessage en `msg`.
- **Seguridad (mi decisión):** un script con `cmd`, `console` o `<click` solo lo puede crear, cambiar, probar o borrar un operador o la consola.

## Fuera de alcance
Fila con servidor limbo, lenguaje de programación, editar scripts desde el proxy.
