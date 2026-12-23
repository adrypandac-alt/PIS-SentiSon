package com.sentison.demo

import com.couchbase.lite.CouchbaseLite
import com.sentison.data.local.SentiSonDatabase
import com.sentison.data.model.SoundEvent
import com.sentison.data.model.SoundPreference
import com.sentison.data.repository.CatalogRepository
import com.sentison.data.repository.HistoryRepository
import com.sentison.data.repository.UserRepository
import java.nio.file.Files

/**
 * gradle run
 * 1) Crea la base inicial (solo catálogo) en database/sentison.cblite2
 * 2) Muestra un ejemplo de uso en una base temporal, para no meter datos ficticios en la inicial.
 */
fun main() {
    CouchbaseLite.init()
    val json = object {}.javaClass.getResource("/contexts.json")!!.readText()

    SentiSonDatabase(directory = "database").use { db ->
        CatalogRepository(db).seed(json)
        println("Base inicial: ${db.sounds.count} sonidos, ${db.contexts.count} contextos, ${db.patterns.count} patrones")
    }

    val temp = Files.createTempDirectory("sentison-demo").toFile()
    SentiSonDatabase(directory = temp.path).use { db ->
        val catalog = CatalogRepository(db).also { it.seed(json) }
        val users = UserRepository(db)
        val history = HistoryRepository(db)

        // El hash y la sal reales los calcula la app con PBKDF2.
        val user = users.register("Ana", "ana@correo.com", "hash-de-ejemplo", "sal-de-ejemplo")!!
        users.savePreference(user.id, "ladrido", SoundPreference(enabled = false))

        println("Reglas de Hogar:")
        catalog.rules("hogar").forEach { println("  ${it.soundCode}: prioridad ${it.priority}, umbral ${it.threshold}") }

        history.add(
            SoundEvent(
                user.id, "llanto_bebe", catalog.soundName("llanto_bebe")!!, "hogar",
                0.91, 3, 68.0, System.currentTimeMillis(),
            ),
        )
        println("Historial: " + history.latest(user.id).map { it.soundName })
    }
    temp.deleteRecursively()
}
