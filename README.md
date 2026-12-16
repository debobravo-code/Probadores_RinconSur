# Probadores RinconSur

**Integrantes:** Debora Bravo y Mikela Palma
**Asignatura:** Desarrollo de Aplicaciones Móviles (DSY1105) – Evaluación Parcial 4, Duoc UC

## Organización del trabajo (Trello)

Tablero del proyecto: https://trello.com/b/AlOV3eHe/probadores-rinconsur

| Integrante | Tareas |
|---|---|
| Debora Bravo | Servidor y base de datos, conexión de la app con el servidor, clima, pruebas, firma del APK y QR, README |
| Mikela Palma | Pantallas de la app, navegación y colores, cámara para fotos de prendas olvidadas |
| Ambas | Entrega final y presentación |

## Descripción

Aplicación móvil para gestionar los probadores de una tienda de ropa: ver su estado, registrar su uso y reportar prendas olvidadas con fotografía. Es la continuación de nuestro proyecto anterior (Room + Compose), ahora conectado a un microservicio propio (Spring Boot + MySQL) con Retrofit.

## Funcionalidades

- **Inicio de sesión** con usuario del microservicio (clave encriptada con BCrypt).
- **Sedes:** crear, ver, editar y eliminar.
- **Probadores:** crear, ver, editar y eliminar; ocupar (1 a 4 prendas), liberar y marcar prenda olvidada.
- **Reportes de prenda olvidada:** crear, ver, editar y eliminar, con foto tomada con la cámara (CameraX) que se sube al microservicio.
- **Usuarios y tipos de usuario:** crear, ver, editar y eliminar; asignar sedes a cada usuario.
- **Historial y estadísticas** por sede.
- **API externa:** en el Inicio se muestra el clima actual de Santiago (Open-Meteo).

## Tecnologías

Kotlin, Jetpack Compose, MVVM, Room, Retrofit + Gson + OkHttp, CameraX, Coil. Pruebas: Kotest + MockK.
Backend: Spring Boot (Java 21), JPA, MySQL.

## Cómo se conectan Room, Retrofit y MySQL

```
Pantalla (Compose) → ViewModel → Repository ─┬→ Retrofit → Microservicio → MySQL   (guarda y consulta)
                                             └→ Room (copia local en el teléfono)   (lo que se muestra)
```

- **MySQL es la fuente de verdad.** Cada cambio (crear, editar, eliminar) se envía primero al microservicio.
- Si el microservicio responde bien, el Repository baja la lista actualizada y **reemplaza** la copia de Room en una sola transacción. Los ids de Room son los mismos de MySQL, por eso no se duplican registros.
- **Las pantallas leen siempre desde Room.** Si no hay internet se siguen viendo los últimos datos guardados y la app avisa que no pudo actualizar.
- Con conexión, el login se valida en el microservicio. Sin conexión, la app entra con los usuarios de prueba (ver **Modo sin conexión**).
- La copia local puede quedar desactualizada hasta la siguiente sincronización exitosa.

## Modo sin conexión (instalación por QR)

Si la app se instala en un celular que no llega al backend (por ejemplo, desde el QR), igual se puede usar:

- **Datos de ejemplo:** al instalarse, Room parte con los mismos datos del script `database/rinconsur_db.sql` del backend (sede, probadores, historial y reportes).
- **Usuarios de prueba:** `admin@rinconsur.cl` / `admin123` (Administrador) y `maria@rinconsur.cl` / `personal123` (Personal).
- **Funciona sin servidor:** iniciar sesión, ver probadores, ocuparlos, liberarlos, marcar prenda olvidada, crear reportes con foto, ver historial y estadísticas. Todo se guarda en Room con las mismas reglas del backend.
- **Necesita servidor:** crear, editar o eliminar sedes, usuarios, tipos de usuario y probadores; editar o eliminar reportes; editar el historial.
- Si el backend no responde en 3 segundos, la app usa Room. Cuando vuelve a conectarse, la copia local se reemplaza por los datos de MySQL (lo hecho sin conexión no se envía al servidor).

Código: `repository/data/DatosDemo.kt` (datos y usuarios de ejemplo), `ProbadorRepository` y `ReporteRepository` (operaciones sin conexión).

### ¿Dónde funciona el CRUD completo?

| | Emulador con backend encendido | Celular instalado por QR (sin backend) |
|---|---|---|
| Iniciar sesión | ✅ | ✅ (usuarios de prueba) |
| Sedes, usuarios y tipos de usuario (crear, editar, eliminar) | ✅ | ❌ Solo ver |
| Probadores (crear, editar, eliminar) | ✅ | ❌ Solo ver |
| Ocupar, liberar y marcar prenda olvidada | ✅ | ✅ |
| Reportes de prenda (crear) | ✅ | ✅ |
| Reportes de prenda (editar, eliminar) | ✅ | ❌ Solo ver |
| Historial (ver y editar) | ✅ | ✅ Ver · ❌ Editar |
| Estadísticas y clima | ✅ | ✅ |

**CRUD completo:** funciona en el emulador con el backend encendido (Spring Boot + MySQL en Laragon), porque los cambios se guardan en MySQL.

