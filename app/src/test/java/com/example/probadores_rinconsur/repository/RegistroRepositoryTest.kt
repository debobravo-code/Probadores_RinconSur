package com.example.probadores_rinconsur.repository

import com.example.probadores_rinconsur.Retrofit.RegistroApiService
import com.example.probadores_rinconsur.Retrofit.dto.RegistroEdicionRequest
import com.example.probadores_rinconsur.repository.data.RegistroDao
import com.example.probadores_rinconsur.repository.models.RegistroOcupacion
import com.example.probadores_rinconsur.repository.remote.RegistroRepository
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import retrofit2.Response
import java.io.IOException

/** Historial de ocupación: lectura y edición de registros. */
class RegistroRepositoryTest : StringSpec({

    val registro = RegistroOcupacion(
        id = 1, sedeId = 1, numeroProbador = 2,
        inicioMillis = 0L, finMillis = 60_000L, cantidadPrendas = 3
    )

    fun daoSimulado() = mockk<RegistroDao>().also {
        every { it.getAll() } returns flowOf(emptyList())
        coEvery { it.reemplazarTodo(any()) } returns Unit
    }

    "sin conexión refrescar() devuelve false y Room queda igual" {
        val api = mockk<RegistroApiService>()
        val dao = daoSimulado()
        coEvery { api.listarRegistros() } throws IOException("sin red")

        RegistroRepository(api, dao).refrescar() shouldBe false
        coVerify(exactly = 0) { dao.reemplazarTodo(any()) }
    }

    "editar un registro lo envía al servidor y actualiza Room" {
        val api = mockk<RegistroApiService>()
        val dao = daoSimulado()
        val cambios = RegistroEdicionRequest(cantidadPrendas = 2, prendaOlvidada = true, observacion = "Chaleco")
        val editado = registro.copy(cantidadPrendas = 2, prendaOlvidada = true, observacion = "Chaleco")
        coEvery { api.actualizarRegistro(1, cambios) } returns Response.success(editado)
        coEvery { api.listarRegistros() } returns Response.success(listOf(editado))

        val respuesta = RegistroRepository(api, dao).actualizar(1, cambios)

        respuesta.body() shouldBe editado
        coVerify(exactly = 1) { dao.reemplazarTodo(listOf(editado)) }
    }
})
