# Bank Shield Android — Especificación de Diseño (MVP)

**Fecha:** 2026-12-15  
**Cuenta GitHub:** `papichulo369963` (`bank-shield-android`)  
**Modalidad:** App Android estándar (sin Root, sin MDM / Device Owner).

## Objetivo
Proteger el acceso a aplicaciones bancarias frente a robos por control remoto, troyanos de accesibilidad, robo de OTP y manipulación física, sin interferir con el uso normal de otras aplicaciones ni bloquear el flujo de desarrollo por ADB cuando el usuario lo autorice con su Contraseña Maestra.

## Pilares de Seguridad
1. **Control por Contraseña Maestra (`PasswordManager` + `PasswordHasher`):**
   - Hash PBKDF2WithHmacSHA256 (`100,000` iteraciones, salt de 16 bytes) almacenado en `EncryptedSharedPreferences`.
   - Al **3er intento fallido**, bloquea la pantalla al instante (`DevicePolicyManager.lockNow()`) y dispara alerta con enlace GPS (si está habilitado).
   - **Modo Pausa / Desarrollo (ADB):** permite pausar por 15 min, 1 h o manual con Contraseña Maestra.
   - **Liberar para Desinstalar:** desactiva `DeviceAdmin` y detiene la vigilancia únicamente tras validar la Contraseña Maestra.
   - **Anti-Tapjacking:** `filterTouchesWhenObscured = true` y `setHideOverlayWindows(true)` en API 31+.

2. **Sensores en Tiempo Real (`SecurityMonitorService`):**
   - `VirtualDisplayDetector`: `DisplayManager.DisplayListener` para pantallas virtuales activas.
   - `AdbDetector`: `ContentObserver` sobre `Settings.Global.ADB_ENABLED`.
   - `AccessibilityAuditor`: `AccessibilityManager` + `AppOpsManager` (`SYSTEM_ALERT_WINDOW`).
   - `OtpPermissionAuditor`: `NotificationListener` activos + permisos `READ_SMS`/`RECEIVE_SMS` fuera de lista blanca.
   - `KeyboardAuditor`: `InputMethodManager` para teclados de terceros fuera de lista blanca.
   - `RemoteControlDetector`: detección de herramientas remotas conocidas (AnyDesk, TeamViewer, RustDesk, AirDroid, Vysor, etc.).
   - `PackageInstallReceiver`: `ACTION_PACKAGE_ADDED` con verificación de origen (`getInstallSourceInfo`) y permisos peligrosos.
   - `ForegroundAppDetector`: `UsageEvents` para apps bancarias y subpantallas exactas de desinstalación/admin (`DeviceAdminAdd`, `InstalledAppDetails`), sin afectar Ajustes normales.
   - `BootReceiver` + `HeartbeatWorker` (`WorkManager` c/15 min) contra reinicios y cierres por ahorro de batería.

3. **Forense y Alertas (`ForensicCollector` + `TelegramNotifier` + `AlertWorker`):**
   - Cálculo de `SHA-256` del `.apk` sospechoso y origen de instalación.
   - Ubicación GPS opcional en intrusión física / 3er fallo de contraseña.
   - Envío asíncrono a Telegram Bot con cola offline en `WorkManager` (`NetworkType.CONNECTED`).

4. **Compilación en la Nube:**
   - GitHub Actions (`ubuntu-latest`, Java 17, Gradle 8.10.2) ejecuta `testDebugUnitTest` y `assembleDebug`, publica el `.apk` en Artifacts y Releases.
