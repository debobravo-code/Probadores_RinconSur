package com.example.probadores_rinconsur.repository.remote

import com.example.probadores_rinconsur.repository.data.UserDao
import com.example.probadores_rinconsur.repository.data.UsuarioSedeDao
import com.example.probadores_rinconsur.repository.models.Sede
import com.example.probadores_rinconsur.repository.models.User
import com.example.probadores_rinconsur.Retrofit.UserApiService
import com.example.probadores_rinconsur.Retrofit.RetrofitClient
import com.example.probadores_rinconsur.Retrofit.AuthApiService
import com.example.probadores_rinconsur.Retrofit.dto.LoginRequest
import com.example.probadores_rinconsur.Retrofit.dto.UserResponse
import com.example.probadores_rinconsur.RinconSurApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import retrofit2.Response
import java.io.IOException

/** El servidor nunca devuelve la contraseña, por eso queda vacía. */
private fun UserResponse.aUser() = User(
    id = id,
    name = name,
    email = email,
    password = "",
    tipoUsuarioId = tipoUsuarioId
)

/**
 * Usuarios y sus sedes asignadas: MySQL por Retrofit + copia local en Room.
 * Con conexión, el login se valida en el servidor (la clave está encriptada con BCrypt).
 * MODO SIN CONEXIÓN: si el backend no responde, el cambio se hace en Room con las
 * mismas reglas del backend (UserController). Los usuarios creados sin conexión
 * guardan su clave en Room para poder iniciar sesión sin servidor.
 */
class UserRepository(
    private val api: UserApiService = RetrofitClient.userApiService,
    private val dao: UserDao = RinconSurApp.database.userDao(),
    private val usuarioSedeDao: UsuarioSedeDao = RinconSurApp.database.usuarioSedeDao(),
    private val authApi: AuthApiService = RetrofitClient.authApiService
) {

    val users: Flow<List<User>> = dao.getAll()

    suspend fun login(request: LoginRequest): Response<UserResponse> = authApi.login(request)

    suspend fun refrescar(): Boolean {
        return try {
            val respuesta = api.listarUsuarios()
            if (respuesta.isSuccessful) {
                dao.reemplazarTodo(respuesta.body().orEmpty().map { it.aUser() })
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

    /** Pide el usuario al servidor; si no hay conexión usa la copia de Room. */
    suspend fun obtener(id: Int): User? {
        return try {
            val respuesta = api.obtenerUsuario(id)
            if (respuesta.isSuccessful) respuesta.body()?.aUser() else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            dao.getById(id)
        }
    }

    suspend fun crear(user: User): Response<UserResponse> =
        try {
            api.crearUsuario(user).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            crearLocal(user)
        }

    suspend fun actualizar(id: Int, user: User): Response<UserResponse> =
        try {
            api.actualizarUsuario(id, user).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            actualizarLocal(id, user)
        }

    suspend fun eliminar(id: Int): Response<Unit> =
        try {
            api.eliminarUsuario(id).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            eliminarLocal(id)
        }

    /** Sin conexión: busca en Room un usuario creado sin conexión con ese email y clave. */
    suspend fun loginLocal(email: String, password: String): User? {
        val correo = email.trim().lowercase()
        return dao.getAll().first().firstOrNull {
            it.email.lowercase() == correo && it.password.isNotEmpty() && it.password == password
        }?.copy(password = "")
    }

    // ---------------- Sedes asignadas a un usuario ----------------

    /** Sedes asignadas al usuario, leídas desde Room. */
    fun sedesDeUsuario(usuarioId: Int): Flow<List<Sede>> =
        usuarioSedeDao.getSedesPorUsuario(usuarioId)

    /** Baja las sedes asignadas desde MySQL y actualiza Room. false si no hay conexión. */
    suspend fun refrescarSedesDeUsuario(usuarioId: Int): Boolean {
        return try {
            val respuesta = api.listarSedesDeUsuario(usuarioId)
            if (respuesta.isSuccessful) {
                usuarioSedeDao.reemplazarSedes(usuarioId, respuesta.body().orEmpty().map { it.id })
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

    /** Guarda las sedes del usuario en MySQL y, si salió bien, también en Room. */
    suspend fun asignarSedes(usuarioId: Int, sedesIds: List<Int>): Response<List<Sede>> =
        try {
            api.asignarSedes(usuarioId, sedesIds).also {
                if (it.isSuccessful) usuarioSedeDao.reemplazarSedes(usuarioId, sedesIds)
            }
        } catch (e: IOException) {
            asignarSedesLocal(usuarioId, sedesIds)
        }

    // ---------------- Modo sin conexión (Room) ----------------

    private fun User.aResponse() = UserResponse(id, name, email, tipoUsuarioId)

    private suspend fun tipoExiste(tipoId: Int): Boolean =
        SinConexion.db.tipoUsuarioDao().getById(tipoId) != null

    private suspend fun crearLocal(user: User): Response<UserResponse> {
        if (user.password.isBlank()) return SinConexion.error(400)
        val todos = dao.getAll().first()
        if (todos.any { it.email.equals(user.email, ignoreCase = true) }) return SinConexion.error(409)
        if (!tipoExiste(user.tipoUsuarioId)) return SinConexion.error(400)

        val nuevo = user.copy(id = SinConexion.siguienteId(todos.map { it.id }))
        dao.insertAll(listOf(nuevo))
        return Response.success(nuevo.aResponse())
    }

    private suspend fun actualizarLocal(id: Int, user: User): Response<UserResponse> {
        val todos = dao.getAll().first()
        val actual = todos.firstOrNull { it.id == id } ?: return SinConexion.error(404)
        if (todos.any { it.id != id && it.email.equals(user.email, ignoreCase = true) }) {
            return SinConexion.error(409)
        }
        if (!tipoExiste(user.tipoUsuarioId)) return SinConexion.error(400)

        // Una clave vacía significa "no cambiarla"
        val editado = actual.copy(
            name = user.name,
            email = user.email,
            tipoUsuarioId = user.tipoUsuarioId,
            password = if (user.password.isBlank()) actual.password else user.password
        )
        dao.insertAll(listOf(editado))
        return Response.success(editado.aResponse())
    }

    private suspend fun eliminarLocal(id: Int): Response<Unit> {
        val todos = dao.getAll().first()
        if (todos.none { it.id == id }) return SinConexion.error(404)

        usuarioSedeDao.deletePorUsuario(id)
        dao.reemplazarTodo(todos.filter { it.id != id })
        return Response.success(Unit)
    }

    private suspend fun asignarSedesLocal(usuarioId: Int, sedesIds: List<Int>): Response<List<Sede>> {
        if (dao.getById(usuarioId) == null) return SinConexion.error(404)

        val ids = sedesIds.distinct()
        val sedes = SinConexion.db.sedeDao().getAll().first().filter { it.id in ids }
        if (sedes.size != ids.size) return SinConexion.error(400)

        usuarioSedeDao.reemplazarSedes(usuarioId, ids)
        return Response.success(sedes)
    }
}
