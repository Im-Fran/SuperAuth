# Fase 2: PIN y diálogo nativo

**Objetivo:** que un jugador se registre e identifique con un PIN de 4 dígitos en un inventario o con un diálogo nativo, además de por comandos.
**Spec:** [diseño](../specs/2026-12-28-superauth-design.md). Sobre `MenuModule` y `DialogModule` de SimpleCoreAPI.

## Decisiones
- `auth.method` (`dialog` por defecto, `gui`, `commands`) es el método de las cuentas nuevas. Una cuenta usa siempre el método con el que se registró; `/register` la crea como `commands`.
- El PIN son 4 dígitos, también al cambiarlo con `/changepassword`.
- Teclado: registrar pide el PIN dos veces; botón de confirmar; borrar (izquierdo un dígito, derecho todo); desconectar. Al cerrarlo se reabre; `/pin` también lo abre.
- Diálogo: no se cierra con Escape, tiene botón de desconectar y se vuelve a mostrar con el error en su texto.
- Los dígitos son objetos con nombre y cantidad, no cabezas con textura.

## Tareas
1. `AuthService`: método al registrar, validación de PIN, `AuthResult.NotAPin`; clave en el chat con PIN. Tests: `AuthServiceTest`, `RulesTest`.
2. PIN: `PinEntry` (lógica, con tests), `PinMenu`, excepción del menú propio en `BlockListener` (test), `/pin`.
3. Diálogo: `DialogPrompt`, `auth.method` en `Settings` (test).
4. Prueba en un Paper 26.3 real y documentación (`README.md`, `docs/pruebas-fase-2.md`).
