package com.sentison.data.local

import com.couchbase.lite.Collection
import com.couchbase.lite.Database
import com.couchbase.lite.DatabaseConfiguration
import com.couchbase.lite.ValueIndexConfiguration

/**
 * Abre la base y crea colecciones e índices. Es la única clase que conoce la estructura física.
 * Antes de usarla, la app debe llamar una vez a CouchbaseLite.init(...).
 */
class SentiSonDatabase(name: String = "sentison", directory: String? = null) : AutoCloseable {

    val database: Database = Database(
        name,
        DatabaseConfiguration().also { config -> if (directory != null) config.directory = directory },
    )

    // Ámbito "catalog": datos que trae la app, iguales para todas las personas.
    val sounds: Collection = database.createCollection("sounds", CATALOG)
    val contexts: Collection = database.createCollection("contexts", CATALOG)
    val patterns: Collection = database.createCollection("patterns", CATALOG)

    // Ámbito "personal": datos de cada cuenta.
    val users: Collection = database.createCollection("users", PERSONAL)
    val emails: Collection = database.createCollection("emails", PERSONAL)
    val preferences: Collection = database.createCollection("preferences", PERSONAL)
    val events: Collection = database.createCollection("events", PERSONAL)

    init {
        // Historial: filtra por usuario y ordena por fecha.
        events.createIndex("idx_events_user_date", ValueIndexConfiguration("userId", "occurredAt"))
        // Resumen: cuenta por sonido dentro de un usuario.
        events.createIndex("idx_events_user_sound", ValueIndexConfiguration("userId", "soundCode"))
    }

    override fun close() = database.close()

    companion object {
        const val CATALOG = "catalog"
        const val PERSONAL = "personal"
    }
}