**Celular por QR:** el backend corre en el computador y no está publicado en internet, así que el celular no puede conectarse a él. La app usa el modo sin conexión (Room), que permite iniciar sesión, ver todos los datos y hacer la operación diaria de probadores, pero no las tareas de administración.

Para usar el CRUD completo en un celular físico, el celular y el computador deben estar en la misma red WiFi y `BASE_URL` (en `RetrofitClient.kt`) debe tener la IP del computador.

**Historial:** los registros no se eliminan por regla de negocio (son el registro de cada uso y alimentan las estadísticas); se crean solos al liberar un probador y se pueden corregir con *Editar registro*.

## Organización del proyecto

Carpeta `app/src/main/java/com/example/probadores_rinconsur/`:

- `repository/models/`: modelos (entidades de Room y datos del JSON).
- `repository/data/`: Room (`AppDatabase` y los DAO).
- `Retrofit/`: interfaces API separadas por entidad, RetrofitClient, ClimaApiService y carpeta dto/ con los datos de las peticiones.
- `repository/remote/`: un Repository por recurso (`SedeRepository`, `ProbadorRepository`, `ReporteRepository`, `RegistroRepository`, `UserRepository`, `TipoUsuarioRepository`).
- `viewmodels/`: lógica y estado de cada pantalla.
- `view/ui/` y `view/utils/`: pantallas y componentes.
- `navegations/`: navegación entre pantallas.
- `RinconSurApp.kt`: crea la base de datos Room al abrir la app.

## Endpoints

### API externa (Open-Meteo, sin clave)

| Método | URL | Uso |
|---|---|---|
| GET | `https://api.open-meteo.com/v1/forecast?latitude=-33.45&longitude=-70.67&current=temperature_2m,weather_code&timezone=auto` | Clima en la pantalla de Inicio |

### Microservicio propio (`http://10.0.2.2:8080` desde el emulador)

El detalle de cada endpoint (cuerpos, respuestas y códigos de error) está en el README del backend: https://github.com/debobravo-code/rinconsur-backend

| Recurso | Endpoints |
|---|---|
| Login | `POST /api/auth/login` |
| Sedes | `GET /api/sedes`, `GET /api/sedes/{id}`, `POST /api/sedes`, `PUT /api/sedes/{id}`, `DELETE /api/sedes/{id}` |
| Probadores | `GET /api/probadores`, `GET /api/probadores/{id}`, `GET /api/probadores/sede/{sedeId}`, `GET /api/probadores/sede/{sedeId}/estado/{estado}`, `POST /api/probadores`, `PUT /api/probadores/{id}`, `DELETE /api/probadores/{id}`, `PATCH /api/probadores/{id}/ocupar`, `PATCH /api/probadores/{id}/liberar`, `PATCH /api/probadores/{id}/estado` |
| Registros de ocupación | `GET /api/registros`, `GET /api/registros/{id}`, `GET /api/registros/sede/{sedeId}`, `GET /api/registros/sede/{sedeId}/probador/{numero}`, `GET /api/registros/sede/{sedeId}/prenda-olvidada`, `GET /api/registros/sede/{sedeId}/fechas`, `PUT /api/registros/{id}` |
| Reportes de prenda | `GET /api/reportes-prenda`, `GET /api/reportes-prenda/{id}`, `GET /api/reportes-prenda/probador/{probadorId}`, `GET /api/reportes-prenda/fechas`, `POST /api/reportes-prenda`, `PUT /api/reportes-prenda/{id}`, `DELETE /api/reportes-prenda/{id}` |
| Fotos | `POST /api/fotos` (multipart), `GET /api/fotos/{nombreArchivo}` |
| Usuarios | `GET /api/users`, `GET /api/users/{id}`, `POST /api/users`, `PUT /api/users/{id}`, `DELETE /api/users/{id}`, `GET /api/users/{id}/sedes`, `PUT /api/users/{id}/sedes` |
| Tipos de usuario | `GET /api/tipos-usuario`, `GET /api/tipos-usuario/{id}`, `POST /api/tipos-usuario`, `PUT /api/tipos-usuario/{id}`, `DELETE /api/tipos-usuario/{id}` |

## Cómo ejecutar

1. Abrir **Laragon** e iniciar MySQL.
2. Ejecutar el script `database/rinconsur_db.sql` del proyecto backend (no borra datos existentes). Usuarios de prueba: `admin@rinconsur.cl` y `maria@rinconsur.cl`.
3. Ejecutar el backend (ver su README). Queda en el puerto 8080.
4. Abrir este proyecto en Android Studio y esperar el Gradle Sync.
5. Presionar **Run** con el emulador encendido. La app se conecta al backend en `http://10.0.2.2:8080/` (dirección con la que el emulador llega al PC).
6. Para que un usuario de tipo Personal vea probadores, un administrador debe asignarle sedes en **Usuarios → editar** (María ya trae la sede 2 con el script).

**Celular físico:** cambiar `BASE_URL` en `Retrofit/RetrofitClient.kt` por la IP del PC en la red WiFi (por ejemplo `http://192.168.1.10:8080/`); el PC y el celular deben estar en la misma red.

