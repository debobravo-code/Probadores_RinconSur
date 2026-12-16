package com.example.probadores_rinconsur.viewmodels

import com.example.probadores_rinconsur.repository.models.RegistroOcupacion
import com.example.probadores_rinconsur.repository.remote.RegistroRepository
import com.example.probadores_rinconsur.repository.remote.SedeRepository
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** Estadísticas: cálculo del promedio y la distribución de prendas. */
class EstadisticasViewModelTest : StringSpec({

    beforeSpec { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterSpec { Dispatchers.resetMain() }

    fun registro(sedeId: Int, prendas: Int) = RegistroOcupacion(
        sedeId = sedeId, numeroProbador = 1,
        inicioMillis = 0L, finMillis = 1L, cantidadPrendas = prendas
    )

    fun crearViewModel(registrosOk: Boolean = true): EstadisticasViewModel {
        val registroRepo = mockk<RegistroRepository>()
        val sedeRepo = mockk<SedeRepository>()
        every { registroRepo.registros } returns flowOf(emptyList())
        every { sedeRepo.sedes } returns flowOf(emptyList())
        coEvery { registroRepo.refrescar() } returns registrosOk
        coEvery { sedeRepo.refrescar() } returns true
        return EstadisticasViewModel(registroRepo, sedeRepo)
    }

    "calcula usos, total, promedio y distribución de todas las sedes" {
        val viewModel = crearViewModel()
        val lista = listOf(registro(1, 1), registro(1, 3), registro(2, 2), registro(2, 2))

        val resumen = viewModel.resumen(lista, sedeId = 0)

        resumen.usos shouldBe 4
        resumen.totalPrendas shouldBe 8
        resumen.promedio shouldBe 2.0
        resumen.distribucion shouldBe listOf(1, 2, 1, 0)
    }

    "filtra por sede e ignora los registros sin prendas" {
        val viewModel = crearViewModel()
        val lista = listOf(registro(1, 4), registro(1, 0), registro(2, 2))

        val resumen = viewModel.resumen(lista, sedeId = 1)

        resumen.usos shouldBe 1
        resumen.promedio shouldBe 4.0
    }

    "sin registros el promedio es 0" {
        val resumen = crearViewModel().resumen(emptyList(), sedeId = 0)

        resumen.usos shouldBe 0
        resumen.promedio shouldBe 0.0
    }

    "si el servidor no responde avisa que usa los datos guardados" {
        val viewModel = crearViewModel(registrosOk = false)

        viewModel.message.value shouldBe
            "No se pudo actualizar desde el servidor. Se muestran los datos guardados"
    }
})
