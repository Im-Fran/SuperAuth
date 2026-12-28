# SuperAuth

Autenticación para servidores Minecraft, en Kotlin sobre [SimpleCoreAPI](https://github.com/Im-Fran/SimpleCoreAPI).

**Estado: proyecto base.** Abre la base de datos en Paper, Velocity y BungeeCord; todavía no autentica a nadie.

## Requisitos

- Java 25
- Paper 26.3+ y, para el modo premium, Velocity 4 o BungeeCord
- SimpleCoreAPI `0.3.0-SNAPSHOT` instalado en cada servidor y en el proxy

## Compilar

```bash
./gradlew build
```

El jar queda en `build/libs/` y sirve para Paper, Velocity y BungeeCord. Los proxies no traen SQLite, así que allí `database.type` es `mysql`, apuntando a la misma base que los servidores.

Ver [la revisión del SuperAuth anterior y la propuesta](docs/revision-superauth-antiguo.md).
