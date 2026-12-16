package com.example.probadores_rinconsur.viewmodels

import com.example.probadores_rinconsur.Retrofit.ClimaApiService
import com.example.probadores_rinconsur.Retrofit.dto.ClimaActual
import com.example.probadores_rinconsur.Retrofit.dto.ClimaResponse
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import java.io.IOException
import retrofit2.Response

/** API externa del clima (Open-Meteo). */
class ClimaViewModelTest : StringSpec({

    beforeSpec { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    afterSpec { Dispatchers.resetMain() }

    "traduce los códigos de clima a texto" {
        ClimaViewModel.descripcionDelCodigo(0) shouldBe "Despejado"
        ClimaViewModel.descripcionDelCodigo(63) shouldBe "Lluvia"
        ClimaViewModel.descripcionDelCodigo(999) shouldBe "Sin información"
    }

    "muestra la temperatura cuando la API responde bien" {
        val api = mockk<ClimaApiService>()
        coEvery { api.obtenerClima(any(), any(), any(), any()) } returns
            Response.success(ClimaResponse(ClimaActual(temperatura = 21.5, codigoClima = 3)))

        // Al crear el ViewModel se consulta el clima automáticamente
        val viewModel = ClimaViewModel(api)

        viewModel.estado.value.temperatura shouldBe 21.5
        viewModel.estado.value.descripcion shouldBe "Nublado"
        viewModel.estado.value.error shouldBe null
    }

    "si no hay conexión muestra un error sin caer la app" {
        val api = mockk<ClimaApiService>()
        coEvery { api.obtenerClima(any(), any(), any(), any()) } throws IOException("sin red")

        val viewModel = ClimaViewModel(api)

        viewModel.estado.value.error shouldBe "No se pudo conectar con el servicio del clima"
        viewModel.estado.value.cargando shouldBe false
    }
})
