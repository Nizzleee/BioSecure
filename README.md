# BioSecure — Sistema de Asistencia Biométrica

App Android (Kotlin + Jetpack Compose) + backend Node.js + MongoDB Atlas.
**Sin Firebase**: autenticación, base de datos, almacenamiento y mensajería son propios o de servicios genéricos (MongoDB Atlas, Cloudflare Tunnel, AWS S3 opcional).

## Estructura del proyecto

```
BioSecure/                          # App Android (Gradle)
└── app/src/main/java/com/biosecure/app/
    ├── MainActivity.kt            # Arranque: FaceTemplateStore.init, ApiConfig.init
    ├── BioSecureMessagingService.kt
    ├── data/
    │   ├── biometric/             # Reconocimiento facial on-device
    │   │   ├── FaceRecognitionManager.kt   # MobileFaceNet TFLite, embeddings 192-d
    │   │   └── FaceTemplateStore.kt        # Plantilla cifrada (AES-256-GCM)
    │   ├── location/LocationProvider.kt    # GPS/red con fallback
    │   ├── model/                 # Attendance, User, Company, Sede, Shift
    │   ├── network/               # Retrofit + ApiConfig (URL remota) + RetrofitInstance
    │   ├── prefs/                 # SessionStore (token JWT), ThemePreferences
    │   └── repository/            # Auth, User, Company, Attendance, Functions, FaceTemplate
    ├── ui/
    │   ├── navigation/NavGraph.kt
    │   ├── screens/               # login, splash, scan, history, dashboard, admin, employee, settings, confirmation
    │   ├── components/            # CameraPreview, LottieIcon, SwipeNavigation
    │   ├── theme/
    │   └── viewmodel/             # BioSecureViewModel, ScanViewModel
    ├── widget/BioSecureWidget.kt
    └── workers/                   # ShiftNotificationScheduler, ShiftReminderWorker
server/                            # Backend Node.js (http + mongoose)
├── server.js                      # API REST completa
├── start.cmd / start-public.cmd   # Arranque local / con túnel Cloudflare
└── bin/cloudflared.exe
api-url.txt                        # URL pública consumida por la app
```

## Cómo funciona

### Autenticación
- Backend propio con `scrypt` + token HMAC (JWT propio, sin Firebase Auth).
- Sesión guardada en `SharedPreferences` (`SessionStore`).
- Login con email/contraseña y "Continuar con Google" (GoogleSignIn legacy + verificación en backend con `oauth2.googleapis.com/tokeninfo`).
- Errores HTTP 4xx/5xx se convierten a HTTP 200 en OkHttp para conservar `error`/`code`.

### Reconocimiento facial (on-device, sin Firebase)
- Modelo `mobilefacenet.tflite` (112×112×3, normalización `(pixel-128)/128`, salida 192 floats).
- Comparación por **similitud coseno** (umbral 0,55).
- Plantilla cifrada localmente con AES-256-GCM (clave derivada del token+uid).
- **Respaldo cifrado en MongoDB** (`/api/me/face-template`): si se reinstala la app o cambia de celular, se recupera automáticamente al iniciar sesión.

### Asistencia
- Idempotencia por `requestId` (y por targetUid+fecha+checkIn+tipo si cambia el id).
- Salida solo con `CHECK_OUT` explícito o madrugada de turno nocturno.
- GPS real: precisión ≤ 200 m, antigüedad ≤ 10 min; fallback a señal de red.
- Turnos nocturnos cruzan medianoche.
- Geocerca por sede (radio configurable 20–500 m).

### Red y acceso desde cualquier red
- La URL del backend se resuelve en runtime desde `api-url.txt` en GitHub (3 fuentes en paralelo + caché local).
- Interceptor de OkHttp reescribe el host y reintenta si la conexión falla o recibe 502/530.
- Funciona en datos móviles y WiFi de centros (portales cautivos se detectan por health check).

### Offline
- Si no hay red, la sesión se mantiene y la app entra con los datos guardados.
- El historial y la plantilla facial se leen de caché local.

