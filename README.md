# Bank Shield Android 🛡️

Aplicación Android (Kotlin + Jetpack Compose) diseñada para proteger apps bancarias y billeteras frente a robos por control remoto, troyanos de accesibilidad, interceptación de códigos OTP y sabotaje físico — **sin necesidad de Root ni modo MDM**, y **sin afectar el funcionamiento normal de ninguna otra aplicación**.

---

## Funciones Principales

1. **Monitor en tiempo real (`SecurityMonitorService`):**
   - **Pantallas virtuales (`VirtualDisplayDetector`):** Detecta al instante transmisión o captura de pantalla remota.
   - **Depuración USB (`AdbDetector`):** Detecta activación de ADB si no está en Modo Pausa.
   - **Accesibilidad y Superposición (`AccessibilityAuditor`):** Audita servicios de accesibilidad activos y permisos `SYSTEM_ALERT_WINDOW` fuera de tu lista blanca.
   - **Protección OTP (`OtpPermissionAuditor`):** Detecta apps de terceros con Acceso a Notificaciones o permisos `READ_SMS` / `RECEIVE_SMS`.
   - **Teclados sospechosos (`KeyboardAuditor`):** Detecta teclados no autorizados (posibles keyloggers).
   - **Control remoto conocido (`RemoteControlDetector`):** Detecta AnyDesk, TeamViewer, RustDesk, AirDroid, Vysor, etc.
   - **Vigilante de APKs (`PackageInstallReceiver`):** Alerta al instante si se instala un APK fuera de Google Play Store con permisos peligrosos, adjuntando su **SHA-256** forense y origen.
   - **Persistencia (`BootReceiver` + `HeartbeatWorker`):** Se reinicia automáticamente al encender el teléfono y verifica cada 15 min que el ahorro de batería no haya cerrado el escudo.

2. **Bloqueo automático ("Kill Switch") + Anti-Sabotaje:**
   - Si abres un banco protegido mientras hay una amenaza activa, bloquea la pantalla al instante (`DevicePolicyManager.lockNow()`).
   - Si alguien intenta entrar a desactivar el Administrador o desinstalar la app sin tu Contraseña Maestra, bloquea la pantalla y envía alerta.
   - Protección anti-tapjacking (`setHideOverlayWindows` + `filterTouchesWhenObscured`) sobre la pantalla de contraseña.

3. **Control total con Contraseña Maestra:**
   - **Pausar Escudo / Modo Desarrollo (ADB):** Pausa por 15 min, 1 hora o manual para trabajar por ADB sin bloqueos ni desinstalar la app.
   - **Liberar para Desinstalar:** Desactiva el Administrador y detiene el monitor tras verificar tu Contraseña Maestra, permitiendo desinstalar cuando quieras.
   - **Bloqueo por fuerza bruta:** Al 3er intento fallido de contraseña, bloquea el teléfono y alerta a Telegram.

4. **Alertas en tiempo real (Telegram + Cola Offline):**
   - Envía alertas instantáneas a tu Bot de Telegram (con reintento automático mediante `WorkManager` si cortan el internet) y opción de adjuntar ubicación GPS ante intrusión física.

---

## Descarga del APK (Compilado en la Nube)
Este repositorio compila automáticamente la `.apk` mediante **GitHub Actions** sin usar memoria de tu PC:
1. Ve a la pestaña **Releases** (o **Actions → Android CI & APK Build → Artifacts**) en GitHub.
2. Descarga `bank-shield.apk` (APK firmada con llave persistente desde `v1.1.2` para permitir futuras actualizaciones directas) en tu teléfono Android (Android 8.0+ / API 26+).

## Configuración Inicial en el Teléfono
1. Abre **Bank Shield** y ve a la pestaña **Clave** para crear tu **Contraseña Maestra**.
2. En la pestaña **Escudo**, concede los permisos recomendados:
   - *Administrador del dispositivo* (para bloqueo instantáneo y anti-desinstalación).
   - *Acceso de uso* (para detectar apertura de tus bancos).
   - *Sin restricción de batería* (para evitar cierres en Xiaomi/Samsung/Motorola).
3. En **Bancos**, marca tus apps bancarias y agrega tus apps confiables a la lista blanca.
4. En **Alertas**, pega el `Bot Token` (de `@BotFather`) y tu `Chat ID` de Telegram, y pulsa **Probar Alerta**.
