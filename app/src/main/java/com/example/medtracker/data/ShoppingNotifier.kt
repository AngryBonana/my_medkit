package com.example.medtracker.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.medtracker.MainActivity
import com.example.medtracker.R

/** Уведомление со списком того, что нужно заказать в магазине. */
object ShoppingNotifier {
    private const val CHANNEL_ID = "shopping_list"
    private const val NOTIFICATION_ID = 1001

    fun canNotify(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** @return true, если уведомление показано; false, если уведомления запрещены или список пуст. */
    @SuppressLint("MissingPermission") // разрешение проверяется в canNotify()
    fun show(context: Context, lines: List<CartLine>): Boolean {
        if (lines.isEmpty() || !canNotify(context)) return false

        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName("Список покупок")
                .build()
        )

        val total = lines.sumOf { it.quantity }
        val body = lines.joinToString("\n") { "• ${it.name} — ${it.quantity} шт." }
        val openApp = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Нужно заказать в «Горздрав»")
            .setContentText("Позиций: ${lines.size}, всего: $total шт.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)) // раскрывается в полный список
            .setContentIntent(openApp)
            .setAutoCancel(false) // список остаётся, пока вы оформляете заказ
            .setOnlyAlertOnce(true)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
        return true
    }
}
