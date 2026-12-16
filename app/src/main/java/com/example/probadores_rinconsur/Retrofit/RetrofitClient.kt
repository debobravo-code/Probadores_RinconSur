package com.example.probadores_rinconsur.Retrofit

import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    // 10.0.2.2 es la dirección con la que el emulador de Android llega al PC (donde corre el backend).
    // En un celular físico, reemplazar por la IP del PC en la red WiFi, por ejemplo "http://192.168.1.10:8080/".
    private const val BASE_URL = "http://10.0.2.2:8080/"
    private const val CLIMA_URL = "https://api.open-meteo.com/"

    const val PREFIJO_FOTOS = "/api/fotos/"

    // Si el backend no responde en 3 segundos, la app pasa al modo sin conexión (Room)
    private val cliente: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(cliente)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    val authApiService: AuthApiService by lazy {
        retrofit.create(AuthApiService::class.java)
    }

    val sedeApiService: SedeApiService by lazy {
        retrofit.create(SedeApiService::class.java)
    }

    val probadorApiService: ProbadorApiService by lazy {
        retrofit.create(ProbadorApiService::class.java)
    }

    val userApiService: UserApiService by lazy {
        retrofit.create(UserApiService::class.java)
    }

    val tipoUsuarioApiService: TipoUsuarioApiService by lazy {
        retrofit.create(TipoUsuarioApiService::class.java)
    }

    val registroApiService: RegistroApiService by lazy {
        retrofit.create(RegistroApiService::class.java)
    }

    val reporteApiService: ReporteApiService by lazy {
        retrofit.create(ReporteApiService::class.java)
    }

    val fotoApiService: FotoApiService by lazy {
        retrofit.create(FotoApiService::class.java)
    }

    val climaApiService: ClimaApiService by lazy {
        Retrofit.Builder()
            .baseUrl(CLIMA_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ClimaApiService::class.java)
    }

    fun urlFoto(fotoUri: String?): String? =
        if (fotoUri != null && fotoUri.startsWith(PREFIJO_FOTOS)) {
            BASE_URL + fotoUri.removePrefix("/")
        } else {
            fotoUri
        }
}
