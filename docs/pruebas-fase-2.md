# Pruebas de la fase 2

El 2026-12-28, en un Paper 26.3-278 real con un bot de protocolo (SQLite, IP reenviada). **Falta repetirlas con un cliente de Minecraft**: el bot no dibuja nada, así que no se comprobó el aspecto ni el comportamiento de Escape.

| # | Prueba | Resultado |
|---|---|---|
| 1 | Diálogo: registrar con claves distintas y luego iguales | Se vuelve a mostrar; luego crea la cuenta |
| 2 | Diálogo: clave mala y luego buena | Se vuelve a mostrar; luego entra |
| 3 | Diálogo: botón de desconectar | Expulsa |
| 4 | Teclado: cerrarlo sin identificarse | Se reabre |
| 5 | Teclado: borrar, PIN distintos y luego iguales | Crea la cuenta y se cierra |
| 6 | Teclado: PIN malo y luego bueno | Avisa; luego entra |
| 7 | Teclado: 6 PIN malos | La 6.ª dice cuántos minutos esperar |
| 8 | `/pin` con `auth.method: commands` y sin cuenta | No abre el teclado |
| 9 | `/pin 1234` y `pin 1234` en el chat | El PIN no llega al log |

Sin probar: Escape en el diálogo, recarga con el teclado abierto, caducidad del diálogo a los 60 s.
