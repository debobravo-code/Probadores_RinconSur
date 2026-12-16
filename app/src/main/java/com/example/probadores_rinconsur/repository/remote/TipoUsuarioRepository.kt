package com.example.probadores_rinconsur.repository.remote

import com.example.probadores_rinconsur.repository.data.TipoUsuarioDao
import com.example.probadores_rinconsur.repository.models.TipoUsuario
import com.example.probadores_rinconsur.Retrofit.TipoUsuarioApiService
import com.example.probadores_rinconsur.Retrofit.RetrofitClient
import com.example.probadores_rinconsur.RinconSurApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import retrofit2.Response
import java.io.IOException

/**
 * Tipos de usuario: MySQL por Retrofit + copia local en Room (misma idea que SedeRepository).
 * MODO SIN CONEXIÓN: si el backend no responde, el cambio se hace en Room
 * con las mismas reglas del backend (TipoUsuarioController).
 */
class TipoUsuarioRepository(
    private val api: TipoUsuarioApiService = RetrofitClient.tipoUsuarioApiService,
    private val dao: TipoUsuarioDao = RinconSurApp.database.tipoUsuarioDao()
) {

    val tipos: Flow<List<TipoUsuario>> = dao.getAll()

    suspend fun refrescar(): Boolean {
        return try {
            val respuesta = api.listarTiposUsuario()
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

    suspend fun crear(tipo: TipoUsuario): Response<TipoUsuario> =
        try {
            api.crearTipoUsuario(tipo).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            crearLocal(tipo)
        }

    suspend fun actualizar(id: Int, tipo: TipoUsuario): Response<TipoUsuario> =
        try {
            api.actualizarTipoUsuario(id, tipo).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            actualizarLocal(id, tipo)
        }

    suspend fun eliminar(id: Int): Response<Unit> =
        try {
            api.eliminarTipoUsuario(id).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            eliminarLocal(id)
        }

    // ---------------- Modo sin conexión (Room) ----------------

    private suspend fun crearLocal(tipo: TipoUsuario): Response<TipoUsuario> {
        val todos = dao.getAll().first()
        if (todos.any { it.tipoUsuario == tipo.tipoUsuario }) return SinConexion.error(409)

        val nuevo = TipoUsuario(id = SinConexion.siguienteId(todos.map { it.id }), tipoUsuario = tipo.tipoUsuario)
        dao.insertAll(listOf(nuevo))
        return Response.success(nuevo)
    }

    private suspend fun actualizarLocal(id: Int, tipo: TipoUsuario): Response<TipoUsuario> {
        val todos = dao.getAll().first()
        val actual = todos.firstOrNull { it.id == id } ?: return SinConexion.error(404)
        if (id == TipoUsuario.ID_ADMINISTRADOR) return SinConexion.error(403)
        if (todos.any { it.id != id && it.tipoUsuario == tipo.tipoUsuario }) return SinConexion.error(409)

        val editado = actual.copy(tipoUsuario = tipo.tipoUsuario)
        dao.insertAll(listOf(editado))
        return Response.success(editado)
    }

    private suspend fun eliminarLocal(id: Int): Response<Unit> {
        val todos = dao.getAll().first()
        if (todos.none { it.id == id }) return SinConexion.error(404)
        if (id == TipoUsuario.ID_ADMINISTRADOR) return SinConexion.error(403)

        // No se elimina si algún usuario tiene ese tipo
        if (SinConexion.db.userDao().getAll().first().any { it.tipoUsuarioId == id }) {
            return SinConexion.error(409)
        }

        dao.reemplazarTodo(todos.filter { it.id != id })
        return Response.success(Unit)
    }
}
