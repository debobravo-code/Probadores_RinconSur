package com.example.probadores_rinconsur.repository.data

import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.probadores_rinconsur.repository.models.User

/**
 * MODO SIN CONEXIÓN (instalación por QR).
 *
 * Cuando la app se instala en un celular que no llega al backend, Room parte
 * con los mismos datos de ejemplo del script database/rinconsur_db.sql.
 * Así se puede iniciar sesión y recorrer la app sin servidor.
 * Apenas la app se conecta al backend, estos datos se reemplazan por los de MySQL.
 */
object DatosDemo {

    // Usuarios de prueba (los mismos del script SQL del backend)
    val usuarios = listOf(
        User(id = 2, name = "Ana Castillo", email = "admin@rinconsur.cl", password = "", tipoUsuarioId = 1),
        User(id = 3, name = "María Pérez", email = "maria@rinconsur.cl", password = "", tipoUsuarioId = 3)
    )

    // Claves de los usuarios de prueba (solo para entrar sin conexión)
    private val claves = mapOf(
        "admin@rinconsur.cl" to "admin123",
        "maria@rinconsur.cl" to "personal123"
    )

    /** Devuelve el usuario de prueba si el email y la clave coinciden; si no, null. */
    fun validar(email: String, password: String): User? {
        val correo = email.trim().lowercase()
        return if (claves[correo] == password) usuarios.firstOrNull { it.email == correo } else null
    }

    /** Carga los datos de ejemplo en Room. Se llama una sola vez, al crear la base local. */
    fun cargar(db: SupportSQLiteDatabase) {
        // Tipos de usuario
        db.execSQL("INSERT OR IGNORE INTO tipo_usuarios (id, tipo_usuario) VALUES (1, 'Administrador'), (3, 'Personal')")

        // Usuarios (sin clave: la clave se valida en el servidor o con validar())
        db.execSQL(
            "INSERT OR IGNORE INTO users (id, name, email, password, tipoUsuarioId) VALUES " +
                "(2, 'Ana Castillo', 'admin@rinconsur.cl', '', 1), " +
                "(3, 'María Pérez', 'maria@rinconsur.cl', '', 3)"
        )

        // Sede y sus probadores (el 1 tiene una prenda olvidada, como en MySQL)
        db.execSQL("INSERT OR IGNORE INTO sedes (id, nombre, tiempoAlerta) VALUES (2, 'Rincon Sur Santiago', 15)")
        db.execSQL(
            "INSERT OR IGNORE INTO probadores (id, numero, sedeId, estado, inicioOcupacion, cantidadPrendas) VALUES " +
                "(2, 1, 2, 'PRENDA_OLVIDADA', NULL, 0), " +
                "(101, 2, 2, 'LIBRE', NULL, 0), " +
                "(102, 3, 2, 'LIBRE', NULL, 0), " +
                "(103, 4, 2, 'LIBRE', NULL, 0), " +
                "(104, 5, 2, 'LIBRE', NULL, 0), " +
                "(105, 6, 2, 'LIBRE', NULL, 0)"
        )

        // Historial de ejemplo
        db.execSQL(
            "INSERT OR IGNORE INTO registros (id, sedeId, numeroProbador, inicioMillis, finMillis, prendaOlvidada, cantidadPrendas, observacion) VALUES " +
                "(1, 2, 1, 1795540759802, 1795540823966, 0, 3, ''), " +
                "(2, 2, 1, 1795540864771, 1795540885116, 1, 2, 'Prenda olvidada en el probador'), " +
                "(3, 2, 1, 1795545681758, 1795545681924, 1, 3, 'Prenda olvidada en el probador')"
        )

        // Reportes de prenda olvidada de ejemplo
        db.execSQL(
            "INSERT OR IGNORE INTO reportes_prenda (id, probadorId, descripcion, fotoUri, fechaMillis) VALUES " +
                "(1, 2, 'Polera negra talla M olvidada en el probador', NULL, 1795545408637), " +
                "(2, 2, 'Chaqueta olvidada', NULL, 1795545681958)"
        )

        // María (Personal) tiene asignada la sede 2
        db.execSQL("INSERT OR IGNORE INTO usuario_sede (usuarioId, sedeId) VALUES (3, 2)")
    }
}
