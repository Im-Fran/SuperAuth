# Política de seguridad

## Versiones con soporte

Solo la última versión. Las correcciones entran en `dev` y salen en la siguiente.

## Cómo reportar una vulnerabilidad

**No abras un issue público por un problema de seguridad.** Repórtalo en privado:
[**Report a vulnerability**](https://github.com/Im-Fran/SuperAuth/security/advisories/new).

Incluye qué consigue un atacante, los pasos para reproducirlo, la versión de SuperAuth y de Paper,
Velocity o BungeeCord, y la configuración relevante (sin claves ni IPs reales).

Recibirás una respuesta en unos días. Da un margen razonable para corregirlo antes de publicarlo.

## Alcance

Interesa especialmente todo lo que permita entrar o actuar como otra cuenta: saltarse la clave, el
PIN, el captcha o la verificación premium, escalar permisos, o leer claves desde los registros o la
base de datos.

Las limitaciones ya descritas en la sección [Seguridad del README](../README.md#seguridad) no son
vulnerabilidades nuevas.
