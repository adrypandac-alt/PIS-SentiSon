package com.sentison.data.migration

import com.couchbase.lite.ConcurrencyControl
import com.couchbase.lite.MutableDocument
import com.sentison.data.local.SentiSonDatabase
import com.sentison.data.model.SoundEvent
import com.sentison.data.model.SoundPreference
import com.sentison.data.repository.HistoryRepository
import com.sentison.data.repository.UserRepository

// Filas tal como salen de Room, ya con los códigos resueltos (un JOIN en el DAO de origen).
data class LegacyUser(val id: Long, val name: String, val email: String, val passwordHash: String, val salt: String)
data class LegacyPreference(val userId: Long, val soundCode: String, val enabled: Boolean, val patternId: String?)
data class LegacyEvent(
    val id: Long, val userId: Long, val soundCode: String, val soundName: String, val contextCode: String,
    val confidence: Double, val priority: Int, val levelDb: Double, val occurredAt: Long,
)

/** La implementa la app con sus DAO de Room; así este paquete no depende de Room. */
interface LegacySource {
    fun users(): List<LegacyUser>
    fun preferences(): List<LegacyPreference>
    fun events(): List<LegacyEvent>
}

/**
 * Copia Room -> Couchbase Lite una sola vez. No borra nada de Room.
 * Las claves salen del id antiguo, así que repetirla tras un fallo no duplica datos.
 * El catálogo debe estar cargado antes (CatalogRepository.seed).
 */
class RoomMigration(private val db: SentiSonDatabase) {

    private val users = UserRepository(db)
    private val history = HistoryRepository(db)

    fun run(source: LegacySource): Boolean {
        if (db.users.getDocument(MARKER) != null) return false
        db.database.inBatch<Exception> {
            for (row in source.users()) {
                val userId = userId(row.id)
                val email = row.email.trim().lowercase()
                val reservation = MutableDocument("email::$email").setString("userId", userId)
                val reserved = db.emails.save(reservation, ConcurrencyControl.FAIL_ON_CONFLICT)
                check(reserved || db.emails.getDocument("email::$email")?.getString("userId") == userId) {
                    "Correo repetido en Room: revisar antes de migrar"
                }
                db.users.save(
                    MutableDocument(userId).setString("name", row.name).setString("email", email)
                        .setString("passwordHash", row.passwordHash).setString("salt", row.salt),
                )
            }
            for (row in source.preferences()) {
                users.savePreference(userId(row.userId), row.soundCode, SoundPreference(row.enabled, row.patternId))
            }
            for (row in source.events()) {
                history.add(
                    SoundEvent(
                        userId(row.userId), row.soundCode, row.soundName, row.contextCode,
                        row.confidence, row.priority, row.levelDb, row.occurredAt,
                    ),
                    id = "event::room-${row.id}",
                )
            }
            db.users.save(MutableDocument(MARKER).setLong("doneAt", System.currentTimeMillis()))
        }
        return true
    }

    private fun userId(roomId: Long) = "user::room-$roomId"

    private companion object { const val MARKER = "meta::room-migration" }
}
