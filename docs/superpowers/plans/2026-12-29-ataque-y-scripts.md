# Bajo ataque y scripts Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans.

**Spec:** docs/superpowers/specs/2026-12-29-ataque-y-scripts-design.md

## Review Focus
- Ráfaga de conexiones simultáneas del mismo rango: no se supera `max-online`.
- Quien abandona la fila no bloquea a los de atrás.
- `reload` no deja bucles repetitivos duplicados.
- Nombre de script con `../`: rechazado.
- Archivo YAML roto: se ignora con aviso, sin tumbar el plugin.

### Task 1: puerta de ataque (`auth/AttackGate.kt`, `auth/AttackModeStore.kt`, `User.playtime`)
`AttackGate.check(name, address, playtime: Duration?, online: List<Pair<String, InetAddress>>): Verdict` (`Allowed`, `Unknown`, `Queued(position)`)

### Task 2: plataformas, comando `attack`, textos y config

### Task 3: scripts (`paper/Scripts.kt`, `Extensions.kt`)
`ScriptStore(folder, warn)`: `all()`, `get(name)`, `save(script)`, `delete(name)`, `reload()`; `Script.needsOperator`

### Task 4: editor (`paper/ScriptMenus.kt`)

### Task 5: prueba en servidores y documentación
