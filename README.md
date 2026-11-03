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

## Ejecución interactiva (US 10)

Funciona como en la terminal: cada `println` llega apenas se evalúa, y cada `readInput` deja la ejecución en
espera hasta que el usuario responde. `readEnv` lee las variables que se mandan al iniciar.

```
POST /run/interactive                       {snippetId, language, version, envs} → {sessionId}
GET  /run/interactive/{id}/events?from=N    long polling (≤ 20 s): eventos con seq ≥ N
POST /run/interactive/{id}/input            {value, index} → responde el readInput pendiente
```

Eventos: `OUTPUT` (línea impresa), `INPUT_REQUEST` (espera input) y `FINISHED` (fin, con `errors`).
La UI no le habla al engine directo: pasa por snippet-service (`/snippet/{id}/interactive`,
`/snippet/interactive/{session}/...`), que chequea que tenga acceso al snippet.

**Tolerancia a fallos** (`interactive/InteractiveExecutionService`):

- Cada sesión corre en su propio hilo. El estado vive en Redis: eventos e inputs como listas append-only, con TTL.
- **Se cae el cliente:** los eventos quedan en Redis y al reconectar sigue leyendo desde su cursor (`from`).
- **Se cae el engine:** la instancia que corre la sesión renueva un *lease* cada 5 s. Si deja de renovarlo, el job
  de recuperación (cada 10 s, en esta instancia al levantarse o en otra réplica) toma la sesión y la re-ejecuta con
  los inputs ya recibidos. PrintScript es determinista con los mismos inputs y envs, así que los eventos que ya
  estaban encolados se saltean y la ejecución sigue donde quedó.
- **Se cae Redis:** la ejecución se corta sin marcarse como terminada y se retoma igual cuando Redis vuelve.
- **Inputs:** van con `index`, así que un reintento del mismo input se ignora y no se duplica. La UI los encola en
  `sessionStorage` y los reintenta hasta que el servidor los confirma; también retoma la sesión si se recarga la
  página.

Configuración (`application.yml`, todos con valor por defecto): `interactive.max-sessions` (50),
`interactive.input-timeout` (10m), `interactive.lease-ttl` (15s), `interactive.max-events` (10000),
`interactive.session-ttl` (1h).
