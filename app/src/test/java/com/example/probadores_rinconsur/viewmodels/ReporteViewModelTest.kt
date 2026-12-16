package com.example.probadores_rinconsur.viewmodels

import com.example.probadores_rinconsur.Retrofit.dto.ReportePrendaRequest
import com.example.probadores_rinconsur.repository.models.ReportePrenda
import com.example.probadores_rinconsur.repository.remote.ProbadorRepository
import com.example.probadores_rinconsur.repository.remote.ReporteRepository
import com.example.probadores_rinconsur.repository.remote.SedeRepository
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/** Reportes de prenda olvidada: foto, creación y eliminación. */
class ReporteViewModelTest : StringSpec({

    beforeSpec { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterSpec { Dispatchers.resetMain() }

    val reporte = ReportePrenda(
        id = 7, probadorId = 1, descripcion = "Polera azul",
        fotoUri = "/api/fotos/a.jpg", fechaMillis = 1_000L
    )

    // Crea los tres repositorios simulados y el ViewModel
    class Simulados {
        val reporteRepo = mockk<ReporteRepository>()
        val probadorRepo = mockk<ProbadorRepository>()
        val sedeRepo = mockk<SedeRepository>()

        init {
            every { reporteRepo.reportes } returns flowOf(emptyList())
            every { probadorRepo.probadores } returns flowOf(emptyList())
            every { sedeRepo.sedes } returns flowOf(emptyList())
            coEvery { reporteRepo.refrescar() } returns true
            coEvery { probadorRepo.refrescar() } returns true
            coEvery { sedeRepo.refrescar() } returns true
        }

        fun viewModel() = ReporteViewModel(reporteRepo, probadorRepo, sedeRepo)
    }

    "si la foto no se puede subir, el reporte no se guarda" {
        val s = Simulados()
        coEvery { s.reporteRepo.subirFoto("file:///foto.jpg") } returns null
        val viewModel = s.viewModel()

        viewModel.saveReporte(0, 1, "Polera", "file:///foto.jpg")

        viewModel.message.value shouldBe "No se pudo subir la fotografía"
        coVerify(exactly = 0) { s.reporteRepo.crear(any()) }
    }

    "una foto que ya está en el servidor no se vuelve a subir" {
        val s = Simulados()
        val request = ReportePrendaRequest(1, "Polera azul", "/api/fotos/a.jpg")
        coEvery { s.reporteRepo.crear(request) } returns Response.success(reporte)
        val viewModel = s.viewModel()

        viewModel.saveReporte(0, 1, "Polera azul", "/api/fotos/a.jpg")

        viewModel.message.value shouldBe null
        coVerify(exactly = 0) { s.reporteRepo.subirFoto(any()) }
        coVerify(exactly = 1) { s.reporteRepo.crear(request) }
        // Se refrescan los probadores porque el servidor pudo cambiar su estado
        coVerify(exactly = 2) { s.probadorRepo.refrescar() }
    }

    "eliminar un reporte que no existe muestra el aviso" {
        val s = Simulados()
        coEvery { s.reporteRepo.eliminar(7) } returns Response.error(404, "".toResponseBody(null))
        val viewModel = s.viewModel()

        viewModel.deleteReporte(reporte)

        viewModel.message.value shouldBe "Reporte no encontrado"
    }

    "si no se pudo actualizar desde el servidor, avisa que muestra lo guardado" {
        val s = Simulados()
        coEvery { s.reporteRepo.refrescar() } returns false

        val viewModel = s.viewModel()

        viewModel.message.value shouldBe
            "No se pudo actualizar desde el servidor. Se muestran los datos guardados"
    }
})
