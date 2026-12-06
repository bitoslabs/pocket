package space.bitos.pocketzap

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import space.bitos.pocketzap.core.rustbridge.PocketZapRepository

/**
 * Privacy-aware local notifications for budget threshold alerts and upcoming
 * recurring reminders. Respects `hide_balances` so lock-screen bodies never
 * expose exact amounts when privacy mode is enabled.
 */
object LocalNotificationScheduler {
    private const val CHANNEL_ID = "pocketzap_alerts"
    private const val PREFS_NAME = "pocketzap_notifications"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun checkAndNotify(context: Context) {
        val appContext = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        ensureChannel(appContext)
        scope.launch {
            val repo = PocketZapRepository()
            if (!repo.isCoreAvailable) return@launch
            val hideBalances = appContext
                .getSharedPreferences("pocketzap.ui", Context.MODE_PRIVATE)
                .getBoolean("hide_balances", false)
            val sentPrefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

            val budgets = runCatching { repo.budgets() }.getOrDefault(emptyList()).associateBy { it.id }
            val alerts = runCatching { repo.budgetAlerts() }.getOrDefault(emptyList())
            for (alert in alerts) {
                val budget = budgets[alert.budgetId] ?: continue
                val key = "budget_${alert.budgetId}_${alert.health}"
                if (sentPrefs.getBoolean(key, false)) continue
                val body = if (hideBalances) {
                    "${budget.name} has reached a spending threshold."
                } else {
                    "${budget.name} is at ${alert.percentage.roundToInt()}% of its limit."
                }
                post(appContext, key.hashCode(), "Budget Alert", body)
                sentPrefs.edit().putBoolean(key, true).apply()
            }

            val upcoming = runCatching { repo.upcomingRecurring(2) }.getOrDefault(emptyList())
            for (rule in upcoming) {
                val key = "recurring_${rule.id}_${rule.nextDue}"
                if (sentPrefs.getBoolean(key, false)) continue
                val body = if (hideBalances) {
                    "${rule.name} is due soon."
                } else {
                    "${rule.name} (${rule.amount.roundToInt()} ${rule.unit}) is due soon."
                }
                post(appContext, key.hashCode(), "Upcoming Recurring Payment", body)
                sentPrefs.edit().putBoolean(key, true).apply()
            }
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Budget & Recurring Alerts",
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        manager.createNotificationChannel(channel)
    }

    private fun post(context: Context, id: Int, title: String, body: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
