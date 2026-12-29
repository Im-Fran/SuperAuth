# Contribuir a SuperAuth

## Preparación

Necesitas JDK 25. SimpleCoreAPI se descarga del repositorio de snapshots de Sonatype.

```bash
git clone git@github.com:Im-Fran/SuperAuth.git
cd SuperAuth
./gradlew build
```

El jar queda en `build/libs/`. Para probarlo, cópialo junto a SimpleCoreAPI en `plugins/`.

## Estructura

| Carpeta (en `src/main/kotlin/cl/franciscosolis/superauth/`) | Contenido |
|---|---|
| `auth/` | Cuentas, claves, sesiones, AntiVPN y modo bajo ataque, comunes a todas las plataformas |
| `paper/` | El plugin del servidor |
| `proxy/` | Lo que deciden igual Velocity y BungeeCord |
| `velocity/`, `bungee/` | Cada proxy |

Los diseños y planes están en `docs/superpowers/`.

## Cambios

- Crea una rama desde `dev`: `im-fran/<tipo>/<descripcion-kebab>` (o `<tipo>/<descripcion>` si no eres del equipo).
- Commits firmados y con [Conventional Commits](https://www.conventionalcommits.org/es/v1.0.0/), en español. Se mergea sin squash, así que todos cuentan.
- Cada corrección o función lleva una prueba que falle sin el cambio. `./gradlew build` debe pasar.
- Abre el PR contra `dev`. No hay push directo.
- Partes del plugin usan clases internas de Paper: si las tocas, pruébalo en un servidor real y dilo en el PR.
