package com.example.probadores_rinconsur.repository

import com.example.probadores_rinconsur.Retrofit.FotoApiService
import com.example.probadores_rinconsur.Retrofit.ReporteApiService
import com.example.probadores_rinconsur.Retrofit.dto.ReportePrendaRequest
import com.example.probadores_rinconsur.repository.data.ProbadorDao
import com.example.probadores_rinconsur.repository.data.ReporteDao
import com.example.probadores_rinconsur.repository.models.Probador
import com.example.probadores_rinconsur.repository.models.ReportePrenda
import com.example.probadores_rinconsur.repository.remote.ReporteRepository
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import retrofit2.Response
import java.io.File
import java.io.IOException

/** Reportes: subida de fotos y sincronización con Room. */
class ReporteRepositoryTest : StringSpec({

    fun daoSimulado() = mockk<ReporteDao>().also {
        every { it.getAll() } returns flowOf(emptyList())
        coEvery { it.reemplazarTodo(any()) } returns Unit
    }

    "una foto que no existe en el teléfono no se envía al servidor" {
        val fotoApi = mockk<FotoApiService>()
        val repo = ReporteRepository(mockk(), daoSimulado(), fotoApi)

        val ruta = repo.subirFoto("file:///no/existe/foto.jpg")

        ruta shouldBe null
        coVerify(exactly = 0) { fotoApi.subirFoto(any()) }
    }

    "una foto existente se sube y devuelve la ruta del servidor" {
        val fotoApi = mockk<FotoApiService>()
        coEvery { fotoApi.subirFoto(any()) } returns
            Response.success(mapOf("fotoUri" to "/api/fotos/abc.jpg"))
        val repo = ReporteRepository(mockk(), daoSimulado(), fotoApi)

        // Archivo temporal que simula la foto tomada con la cámara
        val foto = File.createTempFile("prenda", ".jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        val ruta = repo.subirFoto("file://" + foto.absolutePath)

        ruta shouldBe "/api/fotos/abc.jpg"
        foto.delete()
    }

    "al eliminar un reporte se actualiza la copia de Room" {
        val api = mockk<ReporteApiService>()
        val dao = daoSimulado()
        val restante = ReportePrenda(id = 2, probadorId = 1, descripcion = "Gorro", fechaMillis = 1L)
        coEvery { api.eliminarReporte(1) } returns Response.success(Unit)
        coEvery { api.listarReportes() } returns Response.success(listOf(restante))

        ReporteRepository(api, dao, mockk()).eliminar(1)

        coVerify(exactly = 1) { dao.reemplazarTodo(listOf(restante)) }
    }

    "sin conexión, el reporte se guarda solo en Room" {
        val api = mockk<ReporteApiService>()
        val dao = daoSimulado()
        val probadorDao = mockk<ProbadorDao>()
        coEvery { api.crearReporte(any()) } throws IOException("sin red")
        coEvery { dao.insertAll(any()) } returns Unit
        coEvery { probadorDao.getById(2) } returns Probador(id = 2, numero = 1, sedeId = 2)

        val respuesta = ReporteRepository(api, dao, mockk(), probadorDao, mockk())
            .crear(ReportePrendaRequest(2, "  Bufanda roja  ", null))

        respuesta.isSuccessful shouldBe true
        respuesta.body()?.descripcion shouldBe "Bufanda roja"
        coVerify(exactly = 1) { dao.insertAll(any()) }
    }

    "sin conexión, eliminar un reporte lo quita de Room" {
        val api = mockk<ReporteApiService>()
        val dao = mockk<ReporteDao>()
        val r1 = ReportePrenda(id = 1, probadorId = 2, descripcion = "Gorro", fechaMillis = 1L)
        val r2 = ReportePrenda(id = 2, probadorId = 2, descripcion = "Polera", fechaMillis = 2L)
        every { dao.getAll() } returns flowOf(listOf(r1, r2))
        coEvery { dao.reemplazarTodo(any()) } returns Unit
        coEvery { api.eliminarReporte(1) } throws IOException("sin red")

        val respuesta = ReporteRepository(api, dao, mockk()).eliminar(1)

        respuesta.isSuccessful shouldBe true
        coVerify(exactly = 1) { dao.reemplazarTodo(listOf(r2)) }
    }

    "sin conexión, eliminar un reporte que no existe responde 404" {
        val api = mockk<ReporteApiService>()
        val dao = daoSimulado()
        coEvery { api.eliminarReporte(9) } throws IOException("sin red")

        ReporteRepository(api, dao, mockk()).eliminar(9).code() shouldBe 404
    }
})
