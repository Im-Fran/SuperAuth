# Fase 5: mi cuenta y administración

**Spec:** [diseño](../specs/2026-12-28-superauth-design.md), sección "Cuenta y administración".

## Decisiones
- `/superauth` (alias `/sauth`) sin argumentos abre **Mi cuenta**: cambiar clave (diálogo, también para cuentas con PIN), modo premium (solo si `premium.autologin`; envía al chat el `/premium` o `/cracked` para que lo reciba el proxy) y, con permiso, el panel de administración.
- Permisos `superauth.admin.<subcomando>`, todos bajo `superauth.admin.*` (por defecto, operadores). El panel pide `info`. Cada acción comprueba su permiso al ejecutarse, venga del comando o del menú.
- Panel: lista paginada con la búsqueda de `MenuModule`; por usuario: cambiar clave, premium/cracked, forzar entrada y eliminar (con confirmación).
- `/superauth premium <nombre>` **no** marca la cuenta: deja una petición para su última IP, y la verificación de Mojang decide. Así un administrador no puede dejar a nadie fuera.
- `setpassword` no se registra en la consola ni se envía al chat.
- `reload` relee configuración y textos sin desconectar a nadie ni olvidar quién está identificado. La base de datos no se cambia en caliente.
- `migrate <sqlite|mysql>` copia las cuentas a la otra base (con los datos de `database.*`), sin pisar las que ya existan. Sesiones e intentos no se copian.
- Fuera: el editor de ajustes e idioma del SuperAuth anterior (no está en el diseño).

## Tareas
1. Lógica: `setPassword`, `Administration` (eliminar, cracked, pedir premium, copiar usuarios), filtro y aviso de chat para `setpassword`. Pruebas en SQLite.
2. `AdminActions` (permiso y respuesta), comando, menús, diálogos, recarga.
3. Prueba en Paper con el bot y documentación.
