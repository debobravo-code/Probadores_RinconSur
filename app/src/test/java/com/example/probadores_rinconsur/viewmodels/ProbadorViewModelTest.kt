package com.example.probadores_rinconsur.viewmodels

import com.example.probadores_rinconsur.repository.models.EstadoProbador
import com.example.probadores_rinconsur.repository.models.Probador
import com.example.probadores_rinconsur.repository.remote.ProbadorRepository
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

/** Panel de probadores: ocupar, finalizar y mensajes de error. */
class ProbadorViewModelTest : StringSpec({

    beforeSpec { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterSpec { Dispatchers.resetMain() }

    val libre = Probador(id = 1, numero = 3, sedeId = 1)

    // Repositorios simulados: al crear el ViewModel se refrescan las listas
    fun crearViewModel(probadorRepo: ProbadorRepository): ProbadorViewModel {
        val sedeRepo = mockk<SedeRepository>()
        every { sedeRepo.sedes } returns flowOf(emptyList())
        coEvery { sedeRepo.refrescar() } returns true
        every { probadorRepo.probadores } returns flowOf(listOf(libre))
        coEvery { probadorRepo.refrescar() } returns true
        return ProbadorViewModel(probadorRepo, sedeRepo)
    }

    "no se puede ocupar con más de 4 prendas" {
        val repo = mockk<ProbadorRepository>()
        val viewModel = crearViewModel(repo)

        viewModel.ocupar(libre, 5)

        viewModel.message.value shouldBe "La cantidad de prendas debe estar entre 1 y 4"
        coVerify(exactly = 0) { repo.ocupar(any(), any()) }
    }

    "ocupar con 2 prendas llama al servidor y avisa el resultado" {
        val repo = mockk<ProbadorRepository>()
        val viewModel = crearViewModel(repo)
        coEvery { repo.ocupar(1, 2) } returns
            Response.success(libre.copy(estado = EstadoProbador.OCUPADO, cantidadPrendas = 2))

        viewModel.ocupar(libre, 2)

        viewModel.message.value shouldBe "Probador 3 ocupado con 2 prenda(s)"
        coVerify(exactly = 1) { repo.ocupar(1, 2) }
    }

    "si el probador ya no está libre (409) muestra el aviso y vuelve a pedir la lista" {
        val repo = mockk<ProbadorRepository>()
        val viewModel = crearViewModel(repo)
        coEvery { repo.ocupar(1, 1) } returns Response.error(409, "".toResponseBody(null))

        viewModel.ocupar(libre, 1)

        viewModel.message.value shouldBe "Ese probador no está libre"
        // 1 vez al abrir la pantalla + 1 vez después del error
        coVerify(exactly = 2) { repo.refrescar() }
    }

    "al finalizar con prenda olvidada cambia el estado a PRENDA_OLVIDADA" {
        val repo = mockk<ProbadorRepository>()
        val viewModel = crearViewModel(repo)
        val ocupado = libre.copy(estado = EstadoProbador.OCUPADO)
        coEvery { repo.cambiarEstado(1, EstadoProbador.PRENDA_OLVIDADA) } returns
            Response.success(ocupado.copy(estado = EstadoProbador.PRENDA_OLVIDADA))

        viewModel.finalizar(ocupado, quedoPrenda = true)

        viewModel.message.value shouldBe "Probador 3: prenda olvidada"
        coVerify(exactly = 0) { repo.liberar(any()) }
    }

    "no permite repetir el número de probador en la misma sede" {
        val repo = mockk<ProbadorRepository>()
        val viewModel = crearViewModel(repo)
        var guardado = false

        // Ya existe el probador 3 en la sede 1
        viewModel.saveProbador(0, 3, 1, true) { guardado = true }

        viewModel.message.value shouldBe "Ya existe el probador 3 en esa sede"
        guardado shouldBe false
        coVerify(exactly = 0) { repo.crear(any()) }
    }
})
