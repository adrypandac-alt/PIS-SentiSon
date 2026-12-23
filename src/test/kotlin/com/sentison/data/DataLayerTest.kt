package com.sentison.data

import com.couchbase.lite.CouchbaseLite
import com.sentison.data.local.SentiSonDatabase
import com.sentison.data.migration.*
import com.sentison.data.model.*
import com.sentison.data.repository.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import kotlin.test.*

class DataLayerTest {
    private lateinit var db: SentiSonDatabase
    private lateinit var catalog: CatalogRepository
    private lateinit var users: UserRepository
    private lateinit var history: HistoryRepository

    private val json = javaClass.getResource("/contexts.json")!!.readText()

    @BeforeTest fun open() {
        CouchbaseLite.init()
        db = SentiSonDatabase(directory = Files.createTempDirectory("cbl").toString())
        catalog = CatalogRepository(db).also { it.seed(json) }
        users = UserRepository(db)
        history = HistoryRepository(db)
    }

    @AfterTest fun close() = db.close()

    private fun event(user: String, sound: String, at: Long) =
        SoundEvent(user, sound, catalog.soundName(sound)!!, "hogar", 0.9, 3, 70.0, at)

    @Test fun `el catalogo sale de contexts json y no se duplica`() {
        catalog.seed(json)
        assertEquals(9L, db.sounds.count)
        assertEquals(4L, db.contexts.count)
        assertEquals(6, catalog.rules("hogar").size)
        assertEquals("ladrido", catalog.rules("hogar").last().soundCode)
        assertEquals(listOf<Long>(0, 150), catalog.pattern("soft")!!.timingsMs)
    }

    @Test fun `el correo es unico y cambiarlo conserva el historial`() {
        val ana = assertNotNull(users.register("Ana", "Ana@Mail.com", "h", "s"))
        assertNull(users.register("Otra", "ana@mail.com", "h", "s"))
        history.add(event(ana.id, "timbre", 1))
        assertTrue(users.changeEmail(ana.id, "nueva@mail.com"))
        assertNull(users.findByEmail("ana@mail.com"))
        assertEquals(ana.id, users.findByEmail("nueva@mail.com")?.id)
        assertEquals(1, history.latest(ana.id).size)
    }

    @Test fun `preferencias validan referencias`() {
        val ana = users.register("Ana", "a@m.com", "h", "s")!!
        users.savePreference(ana.id, "timbre", SoundPreference(false, "soft"))
        assertEquals(SoundPreference(false, "soft"), users.preference(ana.id, "timbre"))
        assertEquals(SoundPreference(), users.preference(ana.id, "sirena"))
        assertFailsWith<Exception> { users.savePreference(ana.id, "no_existe", SoundPreference()) }
        assertFailsWith<Exception> { users.savePreference(ana.id, "timbre", SoundPreference(true, "x")) }
    }

    @Test fun `historial ordenado, resumido, observado y borrado en cascada`() = runBlocking {
        val ana = users.register("Ana", "a@m.com", "h", "s")!!
        val luis = users.register("Luis", "l@m.com", "h", "s")!!
        history.add(event(ana.id, "timbre", 1))
        history.add(event(ana.id, "sirena", 3))
        history.add(event(ana.id, "timbre", 2))
        history.add(event(luis.id, "sirena", 4))
        assertEquals(listOf<Long>(3, 2, 1), history.latest(ana.id).map { it.occurredAt })
        assertEquals(listOf(SoundCount("timbre", 2), SoundCount("sirena", 1)), history.countBySound(ana.id, 0))
        assertEquals(3, withTimeout(10_000) { history.observeLatest(ana.id).first() }.size)
        users.deleteAccount(ana.id)
        assertEquals(1L, db.events.count)
        assertNotNull(users.register("Ana", "a@m.com", "h", "s"))
        Unit
    }

    @Test fun `la migracion desde Room corre una sola vez`() {
        val source = object : LegacySource {
            override fun users() = listOf(LegacyUser(1, "Ana", "A@m.com", "h", "s"))
            override fun preferences() = listOf(LegacyPreference(1, "timbre", false, null))
            override fun events() = listOf(LegacyEvent(7, 1, "sirena", "Sirena", "urbano", 0.8, 3, 80.0, 5))
        }
        val migration = RoomMigration(db)
        assertTrue(migration.run(source))
        assertFalse(migration.run(source))
        assertEquals("user::room-1", users.findByEmail("a@m.com")?.id)
        assertEquals(1, history.latest("user::room-1").size)
        assertFalse(users.preference("user::room-1", "timbre").enabled)
    }
}