## Base de datos (MongoDB Atlas)
- BD: `biosecure`. Colecciones: `users`, `companies`, `sedes`, `shifts`, `attendances`, `notifications`, `idempotency`.
- Índices creados automáticamente al arrancar el backend.
- Fotos de perfil: data URI JPEG en `users.image` (o URL de S3 si está configurado).

## AWS S3 (opcional, para escalar)
Configurar variables de entorno en el servidor:
```
AWS_ACCESS_KEY_ID=...
AWS_SECRET_ACCESS_KEY=...
AWS_BUCKET=nombre-del-bucket
AWS_REGION=us-east-1
```
Si están presentes, las fotos de perfil se suben al bucket y se guarda la URL. Si no, se usa data URI (comportamiento actual).

## Arranque

### Backend local
```
cd server
start.cmd          # solo local (http://127.0.0.1:3001)
start-public.cmd   # local + túnel Cloudflare público
```

### App
1. Abrir en Android Studio, sincronizar Gradle.
2. Compilar: `gradlew assembleDebug`.
3. Instalar en dispositivo o emulador.

## Credenciales de prueba
- Admin: `sapm3006@gmail.com` / `sapm1234`
- Empleado: `carponcho@gmail.com` / `123456` (Carlos Moran, chef, Pizzeria)
- Empleado: `empleado@pizzeria.com` / `empleado1234`

## Cambios realizados (resumen)

### Red y acceso
- `ApiConfig.kt`: multi-fuente paralela (GitHub API, raw, jsDelivr CDN) + health check + caché local.
- `RetrofitInstance.kt`: interceptor que reescribe el host y reintenta con URL fresca.
- `MainActivity.kt`: init no bloqueante.
- `api-url.txt`: actualizado con el túnel vigente.

### Autenticación
- `AuthRepository.kt`: `checkSession()` distingue 401 de error de red.
- `BioSecureViewModel.kt`: `refreshSession()` mantiene sesión offline.

### Reconocimiento facial
- `FaceRecognitionManager.kt`: similitud coseno (0,55) + normalización.
- `FaceTemplateStore.kt`: AES-256-GCM con clave derivada del token (no Keystore); IV real del Cipher.
- `FaceTemplateRepository.kt`: sync local↔Mongo, recuperación automática.
- `MongoApi.kt` / `server.js`: endpoints `/api/me/face-template` (GET/PUT/DELETE).

### GPS y asistencia
- `LocationProvider.kt`: señal de red, 200 m, 10 min, reintentos, respaldo de proveedores.
- `server.js`: accuracy hasta 200 m.

### Escalabilidad (backend)
- Índices Mongo (email, companyId+role, uid+date, companyId+date, idempotency TTL).
- Pool de conexiones (maxPoolSize 50).
- Soporte AWS S3 para fotos de perfil (opcional por env vars).
- `storeImage()` convierte data URI a URL de S3 si está configurado.

### UI
- `ScanScreen.kt`: pantalla desplazable, sincronización facial, umbral coseno.
- `QRScreen.kt`: respaldo con uid si no hay token firmado.

## Escalabilidad para pruebas de carga (10 k usuarios)
El estado actual (túnel de PC + tier gratuito + polling 4 s) soporta ~50–100 usuarios.
Para 10 k se requiere: servidor cloud con dominio propio, Atlas M10+, cluster de Node, Redis, reducir polling a 15–30 s o WebSockets, CDN.
El amigo puede probar con MongoDB y AWS S3 (bucket) configurando las env vars; el backend subirá las imágenes al bucket automáticamente.

## Notas
- No se borró la BD `biosecure` ni las del sistema (`admin`, `config`, `local`).
- `sample_mflix` puede borrarse si se desea.
- Si se pierde `server/.face-key`, las plantillas en Mongo no se podrán descifrar y cada usuario deberá re-inscribirse.
- La plantilla facial es un vector de 192 floats; nunca se guarda ni se envía la foto.