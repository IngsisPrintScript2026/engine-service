# engine-service

Servicio que ejecuta, valida, formatea, lintea y testea snippets. Hoy soporta **PrintScript**, usando la
librería publicada por [IngsisPrintScript2026/PrintScript](https://github.com/IngsisPrintScript2026/PrintScript)
en GitHub Packages.

## Cómo consume PrintScript

Igual que el `printscript--tck`:

- Coordenadas `org.example:com.ingsis.<módulo>:<versión>`: `engine`, `common`, `charstream`, `lexer`, `parser`,
  `interpreter`, `formatter`, `sca`.
- La versión por defecto es `latest.release`. Para fijar una: `./gradlew build -PprintscriptVersion=1.2.3`.
- Credenciales (necesitan el scope `read:packages`): `-Pgpr.user/-Pgpr.key` (es lo que usa el `Dockerfile`),
  `-PgprUser/-PgprToken`, o las variables de entorno `USERNAME`/`TOKEN` o `GITHUB_ACTOR`/`GITHUB_TOKEN`.

El adapter es `engine/printscript/PrintScriptEngine`, que replica el `CustomImplementationFactory` del TCK:

| Operación | API de PrintScript |
|-----------|--------------------|
| validate  | `service.ValidationService` (sintaxis y semántica, sin ejecutar) |
| format    | `service.FormatService` + config YAML (`YamlFormatRulesLoader`) |
| analyze   | `service.LintService` + config YAML (`YamlScaRulesLoader`) |
| execute   | `interpreter.DefaultInterpreter` con `DefaultFunctionRegistry` propio |

`execute` no pasa por `ExecuteService` porque ese servicio lee `readEnv` de `System.getenv`. Acá los inputs
(`readInput`) y las variables de entorno (`readEnv`) salen del request, así un snippet no puede leer el entorno
del servidor.

Para sumar otro lenguaje: implementar `LanguageEngine` y registrarlo en `LanguageEngineFactory`.

## Endpoints (`/run`)

`POST /execute`, `/validate`, `/format`, `/analyze`, `/test`. Lint, formato y tests también se procesan de
forma asíncrona con Redis Streams (`redis/requestConsumer`).

## Correr local

```bash
USERNAME=<github-user> TOKEN=<token con read:packages> ./gradlew test
```
