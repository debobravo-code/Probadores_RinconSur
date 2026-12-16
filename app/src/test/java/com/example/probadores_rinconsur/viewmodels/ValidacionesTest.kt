package com.example.probadores_rinconsur.viewmodels

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

/** Regla compartida: solo letras y un espacio entre palabras. */
class ValidacionesTest : StringSpec({

    "acepta nombres con letras, tildes, ñ y un espacio entre palabras" {
        Validaciones.esSoloLetras("Juan Pérez") shouldBe true
        Validaciones.esSoloLetras("Ñuñoa") shouldBe true
        Validaciones.esSoloLetras("Administrador") shouldBe true
    }

    "rechaza números, símbolos y espacios sobrantes" {
        Validaciones.esSoloLetras("Juan3") shouldBe false
        Validaciones.esSoloLetras("Jefe-Ventas") shouldBe false
        Validaciones.esSoloLetras(" Juan") shouldBe false
        Validaciones.esSoloLetras("Juan  Pérez") shouldBe false
        Validaciones.esSoloLetras("") shouldBe false
    }
})
