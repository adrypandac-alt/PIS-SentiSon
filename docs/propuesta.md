# SentiSon: propuesta NoSQL con Couchbase Lite y rediseño


## Resumen

Proponemos guardar los datos de SentiSon en Couchbase Lite: las 7 tablas de Room pasan a 7 colecciones de documentos JSON, organizadas en dos grupos. La capa de datos de ejemplo ya está escrita y pasó 5 pruebas en PC con la versión 4.1.3. Todavía no se ha compilado ni probado en un teléfono.

**Por qué en este proyecto:**

- El equipo ya confirmó que usará Couchbase, y el proyecto original ya trae `BaseDatosSentiSon.kt`.
- Las reglas nacen como JSON (`contexts.json`) y se guardan casi igual.
- Funciona sin internet, dentro del teléfono.
- Deja abierta la sincronización futura sin cambiar el modelo.

Room sigue siendo una buena opción para estos datos. El cambio se justifica por la decisión del equipo y la sincronización futura, y no porque Room falle.

## De relacional a documental

En Room cada dato vive en una tabla y se une con JOIN. En Couchbase Lite se guarda junto lo que se lee junto, y se referencia por clave lo que cambia por separado.

| Tabla Room | Colección | Decisión | Motivo |
| --- | --- | --- | --- |
| usuarios | personal.users | Un documento por cuenta | Se lee al iniciar sesión |
| (índice UNIQUE de correo) | personal.emails | Documento de reserva | La clave no se puede repetir |
| contextos | catalog.contexts | Un documento por contexto | Son 4 y casi no cambian |
| reglas\_contexto | catalog.contexts | **Embebidas** en el contexto | Siempre se leen con su contexto |
| sonidos | catalog.sounds | Referenciados por código | Los usan reglas, preferencias e historial |
| patrones\_vibracion | catalog.patterns | Referenciados | Un patrón sirve a muchos sonidos |
| preferencias\_usuario | personal.preferences | **Embebidas**: un documento por persona | Pocas y se leen todas juntas |
| eventos\_sonoros | personal.events | Un documento por aviso | Crece sin límite: nunca embeberlo en el usuario |

El historial copia además el nombre del sonido y el código del contexto. Así muestra lo que se avisó en ese momento, aunque luego cambie el catálogo.

## Colecciones y documentos

La base `sentison` tiene dos grupos (scopes): `catalog`, igual para todas las personas, y `personal`, propio de cada cuenta. El texto antes de cada ejemplo es la clave del documento.

`catalog.sounds` · `sound::sirena`

```json
{ "code": "sirena", "name": "Sirena" }
```

`catalog.contexts` · `context::hogar` (con dos de sus seis reglas)

```json
{
  "code": "hogar",
  "rules": {
    "alarma_humo": { "priority": 3, "threshold": 0.50 },
    "timbre":      { "priority": 2, "threshold": 0.60 }
  }
}
```

`catalog.patterns` · `pattern::attention` (tiempos de ejemplo, faltan los de `Vibracion.kt`)

```json
{ "name": "Atención", "timingsMs": [0, 200, 160, 200] }
```

`personal.users` · `user::<uuid>` y `personal.emails` · `email::ana@correo.com`

```json
{ "name": "Ana", "email": "ana@correo.com", "passwordHash": "…", "salt": "…" }
{ "userId": "user::<uuid>" }
```

`personal.preferences` · `prefs::user::<uuid>`

```json
{
  "userId": "user::<uuid>",
  "sounds": { "timbre": { "enabled": false, "patternId": "soft" } }
}
```

`personal.events` · `event::<uuid>`

```json
{
  "userId": "user::<uuid>", "soundCode": "sirena", "soundName": "Sirena",
  "contextCode": "urbano", "confidence": 0.91, "priority": 3,
  "levelDb": 78.0, "occurredAt": 1798041600000
}
```

## Índices, consultas e integridad

Solo el historial necesita índices: `(userId, occurredAt)` para la lista y `(userId, soundCode)` para el resumen. El resto se lee directo por clave.

| Operación (DAO en Room) | En Couchbase Lite |
| --- | --- |
| Reglas de un contexto | Leer `context::<código>` por clave |
| Preferencias de una persona | Leer `prefs::<userId>` por clave |
| Buscar cuenta por correo | Leer `email::<correo>` y luego el usuario |
| Últimos avisos | Consulta SQL++ (abajo) |
| Avisos por sonido | Consulta SQL++ con `GROUP BY` |

```sql
SELECT soundName, contextCode, confidence, occurredAt
FROM personal.events
WHERE userId = $userId
ORDER BY occurredAt DESC
LIMIT 50

SELECT soundCode, COUNT(*) AS total
FROM personal.events
WHERE userId = $userId AND occurredAt >= $since
GROUP BY soundCode
ORDER BY COUNT(*) DESC
```

Para que la pantalla se actualice sola, la consulta se expone como `Flow`, igual que en Room.

