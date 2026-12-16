package com.example.probadores_rinconsur.repository.remote

import com.example.probadores_rinconsur.repository.data.RegistroDao
import com.example.probadores_rinconsur.repository.models.RegistroOcupacion
import com.example.probadores_rinconsur.Retrofit.RegistroApiService
import com.example.probadores_rinconsur.Retrofit.RetrofitClient
import com.example.probadores_rinconsur.Retrofit.dto.RegistroEdicionRequest
import com.example.probadores_rinconsur.RinconSurApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import retrofit2.Response
import java.io.IOException

/**
 * Historial de ocupación. Los registros los crea el servidor al finalizar un uso;
 * la app solo los lee y puede editar cantidad de prendas, prenda olvidada y observación.
 * MODO SIN CONEXIÓN: la edición se hace en Room. Los registros no se eliminan (regla de negocio).
 */
class RegistroRepository(
    private val api: RegistroApiService = RetrofitClient.registroApiService,
    private val dao: RegistroDao = RinconSurApp.database.registroDao()
) {

    val registros: Flow<List<RegistroOcupacion>> = dao.getAll()

    suspend fun refrescar(): Boolean {
        return try {
            val respuesta = api.listarRegistros()
            if (respuesta.isSuccessful) {
                dao.reemplazarTodo(respuesta.body().orEmpty())
                true
            } else {
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    suspend fun actualizar(id: Int, request: RegistroEdicionRequest): Response<RegistroOcupacion> =
        try {
            api.actualizarRegistro(id, request).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            actualizarLocal(id, request)
        }

    /** Sin conexión: solo cambia prendas, prenda olvidada y observación (igual que el backend). */
    private suspend fun actualizarLocal(id: Int, request: RegistroEdicionRequest): Response<RegistroOcupacion> {
        val actual = dao.getById(id) ?: return SinConexion.error(404)
        if (request.cantidadPrendas !in 0..4) return SinConexion.error(400)

        val editado = actual.copy(
            cantidadPrendas = request.cantidadPrendas,
            prendaOlvidada = request.prendaOlvidada,
            observacion = request.observacion.trim()
        )
        dao.insertAll(listOf(editado))
        return Response.success(editado)
    }
}
