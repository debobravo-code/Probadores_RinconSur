package com.example.probadores_rinconsur.repository.remote

import com.example.probadores_rinconsur.repository.data.ProbadorDao
import com.example.probadores_rinconsur.repository.data.RegistroDao
import com.example.probadores_rinconsur.repository.models.EstadoProbador
import com.example.probadores_rinconsur.repository.models.Probador
import com.example.probadores_rinconsur.repository.models.RegistroOcupacion
import com.example.probadores_rinconsur.Retrofit.ProbadorApiService
import com.example.probadores_rinconsur.Retrofit.RetrofitClient
import com.example.probadores_rinconsur.Retrofit.dto.EstadoProbadorRequest
import com.example.probadores_rinconsur.Retrofit.dto.OcupacionRequest
import com.example.probadores_rinconsur.RinconSurApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response
import java.io.IOException

/**
 * Probadores: MySQL por Retrofit + copia local en Room (misma idea que SedeRepository).
 *
 * MODO SIN CONEXIÓN: si el backend no responde, crear, editar, eliminar, ocupar,
 * liberar y cambiar estado se hacen directamente en Room, con las mismas reglas del backend.
 */
class ProbadorRepository(
    private val api: ProbadorApiService = RetrofitClient.probadorApiService,
    private val dao: ProbadorDao = RinconSurApp.database.probadorDao(),
    registroDaoLocal: RegistroDao? = null
) {

    // Solo se usa sin conexión, para guardar el uso en el historial local
    private val registroDao: RegistroDao by lazy { registroDaoLocal ?: RinconSurApp.database.registroDao() }

    val probadores: Flow<List<Probador>> = dao.getAll()

    suspend fun refrescar(): Boolean {
        return try {
            val respuesta = api.listarProbadores()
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

    /** Pide el probador al servidor; si no hay conexión usa la copia de Room. */
    suspend fun obtener(id: Int): Probador? {
        return try {
            val respuesta = api.obtenerProbador(id)
            if (respuesta.isSuccessful) respuesta.body() else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            dao.getById(id)
        }
    }

    suspend fun crear(probador: Probador): Response<Probador> =
        try {
            api.crearProbador(probador).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            crearLocal(probador)
        }

    suspend fun actualizar(id: Int, probador: Probador): Response<Probador> =
        try {
            api.actualizarProbador(id, probador).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            actualizarLocal(id, probador)
        }

    suspend fun eliminar(id: Int): Response<Unit> =
        try {
            api.eliminarProbador(id).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            eliminarLocal(id)
        }

    suspend fun ocupar(id: Int, cantidadPrendas: Int): Response<Probador> =
        try {
            api.ocuparProbador(id, OcupacionRequest(cantidadPrendas)).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            ocuparLocal(id, cantidadPrendas)
        }

    suspend fun liberar(id: Int): Response<Probador> =
        try {
            api.liberarProbador(id).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            cambiarEstadoLocal(id, EstadoProbador.LIBRE, desdeLiberar = true)
        }

    suspend fun cambiarEstado(id: Int, estado: EstadoProbador): Response<Probador> =
        try {
            api.cambiarEstadoProbador(id, EstadoProbadorRequest(estado)).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            cambiarEstadoLocal(id, estado, desdeLiberar = false)
        }

    // ---------------- Modo sin conexión (Room) ----------------

    /** Error con el mismo código que usaría el backend (404 o 409). */
    private fun <T> respuestaError(codigo: Int): Response<T> = Response.error(codigo, "".toResponseBody(null))

    private suspend fun sedeExiste(sedeId: Int): Boolean =
        SinConexion.db.sedeDao().getById(sedeId) != null

    /** Crea un probador LIBRE. El número no se puede repetir en la misma sede. */
    private suspend fun crearLocal(probador: Probador): Response<Probador> {
        if (!sedeExiste(probador.sedeId)) return respuestaError(400)
        val todos = dao.getAll().first()
        if (todos.any { it.sedeId == probador.sedeId && it.numero == probador.numero }) {
            return respuestaError(409)
        }

        val nuevo = Probador(
            id = SinConexion.siguienteId(todos.map { it.id }),
            numero = probador.numero,
            sedeId = probador.sedeId
        )
        dao.insertAll(listOf(nuevo))
        return Response.success(nuevo)
    }

    /** Solo se editan probadores libres o fuera de servicio. */
    private suspend fun actualizarLocal(id: Int, datos: Probador): Response<Probador> {
        val actual = dao.getById(id) ?: return respuestaError(404)
        if (!sedeExiste(datos.sedeId)) return respuestaError(400)

        val todos = dao.getAll().first()
        if (todos.any { it.id != id && it.sedeId == datos.sedeId && it.numero == datos.numero }) {
            return respuestaError(409)
        }
        if (actual.estado != EstadoProbador.LIBRE && actual.estado != EstadoProbador.FUERA_DE_SERVICIO) {
            return respuestaError(409)
        }

        val editado = actual.copy(numero = datos.numero, sedeId = datos.sedeId)
        dao.insertAll(listOf(editado))
        return Response.success(editado)
    }

    /** Solo se elimina un probador libre y sin reportes. */
    private suspend fun eliminarLocal(id: Int): Response<Unit> {
        val actual = dao.getById(id) ?: return respuestaError(404)
        if (actual.estado != EstadoProbador.LIBRE) return respuestaError(409)
        if (SinConexion.db.reporteDao().getAll().first().any { it.probadorId == id }) {
            return respuestaError(409)
        }

        dao.reemplazarTodo(dao.getAll().first().filter { it.id != id })
        return Response.success(Unit)
    }

    /** Solo un probador LIBRE se puede ocupar. */
    private suspend fun ocuparLocal(id: Int, cantidadPrendas: Int): Response<Probador> {
        val probador = dao.getById(id) ?: return respuestaError(404)
        if (probador.estado != EstadoProbador.LIBRE) return respuestaError(409)

        val ocupado = probador.copy(
            estado = EstadoProbador.OCUPADO,
            inicioOcupacion = System.currentTimeMillis(),
            cantidadPrendas = cantidadPrendas
        )
        dao.insertAll(listOf(ocupado))
        return Response.success(ocupado)
    }

    /** Mismas reglas de cambio de estado que el backend (ProbadorController). */
    private suspend fun cambiarEstadoLocal(
        id: Int,
        nuevo: EstadoProbador,
        desdeLiberar: Boolean
    ): Response<Probador> {
        val probador = dao.getById(id) ?: return respuestaError(404)
        val actual = probador.estado

        val permitido = if (desdeLiberar) {
            actual == EstadoProbador.OCUPADO
        } else {
            when (actual) {
                EstadoProbador.LIBRE ->
                    nuevo == EstadoProbador.FUERA_DE_SERVICIO || nuevo == EstadoProbador.PRENDA_OLVIDADA
                EstadoProbador.OCUPADO -> nuevo == EstadoProbador.PRENDA_OLVIDADA
                EstadoProbador.PRENDA_OLVIDADA -> nuevo == EstadoProbador.LIBRE
                EstadoProbador.FUERA_DE_SERVICIO -> nuevo == EstadoProbador.LIBRE
            }
        }
        if (!permitido) return respuestaError(409)

        // Si terminó un uso, se guarda en el historial local
        if (actual == EstadoProbador.OCUPADO && probador.inicioOcupacion != null) {
            val prendaOlvidada = nuevo == EstadoProbador.PRENDA_OLVIDADA
            registroDao.insertAll(
                listOf(
                    RegistroOcupacion(
                        sedeId = probador.sedeId,
                        numeroProbador = probador.numero,
                        inicioMillis = probador.inicioOcupacion,
                        finMillis = System.currentTimeMillis(),
                        prendaOlvidada = prendaOlvidada,
                        cantidadPrendas = probador.cantidadPrendas,
                        observacion = if (prendaOlvidada) "Prenda olvidada en el probador" else ""
                    )
                )
            )
        }

        val actualizado = probador.copy(estado = nuevo, inicioOcupacion = null, cantidadPrendas = 0)
        dao.insertAll(listOf(actualizado))
        return Response.success(actualizado)
    }
}
