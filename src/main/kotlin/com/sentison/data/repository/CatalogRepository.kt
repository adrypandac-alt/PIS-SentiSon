package com.sentison.data.repository

import com.couchbase.lite.MutableDictionary
import com.couchbase.lite.MutableDocument
import com.sentison.data.local.SentiSonDatabase
import com.sentison.data.model.ContextRule
import com.sentison.data.model.VibrationPattern

/** Sonidos, contextos (con sus reglas embebidas) y patrones de vibración. */
class CatalogRepository(private val db: SentiSonDatabase) {

    /**
     * Carga el catálogo desde contexts.json. Se puede llamar en cada arranque:
     * las claves son fijas, así que reescribe los mismos documentos sin duplicar.
     */
    fun seed(contextsJson: String, names: Map<String, String> = DEFAULT_NAMES) {
        val root = MutableDictionary(contextsJson)
        val contexts = requireNotNull(root.getDictionary("contexts")) { "contexts.json sin 'contexts'" }
        val classes = requireNotNull(root.getArray("classes")) { "contexts.json sin 'classes'" }

        db.database.inBatch<Exception> {
            DEFAULT_PATTERNS.forEach { savePattern(it) }

            for (i in 0 until classes.count()) {
                val code = classes.getString(i) ?: continue
                if (code == "fondo") continue // clase de "ruido", no genera avisos
                db.sounds.save(
                    MutableDocument("sound::$code")
                        .setString("code", code)
                        .setString("name", names[code] ?: code),
                )
            }

            for (contextCode in contexts.keys) {
                val rules = contexts.getDictionary(contextCode) ?: continue
                val document = MutableDocument("context::$contextCode").setString("code", contextCode)
                val embedded = MutableDictionary()
                for (soundCode in rules.keys) {
                    val rule = rules.getDictionary(soundCode) ?: continue
                    // Integridad: una regla no puede apuntar a un sonido inexistente.
                    require(db.sounds.getDocument("sound::$soundCode") != null) { "Sonido desconocido: $soundCode" }
                    embedded.setDictionary(
                        soundCode,
                        MutableDictionary()
                            .setInt("priority", rule.getInt("prioridad"))
                            .setDouble("threshold", rule.getDouble("umbral")),
                    )
                }
                document.setDictionary("rules", embedded)
                db.contexts.save(document)
            }
        }
    }

    fun savePattern(pattern: VibrationPattern) {
        val document = MutableDocument("pattern::${pattern.id}")
            .setString("name", pattern.name)
        val timings = com.couchbase.lite.MutableArray()
        pattern.timingsMs.forEach { timings.addLong(it) }
        document.setArray("timingsMs", timings)
        db.patterns.save(document)
    }

    fun pattern(id: String): VibrationPattern? {
        val document = db.patterns.getDocument("pattern::$id") ?: return null
        val timings = document.getArray("timingsMs") ?: return null
        return VibrationPattern(id, document.getString("name").orEmpty(), List(timings.count()) { timings.getLong(it) })
    }

    fun soundName(code: String): String? = db.sounds.getDocument("sound::$code")?.getString("name")

    /** Reglas de un contexto, de mayor a menor prioridad. Una sola lectura por clave, sin JOIN. */
    fun rules(contextCode: String): List<ContextRule> {
        val rules = db.contexts.getDocument("context::$contextCode")?.getDictionary("rules") ?: return emptyList()
        return rules.keys.mapNotNull { soundCode ->
            rules.getDictionary(soundCode)?.let {
                ContextRule(soundCode, it.getInt("priority"), it.getDouble("threshold"))
            }
        }.sortedWith(compareByDescending<ContextRule> { it.priority }.thenBy { it.soundCode })
    }

    companion object {
        // Valores de EJEMPLO: reemplazar por los tiempos reales de Vibracion.kt.
        val DEFAULT_PATTERNS = listOf(
            VibrationPattern("urgent", "Urgente", listOf(0, 400, 120, 400, 120, 400)),
            VibrationPattern("attention", "Atención", listOf(0, 200, 160, 200)),
            VibrationPattern("soft", "Suave", listOf(0, 150)),
        )
        val DEFAULT_NAMES = mapOf(
            "sirena" to "Sirena", "claxon" to "Claxon", "alarma_humo" to "Alarma de humo",
            "timbre" to "Timbre", "llanto_bebe" to "Llanto de bebé", "vidrio_roto" to "Vidrio roto",
            "maquinaria" to "Maquinaria", "ladrido" to "Ladrido", "nombre_usuario" to "Tu nombre",
        )
    }
}
