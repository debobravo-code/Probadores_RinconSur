package com.example.probadores_rinconsur.repository

import com.example.probadores_rinconsur.Retrofit.ProbadorApiService
import com.example.probadores_rinconsur.Retrofit.dto.EstadoProbadorRequest
import com.example.probadores_rinconsur.Retrofit.dto.OcupacionRequest
import com.example.probadores_rinconsur.repository.data.ProbadorDao
import com.example.probadores_rinconsur.repository.data.RegistroDao
import com.example.probadores_rinconsur.repository.models.EstadoProbador
import com.example.probadores_rinconsur.repository.models.Probador
import com.example.probadores_rinconsur.repository.remote.ProbadorRepository
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response
import java.io.IOException

/** Probadores: sincronización entre el servidor (MySQL) y Room. */
class ProbadorRepositoryTest : StringSpec({

    val probador = Probador(id = 1, numero = 1, sedeId = 1)

    // Room simulado: la lista se lee al crear el repositorio
    fun daoSimulado() = mockk<ProbadorDao>().also {
        every { it.getAll() } returns flowOf(emptyList())
        coEvery { it.reemplazarTodo(any()) } returns Unit
    }

    "si el servidor responde con error, Room no se modifica" {
        val api = mockk<ProbadorApiService>()
        val dao = daoSimulado()
        coEvery { api.listarProbadores() } returns Response.error(500, "".toResponseBody(null))

        val resultado = ProbadorRepository(api, dao).refrescar()

        resultado shouldBe false
        coVerify(exactly = 0) { dao.reemplazarTodo(any()) }
    }

    "sin conexión, obtener() usa la copia guardada en Room" {
        val api = mockk<ProbadorApiService>()
        val dao = daoSimulado()
        coEvery { api.obtenerProbador(1) } throws IOException("sin red")
        coEvery { dao.getById(1) } returns probador

        val resultado = ProbadorRepository(api, dao).obtener(1)

        resultado shouldBe probador
    }

    "al ocupar con éxito se envían las prendas y se actualiza Room" {
        val api = mockk<ProbadorApiService>()
        val dao = daoSimulado()
        val ocupado = probador.copy(estado = EstadoProbador.OCUPADO, cantidadPrendas = 3)
        coEvery { api.ocuparProbador(1, OcupacionRequest(3)) } returns Response.success(ocupado)
        coEvery { api.listarProbadores() } returns Response.success(listOf(ocupado))

        val respuesta = ProbadorRepository(api, dao).ocupar(1, 3)

        respuesta.isSuccessful shouldBe true
        coVerify(exactly = 1) { dao.reemplazarTodo(listOf(ocupado)) }
    }

    "si el cambio de estado falla, no se vuelve a pedir la lista" {
        val api = mockk<ProbadorApiService>()
        val dao = daoSimulado()
        coEvery {
            api.cambiarEstadoProbador(1, EstadoProbadorRequest(EstadoProbador.LIBRE))
        } returns Response.error(409, "".toResponseBody(null))

        val respuesta = ProbadorRepository(api, dao).cambiarEstado(1, EstadoProbador.LIBRE)

        respuesta.code() shouldBe 409
        coVerify(exactly = 0) { api.listarProbadores() }
    }

    "sin conexión, ocupar se guarda en Room" {
        val api = mockk<ProbadorApiService>()
        val dao = daoSimulado()
        coEvery { api.ocuparProbador(1, OcupacionRequest(2)) } throws IOException("sin red")
        coEvery { dao.getById(1) } returns probador
        coEvery { dao.insertAll(any()) } returns Unit

        val respuesta = ProbadorRepository(api, dao).ocupar(1, 2)

        respuesta.isSuccessful shouldBe true
        respuesta.body()?.estado shouldBe EstadoProbador.OCUPADO
        respuesta.body()?.cantidadPrendas shouldBe 2
    }

    "sin conexión, no se puede ocupar un probador que no está libre (409)" {
        val api = mockk<ProbadorApiService>()
        val dao = daoSimulado()
        coEvery { api.ocuparProbador(1, any()) } throws IOException("sin red")
        coEvery { dao.getById(1) } returns probador.copy(estado = EstadoProbador.OCUPADO)

        val respuesta = ProbadorRepository(api, dao).ocupar(1, 1)

        respuesta.code() shouldBe 409
        coVerify(exactly = 0) { dao.insertAll(any()) }
    }

    "sin conexión, liberar guarda el uso en el historial local" {
        val api = mockk<ProbadorApiService>()
        val dao = daoSimulado()
        val registroDao = mockk<RegistroDao>()
        val ocupado = probador.copy(estado = EstadoProbador.OCUPADO, inicioOcupacion = 1_000L, cantidadPrendas = 3)
        coEvery { api.liberarProbador(1) } throws IOException("sin red")
        coEvery { dao.getById(1) } returns ocupado
        coEvery { dao.insertAll(any()) } returns Unit
        coEvery { registroDao.insertAll(any()) } returns Unit

        val respuesta = ProbadorRepository(api, dao, registroDao).liberar(1)

        respuesta.body()?.estado shouldBe EstadoProbador.LIBRE
        coVerify(exactly = 1) {
            registroDao.insertAll(match { it.single().cantidadPrendas == 3 && !it.single().prendaOlvidada })
        }
    }
})
