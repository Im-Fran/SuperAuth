# Pruebas manuales de la fase 1

Paper 26.3 con `online-mode=false` y dos clientes. El 2026-12-28 se ejecutó parte en un Paper 26.3-278 real con bots en vez de clientes (SQLite, IP reenviada). **Falta repetirlas con un cliente de Minecraft.** Desde `127.0.0.1` no se reanudan sesiones: para probarlas hay que conectarse por la IP de la red local.

| # | Prueba | Se espera | Resultado |
|---|---|---|---|
| 1 | Registrarse | Entra y puede jugar | Pasa (bot) |
| 2 | Salir y volver antes de 300 s, y después | Sesión abierta; después pide clave | Parcial: reanuda; no se probó la caducidad |
| 3 | 5 claves malas | La 6.ª dice cuántos minutos esperar | Pasa (bot) |
| 4 | No identificarse en 60 s | Kick | Pasa (bot) |
| 5 | Segundo cliente con el mismo nombre, y con otras mayúsculas | Rechazado; el primero sigue dentro | Pasa (bot) |
| 6 | Sin identificarse: caminar, romper, soltar, abrir inventario, `/spawn` | Nada funciona; se puede mirar y caer | Parcial: comandos bloqueados y no se mueve en vagoneta |
| 7 | Escribir `login clave` en el chat | No se envía y avisa | Pasa (bot), antes del último ajuste de alias |
| 8 | `/bukkit:reload confirm` con un jugador dentro | Queda sin identificar | Pasa (bot), con `/bukkit:reload confirm` |
| 9 | Revisar `logs/latest.log` | Ninguna clave | Pasa (bot) |
| 10 | Base de datos inaccesible al arrancar | El servidor se apaga | Pasa con MySQL inaccesible |
