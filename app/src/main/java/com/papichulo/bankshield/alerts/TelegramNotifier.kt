package com.papichulo.bankshield.alerts

import android.content.Context
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.papichulo.bankshield.forensics.ForensicCollector
import com.papichulo.bankshield.security.ShieldState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Dispatches real-time Telegram alerts asynchronously, with WorkManager offline queueing.
 */
object TelegramNotifier {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    fun alertAndRecord(
        context: Context,
        severity: String,
        title: String,
        details: String,
        includeGpsIfEnabled: Boolean = false
    ) {
        val appCtx = context.applicationContext
        ShieldState.init(appCtx)
        IncidentRepository.init(appCtx)

        val snap = ShieldState.snapshot.value
        val gpsLine = if (includeGpsIfEnabled && snap.gpsOnIntrusionEnabled) {
            ForensicCollector.getLastKnownLocationLink(appCtx)?.let { "\n📍 GPS del dispositivo: $it" }.orEmpty()
        } else {
            ""
        }

        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val fullDetails = "$details$gpsLine"
        IncidentRepository.record(severity, title, fullDetails)

        if (snap.telegramBotToken.isBlank() || snap.telegramChatId.isBlank()) {
            return
        }

        val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}"
        val formatted = buildString {
            append("🛡️ BANK SHIELD [").append(severity).append("]\n")
            append("📌 ").append(title).append('\n')
            append("📱 Dispositivo: ").append(deviceLabel).append('\n')
            append("🕒 Hora: ").append(timestamp).append('\n')
            append("📝 Detalle:\n").append(fullDetails)
        }

        scope.launch {
            val ok = sendBlocking(snap.telegramBotToken, snap.telegramChatId, formatted)
            if (!ok) {
                enqueueOfflineRetry(appCtx, formatted)
            }
        }
    }

    suspend fun sendTestMessage(botToken: String, chatId: String): Boolean {
        val msg = "🛡️ BANK SHIELD: Prueba de alerta en tiempo real exitosa en ${Build.MANUFACTURER} ${Build.MODEL}."
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            sendBlocking(botToken.trim(), chatId.trim(), msg)
        }
    }

    fun sendBlocking(botToken: String, chatId: String, message: String): Boolean {
        if (botToken.isBlank() || chatId.isBlank()) return false
        return try {
            val url = "https://api.telegram.org/bot$botToken/sendMessage"
            val body = FormBody.Builder()
                .add("chat_id", chatId)
                .add("text", message)
                .build()
            val request = Request.Builder().url(url).post(body).build()
            client.newCall(request).execute().use { response ->
                response.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun enqueueOfflineRetry(context: Context, message: String) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<AlertWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(AlertWorker.KEY_MESSAGE to message))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }
}
