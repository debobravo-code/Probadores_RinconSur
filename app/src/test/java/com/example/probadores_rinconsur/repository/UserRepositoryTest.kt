package com.example.probadores_rinconsur.repository

import com.example.probadores_rinconsur.Retrofit.AuthApiService
import com.example.probadores_rinconsur.Retrofit.UserApiService
import com.example.probadores_rinconsur.Retrofit.dto.UserResponse
import com.example.probadores_rinconsur.repository.data.UserDao
import com.example.probadores_rinconsur.repository.data.UsuarioSedeDao
import com.example.probadores_rinconsur.repository.models.Sede
import com.example.probadores_rinconsur.repository.models.User
import com.example.probadores_rinconsur.repository.remote.UserRepository
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/** Usuarios: la clave nunca se guarda en Room y las sedes asignadas se sincronizan. */
class UserRepositoryTest : StringSpec({

    // Crea el repositorio con el servidor y Room simulados
    class Simulados {
        val api = mockk<UserApiService>()
        val dao = mockk<UserDao>()
        val usuarioSedeDao = mockk<UsuarioSedeDao>()
        val authApi = mockk<AuthApiService>()

        init {
            every { dao.getAll() } returns flowOf(emptyList())
            coEvery { dao.reemplazarTodo(any()) } returns Unit
            coEvery { usuarioSedeDao.reemplazarSedes(any(), any()) } returns Unit
        }

        fun repositorio() = UserRepository(api, dao, usuarioSedeDao, authApi)
    }

    "al refrescar guarda los usuarios en Room con la contraseña vacía" {
        val s = Simulados()
        coEvery { s.api.listarUsuarios() } returns
            Response.success(listOf(UserResponse(1, "Admin", "admin@rinconsur.cl", 1)))

        val resultado = s.repositorio().refrescar()

        resultado shouldBe true
        coVerify(exactly = 1) {
            s.dao.reemplazarTodo(listOf(User(1, "Admin", "admin@rinconsur.cl", "", 1)))
        }
    }

    "si el servidor acepta las sedes, también se guardan en Room" {
        val s = Simulados()
        coEvery { s.api.asignarSedes(5, listOf(1, 2)) } returns
            Response.success(listOf(Sede(1, "Norte"), Sede(2, "Centro")))

        s.repositorio().asignarSedes(5, listOf(1, 2))

        coVerify(exactly = 1) { s.usuarioSedeDao.reemplazarSedes(5, listOf(1, 2)) }
    }

    "si el servidor rechaza las sedes, Room queda igual" {
        val s = Simulados()
        coEvery { s.api.asignarSedes(5, any()) } returns Response.error(400, "".toResponseBody(null))

        val respuesta = s.repositorio().asignarSedes(5, listOf(99))

        respuesta.code() shouldBe 400
        coVerify(exactly = 0) { s.usuarioSedeDao.reemplazarSedes(any(), any()) }
    }

    "sin conexión, un usuario creado en el teléfono puede iniciar sesión" {
        val s = Simulados()
        every { s.dao.getAll() } returns
            flowOf(listOf(User(10, "Pedro", "pedro@rinconsur.cl", "clave1", 3)))

        val user = s.repositorio().loginLocal("Pedro@rinconsur.cl ", "clave1")

        user?.id shouldBe 10
        user?.password shouldBe ""   // la clave no se devuelve
        s.repositorio().loginLocal("pedro@rinconsur.cl", "mala") shouldBe null
    }
})
