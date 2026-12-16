package com.example.probadores_rinconsur.viewmodels

import com.example.probadores_rinconsur.repository.models.RegistroOcupacion
import com.example.probadores_rinconsur.repository.models.Sede
import com.example.probadores_rinconsur.repository.remote.RegistroRepository
import com.example.probadores_rinconsur.repository.remote.SedeRepository
import com.example.probadores_rinconsur.repository.remote.UserRepository
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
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

/** Historial: cada usuario ve solo los registros de las sedes que puede consultar. */
class HistorialViewModelTest : StringSpec({

    beforeSpec { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterSpec { Dispatchers.resetMain() }

    val norte = Sede(1, "Santiago Norte")
    val centro = Sede(2, "Santiago Centro")

    fun registro(id: Int, sedeId: Int) = RegistroOcupacion(
        id = id, sedeId = sedeId, numeroProbador = 1,
        inicioMillis = 0L, finMillis = 60_000L, cantidadPrendas = 2
    )

    val registros = listOf(registro(1, 1), registro(2, 2), registro(3, 2))

    // Repositorios simulados con dos sedes y tres registros
    fun registroRepo() = mockk<RegistroRepository>().also {
        every { it.registros } returns flowOf(registros)
        coEvery { it.refrescar() } returns true
    }

    fun sedeRepo() = mockk<SedeRepository>().also {
        every { it.sedes } returns flowOf(listOf(norte, centro))
        coEvery { it.refrescar() } returns true
    }

    "sin sesión iniciada no muestra registros" {
        val viewModel = HistorialViewModel(registroRepo(), sedeRepo(), mockk())

        viewModel.configurarUsuario(null, esAdmin = false)

        viewModel.registrosPermitidos.value.shouldBeEmpty()
        viewModel.sedesPermitidas.value.shouldBeEmpty()
    }

    "el administrador ve los registros de todas las sedes" {
        val userRepo = mockk<UserRepository>()
        val viewModel = HistorialViewModel(registroRepo(), sedeRepo(), userRepo)

        viewModel.configurarUsuario(1, esAdmin = true)

        viewModel.registrosPermitidos.value.size shouldBe 3
        // Al administrador no se le consultan sedes asignadas
        coVerify(exactly = 0) { userRepo.refrescarSedesDeUsuario(any()) }
    }

    "el personal ve solo los registros de sus sedes asignadas" {
        val userRepo = mockk<UserRepository>()
        coEvery { userRepo.refrescarSedesDeUsuario(5) } returns true
        every { userRepo.sedesDeUsuario(5) } returns flowOf(listOf(centro))
        val viewModel = HistorialViewModel(registroRepo(), sedeRepo(), userRepo)

        viewModel.configurarUsuario(5, esAdmin = false)

        viewModel.sedesPermitidas.value shouldBe listOf(centro)
        viewModel.registrosPermitidos.value.map { it.id } shouldBe listOf(2, 3)
    }
})
