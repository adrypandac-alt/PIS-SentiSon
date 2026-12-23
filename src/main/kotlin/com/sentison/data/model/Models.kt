package com.sentison.data.model

/** Cuenta local. La contraseña nunca se guarda: solo su hash PBKDF2 y la sal. */
data class User(val id: String, val name: String, val email: String, val passwordHash: String, val salt: String)

/** Regla de un sonido dentro de un contexto (antes: fila de reglas_contexto). */
data class ContextRule(val soundCode: String, val priority: Int, val threshold: Double, val minLevelDb: Double? = null)

/** Patrón de vibración: tiempos en milisegundos, listos para VibrationEffect.createWaveform. */
data class VibrationPattern(val id: String, val name: String, val timingsMs: List<Long>)

/** Elección del usuario para un sonido. */
data class SoundPreference(val enabled: Boolean = true, val patternId: String? = null)

/** Entrada del historial (antes: eventos_sonoros). */
data class SoundEvent(
    val userId: String,
    val soundCode: String,
    val soundName: String,   // copia a propósito: el historial muestra lo que se avisó en ese momento
    val contextCode: String,
    val confidence: Double,
    val priority: Int,
    val levelDb: Double,
    val occurredAt: Long,    // milisegundos desde 1970 (UTC): ordena y compara como número
)

/** Fila del resumen por sonido. */
data class SoundCount(val soundCode: String, val total: Int)
