package com.example.probadores_rinconsur.viewmodels

import com.example.probadores_rinconsur.Retrofit.dto.UserResponse
import com.example.probadores_rinconsur.repository.models.Sede
import com.example.probadores_rinconsur.repository.remote.UserRepository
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

/** Usuarios: validación del nombre y asignación de sedes. */
class UserViewModelTest : StringSpec({

    beforeSpec { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterSpec { Dispatchers.resetMain() }

    fun repoSimulado(): UserRepository {
        val repo = mockk<UserRepository>()
        every { repo.users } returns flowOf(emptyList())
        coEvery { repo.refrescar() } returns true
        return repo
    }

    "un nombre con números no se guarda" {
        val repo = repoSimulado()
        val viewModel = UserViewModel(repo)

        viewModel.saveUser(0, "Maria2", "maria@rinconsur.cl", "1234", 2, setOf(1)) {}

        viewModel.message.value shouldBe
            "El nombre solo puede contener letras y un espacio entre palabras (sin números ni símbolos)"
        coVerify(exactly = 0) { repo.crear(any()) }
    }

    "crea el usuario y le asigna sus sedes" {
        val repo = repoSimulado()
        coEvery { repo.crear(any()) } returns
            Response.success(UserResponse(10, "Maria", "maria@rinconsur.cl", 2))
        coEvery { repo.asignarSedes(10, listOf(1, 2)) } returns
            Response.success(listOf(Sede(1, "Norte"), Sede(2, "Centro")))
        val viewModel = UserViewModel(repo)
        var listo = false

        viewModel.saveUser(0, "Maria", "maria@rinconsur.cl", "1234", 2, setOf(1, 2)) { listo = true }

        listo shouldBe true
        viewModel.message.value shouldBe null
        coVerify(exactly = 1) { repo.asignarSedes(10, listOf(1, 2)) }
    }

    "si fallan las sedes de un usuario nuevo, se elimina para reintentar" {
        val repo = repoSimulado()
        coEvery { repo.crear(any()) } returns
            Response.success(UserResponse(10, "Maria", "maria@rinconsur.cl", 2))
        coEvery { repo.asignarSedes(10, any()) } returns Response.error(500, "".toResponseBody(null))
        coEvery { repo.eliminar(10) } returns Response.success(Unit)
        val viewModel = UserViewModel(repo)

        viewModel.saveUser(0, "Maria", "maria@rinconsur.cl", "1234", 2, setOf(1)) {}

        viewModel.message.value shouldBe "No se pudieron asignar las sedes. Intente nuevamente"
        coVerify(exactly = 1) { repo.eliminar(10) }
    }

    "un email repetido (409) muestra el aviso" {
        val repo = repoSimulado()
        coEvery { repo.crear(any()) } returns Response.error(409, "".toResponseBody(null))
        val viewModel = UserViewModel(repo)

        viewModel.saveUser(0, "Maria", "maria@rinconsur.cl", "1234", 2, emptySet()) {}

        viewModel.message.value shouldBe "Ya existe un usuario con el email maria@rinconsur.cl"
        coVerify(exactly = 0) { repo.asignarSedes(any(), any()) }
    }
})