La base documental no tiene claves foráneas, así que esas reglas pasan al repositorio:

| Lo que hacía Room | Cómo se resuelve |
| --- | --- |
| Correo único | Documento `email::` guardado con `FAIL_ON_CONFLICT` |
| Clave foránea | Se comprueba que el sonido, patrón y usuario existan antes de guardar |
| Borrado en cascada | `deleteAccount` elimina cuenta, correo, preferencias e historial juntos |
| Transacciones | `inBatch` |
| Cambio de correo | El historial cuelga de `userId`, así que no se pierde |

## Conexión con la app y el PIS

La base va en la capa de datos. Las pantallas no conocen Couchbase, así que cambiar de base no obliga a rehacerlas.

*Diagram: La app solo toca la base a través de los repositorios (arquitectura en 3 capas)*

1\. Presentación · Pantallas Compose y ViewModels\
2\. Lógica · Motor de sonido YAMNet, reglas y alertas\
3\. Datos: repositorios · Catálogo, usuarios e historial\
Couchbase Lite en el teléfono · Funciona sin internet\
Fase futura, opcional: sincronizar con un servidor mediante Sync Gateway o Capella

Pasos para conectarlo:

1. Añadir `com.couchbase.lite:couchbase-lite-android-ktx:4.1.3`. Exige Android 7.0 (API 24) o superior.
2. Llamar a `CouchbaseLite.init(this)` una vez, en la clase `Application`.
3. Al arrancar, `seed()` carga `contexts.json` sin duplicar.
4. Los ViewModels usan los repositorios en lugar de los DAO.
5. Cuando el motor detecta un sonido: leer la regla, revisar la preferencia, vibrar y guardar el aviso.

Para el enfoque interdisciplinar del PIS, el modelo aporta evidencia a cada área: diseño de datos (esta propuesta), programación (capa de datos), interacción (rediseño) e impacto social (historial de avisos para personas sordas, siempre en el teléfono).

**Sincronización futura.** Los datos de `personal` podrían respaldarse en un servidor. Antes habría que mover la autenticación al servidor, no subir nunca el hash de la contraseña y pedir consentimiento. El correo único solo se garantiza dentro de un dispositivo; entre dispositivos lo debe validar el servidor.

## Migración, ventajas y límites

La migración copia Room a Couchbase Lite una sola vez y no borra nada de Room.

1. Cargar el catálogo.
2. Implementar `LegacySource` con los DAO actuales (con los códigos ya resueltos).
3. Ejecutar `RoomMigration.run`. Las claves salen de los id antiguos, así que repetirla tras un fallo no duplica.
4. Comparar la cantidad de filas y documentos.
5. Quitar Room solo en una versión posterior, cuando todo esté comprobado.

| Aspecto | Couchbase Lite | Room |
| --- | --- | --- |
| Estructura | Flexible, JSON | Fija, validada al compilar |
| Integridad | La cuida el código | La cuida la base |
| Lecturas anidadas | Un documento | JOIN |
| Consultas | SQL++, se revisan al ejecutar | SQL revisado al compilar |
| Sincronización | Incluida (requiere servidor) | Hay que programarla |
| Cifrado de la base | Solo edición Enterprise | Se puede añadir con SQLCipher |

La propuesta usa la edición Community. La base queda protegida por el aislamiento de apps de Android, sin cifrado propio.

## Rediseño en Figma

La propuesta presenta SentiSon como un asistente de uso diario para personas adultas y adolescentes. Está en un archivo nuevo: [SentiSon, rediseño asistente](https://www.figma.com/design/2022RPkvMlIOFcNSiFMtLi). El diseño del equipo no se tocó.

| Pantalla | Qué resuelve |
| --- | --- |
| Inicio | Si está escuchando, en qué contexto y qué pasó hoy |
| Alerta urgente | Se entiende de un vistazo: icono, palabra grande y patrón de vibración |
| Historial | Avisos por día y prioridad |
| Sonidos y vibración | Qué avisa cada contexto y con qué patrón |
| Música | Ritmo visual, intensidad y salida |
| Ajustes | Avisos, privacidad y borrado del historial |

**Criterios:** un solo color de acción; rojo y ámbar solo para prioridad y siempre con texto; fondo neutro; sin mascotas, premios ni degradados; botones grandes. Nada depende del sonido.

El diseño incluye tres ideas que la app aún no tiene y el equipo debe decidir: el botón «No era una sirena», el destello de linterna y el control de intensidad. Los nombres y horas que se ven son de ejemplo.

## Fuentes

- [Couchbase Lite en Maven Central](https://repo1.maven.org/maven2/com/couchbase/lite/couchbase-lite-android-ktx/maven-metadata.xml): versión 4.1.3
- [Comparación de ediciones de Couchbase Mobile](https://www.couchbase.com/?p=801): cifrado por edición
- [Repositorio HapticV3-Alertas](https://github.com/adrypandac-alt/HapticV3-Alertas): `contexts.json` y sonidos aún sin entrenar
