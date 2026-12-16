package com.example.probadores_rinconsur.repository.remote

import com.example.probadores_rinconsur.RinconSurApp
import com.example.probadores_rinconsur.repository.data.AppDatabase
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/**
 * Ayudas para el MODO SIN CONEXIÓN.
 * Cuando el backend no responde, los repositorios hacen la operación en Room
 * con las mismas reglas del backend y devuelven los mismos códigos (400, 403, 404, 409).
 */
internal object SinConexion {

    // Base local (se pide solo cuando se usa, así las pruebas no la necesitan)
    val db: AppDatabase get() = RinconSurApp.database

    /** Respuesta de error con el mismo código que usaría el backend. */
    fun <T> error(codigo: Int): Response<T> = Response.error(codigo, "".toResponseBody(null))

    /** Siguiente id libre (los ids nuevos no chocan con los que ya están en Room). */
    fun siguienteId(ids: List<Int>): Int = (ids.maxOrNull() ?: 0) + 1
}
