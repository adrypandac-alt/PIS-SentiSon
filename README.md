# SentiSon: capa de datos con Couchbase Lite (propuesta)

Código de ejemplo aparte. No modifica SentiSon, SentiSon_Room ni el proyecto del equipo.

| Carpeta | Qué hay |
|---|---|
| `src/main/kotlin/com/sentison/data/local` | Apertura de la base, colecciones e índices |
| `.../data/model` | Clases de dominio, sin dependencias de Couchbase |
| `.../data/repository` | Catálogo, usuarios y preferencias, historial |
| `.../data/migration` | Copia única desde Room |
| `.../demo/Demo.kt` | Ejemplo de uso y creación de la base inicial (`gradle run`) |
| `database/sentison.cblite2` | Base ya creada: 9 sonidos, 4 contextos con sus reglas y 3 patrones, sin usuarios |
| `src/test` | 5 pruebas automáticas |
| `android/` | Inicialización en la app (no compilada aquí) |

## En la app Android
1. `implementation("com.couchbase.lite:couchbase-lite-android-ktx:4.1.3")` (Maven Central).
2. Copiar `src/main/kotlin/com/sentison/data` al módulo `app` y `android/SentiSonApp.kt` junto a `MainActivity`.
3. `contexts.json` va en `assets`.

La base de `database/` es opcional en el teléfono: `seed()` crea los mismos datos al primer arranque.

## Probar en PC
`gradle test` (usa la edición Java de Couchbase Lite). La edición 4.1.3 para Linux necesita ICU 76
(Debian 13, o Ubuntu 25.04 en adelante).

## Pendiente
- Los tiempos de `DEFAULT_PATTERNS` son de ejemplo: copiar los de `Vibracion.kt`.
- `RoomMigration` necesita que la app implemente `LegacySource` con sus DAO.
- No se ha compilado ni probado en un teléfono Android.

## Documentos
- [Propuesta NoSQL](docs/propuesta.md)
- [Rediseño](docs/diseno/README.md)
