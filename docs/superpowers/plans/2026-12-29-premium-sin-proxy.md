# Premium sin proxy: plan

**Spec:** ../specs/2026-12-29-premium-sin-proxy-design.md · en la sesión, con TDD.

1. `auth/PremiumMode.kt`: `changePremium` (sacado de `ProxyAuth.change`, que lo llama).
2. `paper/VerifiedLogins.kt`: recuerda por nombre e IP el UUID de Mojang hasta que entra; una conexión sin verificar lo borra.
3. `paper/Handshake.kt`: gancho Netty y reflexión; se autocomprueba al arrancar y falla cerrado.
4. `paper/PremiumLogin.kt`: a quién verificar, `PreLogin` (UUID offline y skin, rechazo si no es el dueño), `/premium` y `/cracked`; `ConnectionListener` usa el UUID verificado.
5. Prueba en Paper con un cliente Java y un servidor de sesión falso.
