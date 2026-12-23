package com.sentison.data.repository

import com.couchbase.lite.MutableDocument
import com.couchbase.lite.Parameters
import com.couchbase.lite.Query
import com.couchbase.lite.Result
import com.sentison.data.local.SentiSonDatabase
import com.sentison.data.model.SoundCount
import com.sentison.data.model.SoundEvent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.UUID

/** Historial de avisos: el equivalente a los DAO de eventos_sonoros. */
class HistoryRepository(private val db: SentiSonDatabase) {

    fun add(event: SoundEvent, id: String = "event::${UUID.randomUUID()}") {
        db.events.save(
            MutableDocument(id)
                .setString("userId", event.userId)
                .setString("soundCode", event.soundCode)
                .setString("soundName", event.soundName)
                .setString("contextCode", event.contextCode)
                .setDouble("confidence", event.confidence)
                .setInt("priority", event.priority)
                .setDouble("levelDb", event.levelDb)
                .setLong("occurredAt", event.occurredAt),
        )
    }

    fun latest(userId: String, limit: Int = 50): List<SoundEvent> =
        latestQuery(userId, limit).execute().use { rows -> rows.allResults().map(::toEvent) }

    /** Flow que emite la lista cada vez que cambia: lo mismo que un Flow de Room para Compose. */
    fun observeLatest(userId: String, limit: Int = 50): Flow<List<SoundEvent>> = callbackFlow {
        val query = latestQuery(userId, limit)
        val token = query.addChangeListener { change ->
            val error = change.error
            if (error != null) close(error)
            else change.results?.let { rows -> trySend(rows.allResults().map(::toEvent)) }
        }
        awaitClose { token.remove() }
    }

    fun countBySound(userId: String, since: Long): List<SoundCount> {
        val query = db.database.createQuery(
            "SELECT soundCode, COUNT(*) AS total FROM personal.events " +
                "WHERE userId = \$userId AND occurredAt >= \$since " +
                "GROUP BY soundCode ORDER BY COUNT(*) DESC, soundCode",
        )
        query.parameters = Parameters().setString("userId", userId).setLong("since", since)
        return query.execute().use { rows ->
            rows.allResults().map { SoundCount(it.getString("soundCode").orEmpty(), it.getInt("total")) }
        }
    }

    private fun latestQuery(userId: String, limit: Int): Query {
        // limit es un Int propio de la app; userId viaja como parámetro, nunca concatenado.
        val query = db.database.createQuery(
            "SELECT userId, soundCode, soundName, contextCode, confidence, priority, levelDb, occurredAt " +
                "FROM personal.events WHERE userId = \$userId ORDER BY occurredAt DESC LIMIT $limit",
        )
        query.parameters = Parameters().setString("userId", userId)
        return query
    }

    private fun toEvent(row: Result) = SoundEvent(
        row.getString("userId").orEmpty(),
        row.getString("soundCode").orEmpty(),
        row.getString("soundName").orEmpty(),
        row.getString("contextCode").orEmpty(),
        row.getDouble("confidence"),
        row.getInt("priority"),
        row.getDouble("levelDb"),
        row.getLong("occurredAt"),
    )
}
