# Pruebas manuales de la fase 1

Paper 26.3 con `online-mode=false` y dos clientes. **Ninguna se ha ejecutado todavía.** Desde `127.0.0.1` no se reanudan sesiones: para probarlas hay que conectarse por la IP de la red local.

| # | Prueba | Se espera | Resultado |
|---|---|---|---|
| 1 | Registrarse | Entra y puede jugar | |
| 2 | Salir y volver antes de 300 s, y después | Sesión abierta; después pide clave | |
| 3 | 5 claves malas | La 6.ª dice cuántos minutos esperar | |
| 4 | No identificarse en 60 s | Kick | |
| 5 | Segundo cliente con el mismo nombre, y con otras mayúsculas | Rechazado; el primero sigue dentro | |
| 6 | Sin identificarse: caminar, romper, soltar, abrir inventario, `/spawn` | Nada funciona; se puede mirar y caer | |
| 7 | Escribir `login clave` en el chat | No se envía y avisa | |
| 8 | `/reload confirm` con un jugador dentro | Queda sin identificar | |
| 9 | Revisar `logs/latest.log` | Ninguna clave | |
| 10 | Base de datos inaccesible al arrancar | El servidor se apaga | |
