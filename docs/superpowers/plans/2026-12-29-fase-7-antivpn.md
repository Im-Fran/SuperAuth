# Fase 7 AntiVPN Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans.

**Goal:** Rechazar en el prelogin las conexiones desde Tor, proxies o VPN según relaysniff.

**Architecture:** Un cliente `AntiVpn` en `auth/` (HttpClient del JDK, gson de la plataforma, caché en memoria). Lo usan el prelogin de Velocity y BungeeCord, y el de Paper cuando no está detrás de un proxy.

**Spec:** docs/superpowers/specs/2026-12-28-superauth-design.md (sección AntiVPN)

## Global Constraints
- `POST <url>/api/v1/check` con `{"ip":"…"}`; respuesta `{"listed":…,"categories":[…]}`.
- Bloquea `tor`, `proxy`, `vpn` (configurable). Sin respuesta 200 en 2 s, se deja entrar.
- Caché por el límite (120/min, 30/10 s). URL por defecto: `https://relaysniff-dev.franciscosolis.cl` (producción aún no resuelve).
- Las direcciones locales y privadas no se consultan. La IP nunca se escribe en el log.

## Review Focus
- Servicio caído o URL mal escrita: se entra, y el log lo dice sin inundarse.
- Respuesta 200 que no es el JSON esperado: se entra y no se guarda en caché.
- Muchas IP distintas: la caché tiene tope.
- Paper detrás de un proxy: no consulta, y lo avisa al arrancar.

### Task 1: cliente
- Create: `auth/AntiVpn.kt`; Test: `auth/AntiVpnTest.kt` (servidor HTTP del JDK)
- Produces: `AntiVpn(url, blocked: Collection<String>, timeout: Duration = 2.seconds, warn: (String) -> Unit)`, `blocks(address: InetAddress): CompletableFuture<Boolean>` (nunca falla)

### Task 2: plataformas
- Modify: `paper/Settings.kt`, `paper/ConnectionListener.kt`, `paper/SuperAuthPaper.kt`, `proxy/ProxyConfig.kt`, `velocity/SuperAuthVelocity.kt`, `bungee/SuperAuthBungee.kt`, textos `kick.vpn`
- Config: `antivpn.enabled` (true), `antivpn.url`, `antivpn.block`

### Task 3: prueba en servidores reales (PROXY protocol para simular IPs de ejemplo) y documentación
