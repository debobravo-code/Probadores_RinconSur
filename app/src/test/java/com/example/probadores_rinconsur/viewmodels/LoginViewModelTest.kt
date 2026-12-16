package com.example.probadores_rinconsur.viewmodels

import com.example.probadores_rinconsur.Retrofit.dto.LoginRequest
import com.example.probadores_rinconsur.Retrofit.dto.UserResponse
import com.example.probadores_rinconsur.repository.remote.UserRepository
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response
import java.io.IOException

/** Inicio de sesión: validaciones de la pantalla y respuestas del servidor. */
class LoginViewModelTest : StringSpec({

    // viewModelScope usa Dispatchers.Main: se reemplaza durante la prueba
    beforeSpec { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterSpec { Dispatchers.resetMain() }

    "con email o contraseña vacíos no se llama al servidor" {
        val repo = mockk<UserRepository>()
        val viewModel = LoginViewModel(repo)

        viewModel.onEmailChange("admin@rinconsur.cl")
        viewModel.login()

        viewModel.uiState.value.error shouldBe "Ingrese email y contraseña"
        coVerify(exactly = 0) { repo.login(any()) }
    }

    "con credenciales correctas guarda el usuario conectado" {
        val repo = mockk<UserRepository>()
        coEvery { repo.login(LoginRequest("admin@rinconsur.cl", "1234")) } returns
            Response.success(UserResponse(1, "Admin", "admin@rinconsur.cl", 1))
        val viewModel = LoginViewModel(repo)

        // Se agregan espacios al email para comprobar que se limpian
        viewModel.onEmailChange(" admin@rinconsur.cl ")
        viewModel.onPasswordChange("1234")
        viewModel.login()

        val estado = viewModel.uiState.value
        estado.loggedUser?.id shouldBe 1
        estado.loggedUser?.password shouldBe ""   // la clave no queda guardada
        estado.isLoading shouldBe false
        estado.error shouldBe null
    }

    "si el servidor responde 401 muestra credenciales inválidas" {
        val repo = mockk<UserRepository>()
        coEvery { repo.login(any()) } returns Response.error(401, "".toResponseBody(null))
        val viewModel = LoginViewModel(repo)

        viewModel.onEmailChange("admin@rinconsur.cl")
        viewModel.onPasswordChange("mala")
        viewModel.login()

        viewModel.uiState.value.error shouldBe "Credenciales inválidas"
        viewModel.uiState.value.loggedUser shouldBe null
    }

    "sin conexión avisa que no se pudo conectar" {
        val repo = mockk<UserRepository>()
        coEvery { repo.login(any()) } throws IOException("sin red")
        val viewModel = LoginViewModel(repo)

        viewModel.onEmailChange("admin@rinconsur.cl")
        viewModel.onPasswordChange("1234")
        viewModel.login()

        viewModel.uiState.value.error shouldBe "No se pudo conectar con el servidor"
        viewModel.uiState.value.isLoading shouldBe false
    }

    "cerrar sesión deja el estado inicial" {
        val repo = mockk<UserRepository>()
        coEvery { repo.login(any()) } returns
            Response.success(UserResponse(1, "Admin", "admin@rinconsur.cl", 1))
        val viewModel = LoginViewModel(repo)
        viewModel.onEmailChange("admin@rinconsur.cl")
        viewModel.onPasswordChange("1234")
        viewModel.login()

        viewModel.logout()

        viewModel.uiState.value shouldBe LoginUiState()
    }

    "sin conexión, un usuario de prueba entra igual (modo sin conexión)" {
        val repo = mockk<UserRepository>()
        coEvery { repo.login(any()) } throws IOException("sin red")
        val viewModel = LoginViewModel(repo)

        viewModel.onEmailChange("admin@rinconsur.cl")
        viewModel.onPasswordChange("admin123")
        viewModel.login()

        viewModel.uiState.value.loggedUser?.name shouldBe "Ana Castillo"
        viewModel.uiState.value.error shouldBe null
    }
})
