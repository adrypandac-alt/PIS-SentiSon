package com.sentison

// Archivo de integración para la app Android (no se compila en la prueba JVM).
import android.app.Application
import com.couchbase.lite.CouchbaseLite
import com.sentison.data.local.SentiSonDatabase
import com.sentison.data.repository.CatalogRepository
import com.sentison.data.repository.HistoryRepository
import com.sentison.data.repository.UserRepository

/**
 * Crea una sola instancia de la base y de los repositorios (contenedor de dependencias sencillo).
 * Registrar en AndroidManifest.xml: <application android:name=".SentiSonApp" ...>
 */
class SentiSonApp : Application() {
    lateinit var catalog: CatalogRepository
        private set
    lateinit var users: UserRepository
        private set
    lateinit var history: HistoryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        CouchbaseLite.init(this)
        val db = SentiSonDatabase()
        catalog = CatalogRepository(db)
        users = UserRepository(db)
        history = HistoryRepository(db)
        // Son pocos documentos; si el arranque se nota lento, mover a una corrutina en Dispatchers.IO.
        catalog.seed(assets.open("contexts.json").bufferedReader().use { it.readText() })
    }
}
