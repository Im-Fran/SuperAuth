# Fase 3: pruebas

2026-12-28. `./gradlew build`: 60 pruebas, 0 fallos.

Paper 26.3 real con un bot de protocolo, que guarda como imagen el mapa que envía el servidor; el código se leyó a ojo de esa imagen.

| Caso | Resultado |
|---|---|
| `/register` con el captcha pendiente | Rechazado |
| Clic con el mapa, método `dialog` | Abre el diálogo del captcha |
| Código correcto | Aparece el diálogo de registro y la cuenta se crea |
| Código erróneo | Código y mapa nuevos |
| Tercer error (comando y teclado) | Expulsión |
| Soltar el objeto y cambiar de ranura con el mapa en la mano | El mapa sigue ahí |
| 7 diamantes en la mano al volver a entrar | El mapa los reemplaza y vuelven tras salir |
| Método `gui`: clic, cerrar el teclado | No se reabre solo |
| Método `gui`: cifras en el teclado | Aparece el teclado del PIN y la cuenta se crea |

**Encontrado y corregido:** con la inclinación inicial, un `4` se leía como `A`.

**Sin probar:** un cliente de Minecraft (cómo se ve el mapa en la mano y si se lee cómodo), Escape en el diálogo, `/reload` y una caída del servidor con el mapa en la mano.