## Pruebas unitarias (Kotest + MockK)

Las pruebas no usan servidor ni base de datos reales: los repositorios, Retrofit y Room se simulan con MockK.

| Prueba | Qué comprueba |
|---|---|
| `viewmodels/SedeViewModelTest` | Nombre inválido, tiempo de alerta fuera de rango y sede con registros (409). |
| `viewmodels/LoginViewModelTest` | Campos vacíos, login correcto, credenciales inválidas (401), sin conexión, entrada con usuario de prueba sin conexión y cerrar sesión. |
| `viewmodels/ProbadorViewModelTest` | Máximo 4 prendas, ocupar, probador no libre (409), prenda olvidada y número repetido. |
| `viewmodels/ReporteViewModelTest` | Foto que no se pudo subir, foto ya subida, reporte inexistente y aviso sin conexión. |
| `viewmodels/UserViewModelTest` | Nombre inválido, crear con sedes, deshacer si fallan las sedes y email repetido. |
| `viewmodels/TipoUsuarioViewModelTest` | Tipo con símbolos, crear tipo, tipo repetido y protección del Administrador. |
| `viewmodels/HistorialViewModelTest` | Sin sesión no hay datos; el administrador ve todo y el personal solo sus sedes. |
| `viewmodels/EstadisticasViewModelTest` | Usos, total, promedio y distribución de prendas por sede. |
| `viewmodels/ClimaViewModelTest` | API externa: traducción del código de clima, respuesta correcta y sin conexión. |
| `viewmodels/ValidacionesTest` | Regla de solo letras y un espacio entre palabras. |
| `repository/SedeRepositoryTest` | Al refrescar, la lista del servidor se guarda en Room. |
| `repository/ProbadorRepositoryTest` | Error del servidor no toca Room, uso de Room sin conexión, ocupar, error 409 y operaciones sin conexión (ocupar, regla de probador no libre, liberar con historial). |
| `repository/ReporteRepositoryTest` | Subida de fotos (archivo inexistente y existente), actualización de Room al eliminar y reporte guardado sin conexión. |
| `repository/RegistroRepositoryTest` | Sin conexión Room queda igual; editar un registro actualiza Room. |
| `repository/UserRepositoryTest` | La contraseña no se guarda en Room; sedes asignadas aceptadas y rechazadas. |
| `repository/TipoUsuarioRepositoryTest` | Crear actualiza Room; un 409 no modifica Room. |

- Android Studio: clic derecho en `app/src/test` → **Run Tests** (con **Run Tests with Coverage** se ve el porcentaje de cobertura).
- Terminal: `./gradlew testDebugUnitTest`

El backend tiene sus propias pruebas de controllers y services (ver README del backend).

## APK firmada

La aplicación se compila en la variante Release y se firma con la llave `Probadores_RinconSur.jks`.

- APK: Probadores_RinconSur.apk
- Archivo de firma: Probadores_RinconSur.jks
- Alias: rinconsur
- Algoritmo: RSA de 2048 bits
- Esquema de firma: APK Signature Scheme v2
- Verificación mediante apksigner: exitosa.

Se desactivó la optimización de Release para solucionar un problema de compatibilidad durante la inicialización de Room.

### Configuración de la firma (reproducible)

La firma está configurada en `app/build.gradle.kts` (`signingConfigs`) y lee los datos desde el archivo `keystore.properties`, que **no se sube a GitHub** porque contiene las contraseñas.

Para generar el APK firmado:

1. Copiar `Probadores_RinconSur.jks` en la raíz del proyecto (junto a `settings.gradle.kts`).
2. Copiar `keystore.properties.example` con el nombre `keystore.properties` y completar las contraseñas:

```properties
storeFile=Probadores_RinconSur.jks
storePassword=...
keyAlias=rinconsur
keyPassword=...
```

3. Ejecutar `./gradlew assembleRelease` (o en Android Studio: **Build → Generate App Bundles or APKs → Generate APKs** con la variante release).
4. El APK firmado queda en `app/build/outputs/apk/release/app-release.apk`.

Si `keystore.properties` no existe, el proyecto igual compila (sin firmar el Release), así cualquiera puede abrirlo.

### Pruebas de ejecución del APK Release

- Instalación y apertura correcta de la aplicación.
- Inicio de sesión mediante el microservicio.
- Consumo de la API externa Open-Meteo.
- Visualización de sedes y probadores.
- Ocupación y liberación de probadores.
- Creación de reportes con fotografías mediante CameraX.
- Persistencia de registros y reportes en MySQL.

Todas las pruebas funcionales realizadas sobre el APK firmado fueron exitosas.

La APK se conecta al backend en `http://10.0.2.2:8080/` (emulador). Para un celular físico ver la sección **Cómo ejecutar**.

### Evidencias de firma digital

**Verificación mediante apksigner:**

![Verificación de firma digital](docs/verificacion_firma_apk.png)

**Archivos APK y JKS generados:**

![Archivos de entrega](docs/apk_y_jks.png)

El APK y el archivo JKS se entregan por separado al docente. La clave de firma y sus contraseñas no se publican en GitHub.
