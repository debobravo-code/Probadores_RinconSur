package com.example.probadores_rinconsur.repository.remote

import com.example.probadores_rinconsur.repository.data.ProbadorDao
import com.example.probadores_rinconsur.repository.data.RegistroDao
import com.example.probadores_rinconsur.repository.data.ReporteDao
import com.example.probadores_rinconsur.repository.models.EstadoProbador
import com.example.probadores_rinconsur.repository.models.RegistroOcupacion
import com.example.probadores_rinconsur.repository.models.ReportePrenda
import com.example.probadores_rinconsur.Retrofit.ReporteApiService
import com.example.probadores_rinconsur.Retrofit.RetrofitClient
import com.example.probadores_rinconsur.Retrofit.FotoApiService
import com.example.probadores_rinconsur.Retrofit.dto.ReportePrendaRequest
import com.example.probadores_rinconsur.RinconSurApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import retrofit2.Response
import java.io.File
import java.io.IOException

/**
 * Reportes de prenda olvidada: MySQL por Retrofit + copia local en Room.
 * MODO SIN CONEXIÓN: si el backend no responde, crear, editar y eliminar se hacen en Room
 * con las mismas reglas del backend (ReportePrendaController). La foto queda en el teléfono.
 */
class ReporteRepository(
    private val api: ReporteApiService = RetrofitClient.reporteApiService,
    private val dao: ReporteDao = RinconSurApp.database.reporteDao(),
    private val fotoApi: FotoApiService = RetrofitClient.fotoApiService,
    probadorDaoLocal: ProbadorDao? = null,
    registroDaoLocal: RegistroDao? = null
) {

    // Solo se usan sin conexión (se piden cuando hacen falta)
    private val probadorDao: ProbadorDao by lazy { probadorDaoLocal ?: SinConexion.db.probadorDao() }
    private val registroDao: RegistroDao by lazy { registroDaoLocal ?: SinConexion.db.registroDao() }

    val reportes: Flow<List<ReportePrenda>> = dao.getAll()

    suspend fun refrescar(): Boolean {
        return try {
            val respuesta = api.listarReportes()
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

    /** Pide el reporte al servidor; si no hay conexión usa la copia de Room. */
    suspend fun obtener(id: Int): ReportePrenda? {
        return try {
            val respuesta = api.obtenerReporte(id)
            if (respuesta.isSuccessful) respuesta.body() else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            dao.getById(id)
        }
    }

    /**
     * Sube la foto tomada con la cámara (archivo local) y devuelve la ruta del servidor.
     * Devuelve null si el archivo no existe o el servidor la rechaza.
     */
    suspend fun subirFoto(fotoLocal: String): String? {
        val archivo = File(fotoLocal.removePrefix("file://"))
        if (!archivo.exists()) return null

        val cuerpo = archivo.asRequestBody("image/jpeg".toMediaType())
        val parte = MultipartBody.Part.createFormData("archivo", archivo.name, cuerpo)

        return try {
            val respuesta = fotoApi.subirFoto(parte)
            if (respuesta.isSuccessful) respuesta.body()?.get("fotoUri") else null
        } catch (e: IOException) {
            // Sin conexión: la foto se queda en el teléfono y el reporte apunta al archivo local
            fotoLocal
        }
    }

    suspend fun crear(request: ReportePrendaRequest): Response<ReportePrenda> =
        try {
            api.crearReporte(request).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            crearLocal(request)
        }

    suspend fun actualizar(id: Int, request: ReportePrendaRequest): Response<ReportePrenda> =
        try {
            api.actualizarReporte(id, request).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            actualizarLocal(id, request)
        }

    suspend fun eliminar(id: Int): Response<Unit> =
        try {
            api.eliminarReporte(id).also { if (it.isSuccessful) refrescar() }
        } catch (e: IOException) {
            eliminarLocal(id)
        }

    // ---------------- Modo sin conexión (Room) ----------------

    /**
     * Si el probador seguía ocupado, se termina su uso (queda en el historial)
     * y pasa a PRENDA_OLVIDADA, igual que en el backend.
     */
    private suspend fun crearLocal(request: ReportePrendaRequest): Response<ReportePrenda> {
        val probador = probadorDao.getById(request.probadorId) ?: return SinConexion.error(400)

        if (probador.estado == EstadoProbador.OCUPADO && probador.inicioOcupacion != null) {
            registroDao.insertAll(
                listOf(
                    RegistroOcupacion(
                        sedeId = probador.sedeId,
                        numeroProbador = probador.numero,
                        inicioMillis = probador.inicioOcupacion,
                        finMillis = System.currentTimeMillis(),
                        prendaOlvidada = true,
                        cantidadPrendas = probador.cantidadPrendas,
                        observacion = "Prenda olvidada en el probador"
                    )
                )
            )
            probadorDao.insertAll(
                listOf(
                    probador.copy(
                        estado = EstadoProbador.PRENDA_OLVIDADA,
                        inicioOcupacion = null,
                        cantidadPrendas = 0
                    )
                )
            )
        }

        val reporte = ReportePrenda(
            id = SinConexion.siguienteId(dao.getAll().first().map { it.id }),
            probadorId = request.probadorId,
            descripcion = request.descripcion.trim(),
            fotoUri = request.fotoUri,
            fechaMillis = System.currentTimeMillis()
        )
        dao.insertAll(listOf(reporte))
        return Response.success(reporte)
    }

    private suspend fun actualizarLocal(id: Int, request: ReportePrendaRequest): Response<ReportePrenda> {
        val actual = dao.getById(id) ?: return SinConexion.error(404)
        if (probadorDao.getById(request.probadorId) == null) return SinConexion.error(400)

        val editado = actual.copy(
            probadorId = request.probadorId,
            descripcion = request.descripcion.trim(),
            fotoUri = request.fotoUri
        )
        dao.insertAll(listOf(editado))
        return Response.success(editado)
    }

    private suspend fun eliminarLocal(id: Int): Response<Unit> {
        val todos = dao.getAll().first()
        if (todos.none { it.id == id }) return SinConexion.error(404)

        dao.reemplazarTodo(todos.filter { it.id != id })
        return Response.success(Unit)
    }
}
