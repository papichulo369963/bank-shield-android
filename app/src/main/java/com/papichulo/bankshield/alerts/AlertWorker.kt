package com.papichulo.bankshield.alerts

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.papichulo.bankshield.security.ShieldState

/**
 * Offline retry worker that delivers queued Telegram alerts when internet connectivity returns.
 */
class AlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        ShieldState.init(applicationContext)
        val message = inputData.getString(KEY_MESSAGE) ?: return Result.failure()
        val snap = ShieldState.snapshot.value
        if (snap.telegramBotToken.isBlank() || snap.telegramChatId.isBlank()) {
            return Result.failure()
        }
        val sent = TelegramNotifier.sendBlocking(snap.telegramBotToken, snap.telegramChatId, message)
        return if (sent) Result.success() else Result.retry()
    }

    companion object {
        const val KEY_MESSAGE = "telegram_message"
    }
}
