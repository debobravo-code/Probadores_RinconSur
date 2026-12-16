package com.example.probadores_rinconsur.repository.remote

import com.example.probadores_rinconsur.repository.data.SedeDao
import com.example.probadores_rinconsur.repository.models.EstadoProbador
import com.example.probadores_rinconsur.repository.models.Probador
import com.example.probadores_rinconsur.repository.models.Sede
import com.example.probadores_rinconsur.Retrofit.SedeApiService
import com.example.probadores_rinconsur.Retrofit.RetrofitClient
import com.example.probadores_rinconsur.Retrofit.ProbadorApiService
import com.example.probadores_rinconsur.Retrofit.dto.SedeRequest
import com.example.probadores_rinconsur.RinconSurApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import retrofit2.Response
import java.io.IOException

/**
 * Sedes: MySQL (por Retrofit) es la fuente de verdad y Room es la copia local.
 * - La pantalla lee siempre desde Room (sedes).
 * - refrescar() baja la lista de MySQL y reemplaza la copia de Room.
 * - Cada cambio (crear, editar, eliminar) se guarda primero en MySQL y,
 *   si salió bien, se actualiza Room. Así no se duplican ni se pierden datos.
 * - MODO SIN CONEXIÓN: si el backend no responde, el cambio se hace en Room
 *   con las mismas reglas del backend (SedeController).
 */
class SedeRepository(
    private val api: SedeApiService = RetrofitClient.sedeApiService,
    private val dao: SedeDao = RinconSurApp.database.sedeDao(),
    private val probadorApi: ProbadorApiService = RetrofitClient.probadorApiService
) {

    val sedes: Flow<List<Sede>> = dao.getAll()

    /** Devuelve false si no se pudo hablar con el servidor (Room queda como estaba). */
    suspend fun refrescar(): Boolean {
        return try {
            val respuesta = api.listarSedes()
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

    suspend fun crear(request: SedeRequest): Response<Sede> =
        try {
            api.crearSede(request).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            crearLocal(request)
        }

    suspend fun actualizar(id: Int, request: SedeRequest): Response<Sede> =
        try {
            api.actualizarSede(id, request).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            actualizarLocal(id, request)
        }

    suspend fun eliminar(id: Int): Response<Unit> =
        try {
            api.eliminarSede(id).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            eliminarLocal(id)
        }

    /** Probadores de una sede (se consulta al servidor; sin conexión, a Room). */
    suspend fun probadoresDeSede(sedeId: Int): Response<List<Probador>> =
        try {
            probadorApi.listarProbadoresPorSede(sedeId)
        } catch (e: IOException) {
            Response.success(probadoresLocales(sedeId))
        }

    // ---------------- Modo sin conexión (Room) ----------------

    private val probadorDao get() = SinConexion.db.probadorDao()

    private suspend fun probadoresLocales(sedeId: Int): List<Probador> =
        probadorDao.getAll().first().filter { it.sedeId == sedeId }.sortedBy { it.numero }

    /** Crea los probadores nuevos de una sede, numerados desde numeroInicial. */
    private suspend fun crearProbadores(sedeId: Int, numeroInicial: Int, cantidad: Int) {
        if (cantidad <= 0) return
        val todos = probadorDao.getAll().first()
        var id = SinConexion.siguienteId(todos.map { it.id })
        val nuevos = (0 until cantidad).map { i ->
            Probador(id = id++, numero = numeroInicial + i, sedeId = sedeId)
        }
        probadorDao.insertAll(nuevos)
    }

    private suspend fun crearLocal(request: SedeRequest): Response<Sede> {
        val todas = dao.getAll().first()
        if (todas.any { it.nombre == request.nombre }) return SinConexion.error(409)

        val sede = Sede(
            id = SinConexion.siguienteId(todas.map { it.id }),
            nombre = request.nombre,
            tiempoAlerta = request.tiempoAlerta
        )
        dao.insertAll(listOf(sede))
        crearProbadores(sede.id, 1, request.cantidadProbadores)
        return Response.success(sede)
    }

    private suspend fun actualizarLocal(id: Int, request: SedeRequest): Response<Sede> {
        val todas = dao.getAll().first()
        val actual = todas.firstOrNull { it.id == id } ?: return SinConexion.error(404)
        if (todas.any { it.id != id && it.nombre == request.nombre }) return SinConexion.error(409)

        val probadores = probadoresLocales(id)
        if (request.cantidadProbadores < probadores.size) return SinConexion.error(409)

        val editada = actual.copy(nombre = request.nombre, tiempoAlerta = request.tiempoAlerta)
        dao.insertAll(listOf(editada))

        val ultimoNumero = probadores.maxOfOrNull { it.numero } ?: 0
        crearProbadores(id, ultimoNumero + 1, request.cantidadProbadores - probadores.size)
        return Response.success(editada)
    }

    private suspend fun eliminarLocal(id: Int): Response<Unit> {
        val todas = dao.getAll().first()
        if (todas.none { it.id == id }) return SinConexion.error(404)

        // Misma regla del backend: no se elimina con historial, probadores en uso o reportes
        val db = SinConexion.db
        if (db.registroDao().getAll().first().any { it.sedeId == id }) return SinConexion.error(409)

        val probadores = probadoresLocales(id)
        if (probadores.any { it.estado != EstadoProbador.LIBRE }) return SinConexion.error(409)

        val idsProbadores = probadores.map { it.id }.toSet()
        if (db.reporteDao().getAll().first().any { it.probadorId in idsProbadores }) {
            return SinConexion.error(409)
        }

        probadorDao.reemplazarTodo(probadorDao.getAll().first().filter { it.sedeId != id })
        dao.reemplazarTodo(todas.filter { it.id != id })
        return Response.success(Unit)
    }
}
