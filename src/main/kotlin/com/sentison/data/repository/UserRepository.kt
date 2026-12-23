package com.sentison.data.repository

import com.couchbase.lite.ConcurrencyControl
import com.couchbase.lite.Document
import com.couchbase.lite.MutableDictionary
import com.couchbase.lite.MutableDocument
import com.couchbase.lite.Parameters
import com.sentison.data.local.SentiSonDatabase
import com.sentison.data.model.SoundPreference
import com.sentison.data.model.User
import java.util.UUID

/** Cuentas y preferencias. Aquí viven las reglas que en Room imponía la base. */
class UserRepository(private val db: SentiSonDatabase) {

    /**
     * Crea la cuenta. Devuelve null si el correo ya existe.
     * El correo es la clave de un documento de reserva: dos documentos no pueden compartir clave,
     * y eso reemplaza al índice UNIQUE de Room (dentro de este dispositivo).
     */
    fun register(name: String, email: String, passwordHash: String, salt: String): User? {
        val normalized = normalize(email)
        val user = User("user::${UUID.randomUUID()}", name.trim(), normalized, passwordHash, salt)
        var created = false
        db.database.inBatch<Exception> {
            val reservation = MutableDocument("email::$normalized").setString("userId", user.id)
            if (db.emails.save(reservation, ConcurrencyControl.FAIL_ON_CONFLICT)) {
                db.users.save(toDocument(user))
                created = true
            }
        }
        return user.takeIf { created }
    }

    fun findByEmail(email: String): User? {
        val userId = db.emails.getDocument("email::${normalize(email)}")?.getString("userId") ?: return null
        return find(userId)
    }

    fun find(userId: String): User? = db.users.getDocument(userId)?.let(::toUser)

    /** El historial cuelga de userId, no del correo: cambiar el correo no pierde nada. */
    fun changeEmail(userId: String, newEmail: String): Boolean {
        val normalized = normalize(newEmail)
        var changed = false
        db.database.inBatch<Exception> {
            val user = find(userId) ?: return@inBatch
            if (user.email == normalized) { changed = true; return@inBatch }
            val reservation = MutableDocument("email::$normalized").setString("userId", userId)
            if (!db.emails.save(reservation, ConcurrencyControl.FAIL_ON_CONFLICT)) return@inBatch
            db.emails.getDocument("email::${user.email}")?.let { db.emails.delete(it) }
            db.users.save(toDocument(user.copy(email = normalized)))
            changed = true
        }
        return changed
    }

    fun savePreference(userId: String, soundCode: String, preference: SoundPreference) {
        db.database.inBatch<Exception> {
            require(db.users.getDocument(userId) != null) { "Usuario inexistente" }
            require(db.sounds.getDocument("sound::$soundCode") != null) { "Sonido desconocido: $soundCode" }
            preference.patternId?.let {
                require(db.patterns.getDocument("pattern::$it") != null) { "Patrón desconocido: $it" }
            }
            val id = preferencesId(userId)
            val document = db.preferences.getDocument(id)?.toMutable()
                ?: MutableDocument(id).setString("userId", userId)
            val sounds = document.getDictionary("sounds") ?: MutableDictionary().also { document.setDictionary("sounds", it) }
            val entry = MutableDictionary().setBoolean("enabled", preference.enabled)
            preference.patternId?.let { entry.setString("patternId", it) }
            sounds.setDictionary(soundCode, entry)
            db.preferences.save(document)
        }
    }

    /** Sin preferencia guardada, el sonido está activado. */
    fun preference(userId: String, soundCode: String): SoundPreference {
        val entry = db.preferences.getDocument(preferencesId(userId))
            ?.getDictionary("sounds")?.getDictionary(soundCode) ?: return SoundPreference()
        return SoundPreference(entry.getBoolean("enabled"), entry.getString("patternId"))
    }

    /** Sustituye al ON DELETE CASCADE: borra cuenta, correo, preferencias e historial juntos. */
    fun deleteAccount(userId: String) {
        db.database.inBatch<Exception> {
            val user = find(userId) ?: return@inBatch
            val query = db.database.createQuery(
                "SELECT meta().id AS id FROM personal.events WHERE userId = \$userId",
            )
            query.parameters = Parameters().setString("userId", userId)
            val eventIds = query.execute().use { rows -> rows.allResults().mapNotNull { it.getString("id") } }
            eventIds.forEach { db.events.purge(it) }
            db.preferences.getDocument(preferencesId(userId))?.let { db.preferences.purge(it) }
            db.emails.getDocument("email::${user.email}")?.let { db.emails.purge(it) }
            db.users.getDocument(userId)?.let { db.users.purge(it) }
        }
    }

    private fun normalize(email: String) = email.trim().lowercase()

    private fun preferencesId(userId: String) = "prefs::$userId"

    private fun toDocument(user: User) = MutableDocument(user.id)
        .setString("name", user.name)
        .setString("email", user.email)
        .setString("passwordHash", user.passwordHash)
        .setString("salt", user.salt)

    private fun toUser(document: Document) = User(
        document.id,
        document.getString("name").orEmpty(),
        document.getString("email").orEmpty(),
        document.getString("passwordHash").orEmpty(),
        document.getString("salt").orEmpty(),
    )
}
