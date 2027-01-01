package com.cyberbits.defcon.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cyberbits.defcon.MainActivity

class DefconNotifier(private val context: Context) {

    companion object {
        const val CHANNEL_DEFCON_ALERTS = "defcon_alerts"
        const val CHANNEL_NEW_ARTICLES = "new_articles"

        private const val ID_DEFCON_ALERTS = 1001
        private const val ID_NEW_ARTICLES = 1002
    }

    init { ensureChannels() }

    private fun ensureChannels() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(
            CHANNEL_DEFCON_ALERTS, "DEFCON alerts", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(
            CHANNEL_NEW_ARTICLES, "New articles", NotificationManager.IMPORTANCE_LOW))
    }

    private fun canPost(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED

    // canPost() guards POST_NOTIFICATIONS; lint can't trace the check through post().
    fun postDefconLevel(level: Int, label: String) {
        if (!canPost()) return
        post(
            channel = CHANNEL_DEFCON_ALERTS,
            id = ID_DEFCON_ALERTS,
            icon = android.R.drawable.ic_dialog_alert,
            title = "DEFCON $label",
            text = "Level $level — tap to review",
        )
    }

    fun postNewArticles(count: Int) {
        if (!canPost() || count <= 0) return
        post(
            channel = CHANNEL_NEW_ARTICLES,
            id = ID_NEW_ARTICLES,
            icon = android.R.drawable.ic_dialog_info,
            title = "Cyberbits DEFCON",
            text = "$count new article${if (count == 1) "" else "s"}",
        )
    }

    @SuppressLint("MissingPermission")
    private fun post(channel: String, id: Int, icon: Int, title: String, text: String) {
        val intent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }
}
