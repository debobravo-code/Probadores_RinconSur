package com.example.probadores_rinconsur.viewmodels

import com.example.probadores_rinconsur.repository.models.TipoUsuario
import com.example.probadores_rinconsur.repository.remote.TipoUsuarioRepository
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

/** Tipos de usuario: validación y reglas del Administrador. */
class TipoUsuarioViewModelTest : StringSpec({

    beforeSpec { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterSpec { Dispatchers.resetMain() }

    fun repoSimulado(): TipoUsuarioRepository {
        val repo = mockk<TipoUsuarioRepository>()
        every { repo.tipos } returns flowOf(emptyList())
        coEvery { repo.refrescar() } returns true
        return repo
    }

    "un tipo con símbolos no se guarda" {
        val repo = repoSimulado()
        val viewModel = TipoUsuarioViewModel(repo)

        viewModel.save(0, "Jefe-Ventas")

        viewModel.message.value shouldBe
            "El tipo solo puede contener letras y un espacio entre palabras (sin números ni símbolos)"
        coVerify(exactly = 0) { repo.crear(any()) }
    }

    "un tipo válido se crea y avisa a la pantalla" {
        val repo = repoSimulado()
        coEvery { repo.crear(TipoUsuario(0, "Jefe Ventas")) } returns
            Response.success(TipoUsuario(3, "Jefe Ventas"))
        val viewModel = TipoUsuarioViewModel(repo)
        var listo = false

        // Los espacios al inicio y al final se eliminan antes de guardar
        viewModel.save(0, "  Jefe Ventas  ") { listo = true }

        listo shouldBe true
        viewModel.message.value shouldBe null
    }

    "un tipo repetido (409) muestra el aviso" {
        val repo = repoSimulado()
        coEvery { repo.crear(any()) } returns Response.error(409, "".toResponseBody(null))
        val viewModel = TipoUsuarioViewModel(repo)

        viewModel.save(0, "Personal")

        viewModel.message.value shouldBe "El tipo \"Personal\" ya existe"
    }

    "el tipo Administrador no se puede eliminar (403)" {
        val repo = repoSimulado()
        coEvery { repo.eliminar(1) } returns Response.error(403, "".toResponseBody(null))
        val viewModel = TipoUsuarioViewModel(repo)

        viewModel.delete(TipoUsuario(1, "Administrador"))

        viewModel.message.value shouldBe "El tipo Administrador no se puede eliminar"
    }
})
