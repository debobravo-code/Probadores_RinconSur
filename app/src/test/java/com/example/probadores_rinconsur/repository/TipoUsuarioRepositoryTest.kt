package com.example.probadores_rinconsur.repository

import com.example.probadores_rinconsur.Retrofit.TipoUsuarioApiService
import com.example.probadores_rinconsur.repository.data.TipoUsuarioDao
import com.example.probadores_rinconsur.repository.models.TipoUsuario
import com.example.probadores_rinconsur.repository.remote.TipoUsuarioRepository
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/** Tipos de usuario: crear y sincronizar con Room. */
class TipoUsuarioRepositoryTest : StringSpec({

    fun daoSimulado() = mockk<TipoUsuarioDao>().also {
        every { it.getAll() } returns flowOf(emptyList())
        coEvery { it.reemplazarTodo(any()) } returns Unit
    }

    "al crear un tipo con éxito se baja la lista nueva a Room" {
        val api = mockk<TipoUsuarioApiService>()
        val dao = daoSimulado()
        val nuevo = TipoUsuario(3, "Bodega")
        coEvery { api.crearTipoUsuario(TipoUsuario(0, "Bodega")) } returns Response.success(nuevo)
        coEvery { api.listarTiposUsuario() } returns Response.success(listOf(nuevo))

        TipoUsuarioRepository(api, dao).crear(TipoUsuario(0, "Bodega"))

        coVerify(exactly = 1) { dao.reemplazarTodo(listOf(nuevo)) }
    }

    "si el servidor rechaza el tipo (409), Room no se toca" {
        val api = mockk<TipoUsuarioApiService>()
        val dao = daoSimulado()
        coEvery { api.crearTipoUsuario(any()) } returns Response.error(409, "".toResponseBody(null))

        val respuesta = TipoUsuarioRepository(api, dao).crear(TipoUsuario(0, "Personal"))

        respuesta.code() shouldBe 409
        coVerify(exactly = 0) { dao.reemplazarTodo(any()) }
    }
})
