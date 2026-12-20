package com.junkfood.seal.util

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE
import com.junkfood.seal.App.Companion.context
import com.junkfood.seal.NotificationActionReceiver
import com.junkfood.seal.NotificationActionReceiver.Companion.ACTION_CANCEL_TASK
import com.junkfood.seal.NotificationActionReceiver.Companion.ACTION_KEY
import com.junkfood.seal.NotificationActionReceiver.Companion.ACTION_RETRY_TASK
import com.junkfood.seal.NotificationActionReceiver.Companion.NOTIFICATION_ID_KEY
import com.junkfood.seal.NotificationActionReceiver.Companion.TASK_ID_KEY
import com.junkfood.seal.R
import com.junkfood.seal.util.PreferenceUtil.getBoolean

private const val TAG = "NotificationUtil"

@SuppressLint("StaticFieldLeak")
object NotificationUtil {
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private const val PROGRESS_MAX = 100
    private const val PROGRESS_INITIAL = 0
    private const val CHANNEL_ID = "dnload_download_notification"
    private const val SERVICE_CHANNEL_ID = "dnload_download_service"
    private const val NOTIFICATION_GROUP_ID = "dnload.download.notification"
    private const val GROUP_KEY_DOWNLOADS = "com.dnload.app.DOWNLOAD_GROUP"
    private const val DEFAULT_NOTIFICATION_ID = 100
    const val SERVICE_NOTIFICATION_ID = 123
    private lateinit var serviceNotification: Notification

    @RequiresApi(Build.VERSION_CODES.O)
    fun createNotificationChannel() {
        val name = "Dnload Downloads"
        val descriptionText = "Show download progress and completion"
        val importance = NotificationManager.IMPORTANCE_LOW
        val channelGroup = NotificationChannelGroup(NOTIFICATION_GROUP_ID, "Dnload")
        val channel =
            NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                group = NOTIFICATION_GROUP_ID
                setSound(null, null)
                enableVibration(false)
            }
        val serviceChannel =
            NotificationChannel(SERVICE_CHANNEL_ID, "Dnload Background Service", importance).apply {
                description = "Background download service"
                group = NOTIFICATION_GROUP_ID
                setSound(null, null)
                enableVibration(false)
            }
        notificationManager.createNotificationChannelGroup(channelGroup)
        notificationManager.createNotificationChannel(channel)
        notificationManager.createNotificationChannel(serviceChannel)
    }

    fun notifyProgress(
        title: String,
        notificationId: Int = DEFAULT_NOTIFICATION_ID,
        progress: Int = PROGRESS_INITIAL,
        taskId: String? = null,
        text: String? = null,
        isIndeterminate: Boolean = progress < 0,
    ) {
        if (!NOTIFICATION.getBoolean() || !areNotificationsEnabled()) return
        val cancelPendingIntent =
            taskId?.let {
                Intent(context.applicationContext, NotificationActionReceiver::class.java)
                    .putExtra(TASK_ID_KEY, taskId)
                    .putExtra(NOTIFICATION_ID_KEY, notificationId)
                    .putExtra(ACTION_KEY, ACTION_CANCEL_TASK)
                    .run {
                        PendingIntent.getBroadcast(
                            context.applicationContext,
                            notificationId,
                            this,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                    }
            }

        val clampedProgress = progress.coerceIn(0, 99)
        val statusLine = text?.takeIf { it.isNotBlank() } ?: "Downloading…"

        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dnload)
            .setSubText("Dnload")
            .setContentTitle(title)
            .setContentText(statusLine)
            .setProgress(PROGRESS_MAX, clampedProgress, isIndeterminate)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setGroup(GROUP_KEY_DOWNLOADS)
            .setStyle(NotificationCompat.BigTextStyle().bigText(statusLine))
            .run {
                cancelPendingIntent?.let {
                    addAction(R.drawable.outline_cancel_24, context.getString(R.string.cancel), it)
                }
                notificationManager.notify(notificationId, build())
            }
    }

    fun finishNotification(
        notificationId: Int = DEFAULT_NOTIFICATION_ID,
        title: String? = null,
        text: String? = null,
        intent: PendingIntent? = null,
    ) {
        Log.d(TAG, "finishNotification: $title")
        notificationManager.cancel(notificationId)
        if (!NOTIFICATION.getBoolean() || !areNotificationsEnabled()) return

        val builder =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_dnload)
                .setSubText("Dnload")
                .setContentText(text ?: "Complete · Tap to open")
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setOnlyAlertOnce(true)
                .setGroup(GROUP_KEY_DOWNLOADS)
                .setAutoCancel(true)
        title?.let { builder.setContentTitle(it) }
        intent?.let { builder.setContentIntent(it) }
        notificationManager.notify(notificationId, builder.build())
    }

    fun finishNotificationForCustomCommands(
        notificationId: Int = DEFAULT_NOTIFICATION_ID,
        title: String? = null,
        text: String? = null,
    ) {
        if (!NOTIFICATION.getBoolean() || !areNotificationsEnabled()) return
        val builder =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_dnload)
                .setSubText("Dnload")
                .setContentText(text)
                .setProgress(0, 0, false)
                .setAutoCancel(true)
                .setOngoing(false)
                .setStyle(null)
        title?.let { builder.setContentTitle(it) }
        notificationManager.notify(notificationId, builder.build())
    }

    fun makeServiceNotification(intent: PendingIntent, text: String? = null): Notification {
        serviceNotification =
            NotificationCompat.Builder(context, SERVICE_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_dnload)
                .setSubText("Dnload")
                .setContentTitle("Dnload")
                .setContentText(text ?: "Active background download")
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(intent)
                .setForegroundServiceBehavior(FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        return serviceNotification
    }

    fun updateServiceNotificationForPlaylist(index: Int, itemCount: Int) {
        if (!::serviceNotification.isInitialized) return
        serviceNotification =
            NotificationCompat.Builder(context, serviceNotification)
                .setContentTitle("Dnload ($index/$itemCount)")
                .build()
        notificationManager.notify(SERVICE_NOTIFICATION_ID, serviceNotification)
    }

    fun cancelNotification(notificationId: Int) {
        notificationManager.cancel(notificationId)
    }

    fun notifyError(
        title: String,
        textId: Int = R.string.download_error_msg,
        notificationId: Int,
        report: String,
        taskId: String? = null,
        userFriendlyError: String? = null,
        canRetry: Boolean = false,
    ) {
        if (!NOTIFICATION.getBoolean() || !areNotificationsEnabled()) return

        val message =
            userFriendlyError?.takeIf { it.isNotBlank() } ?: context.getString(textId)

        val builder =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_dnload)
                .setSubText("Dnload")
                .setContentTitle(title.ifBlank { "Download failed" })
                .setContentText("Failed · $message")
                .setProgress(0, 0, false)
                .setOngoing(false)
                .setAutoCancel(true)
                .setGroup(GROUP_KEY_DOWNLOADS)

        if (canRetry && !taskId.isNullOrBlank()) {
            val retryIntent =
                Intent(context.applicationContext, NotificationActionReceiver::class.java)
                    .putExtra(TASK_ID_KEY, taskId)
                    .putExtra(NOTIFICATION_ID_KEY, notificationId)
                    .putExtra(ACTION_KEY, ACTION_RETRY_TASK)
            val retryPendingIntent =
                PendingIntent.getBroadcast(
                    context.applicationContext,
                    notificationId + 10000,
                    retryIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            builder.addAction(
                0,
                context.getString(R.string.restart),
                retryPendingIntent,
            )
        }

        notificationManager.cancel(notificationId)
        notificationManager.notify(notificationId, builder.build())
    }

    fun makeNotificationForCustomCommand(
        notificationId: Int,
        taskId: String,
        progress: Int,
        text: String? = null,
        templateName: String,
        taskUrl: String,
    ) {
        if (!NOTIFICATION.getBoolean() || !areNotificationsEnabled()) return

        val intent =
            Intent(context.applicationContext, NotificationActionReceiver::class.java)
                .putExtra(TASK_ID_KEY, taskId)
                .putExtra(NOTIFICATION_ID_KEY, notificationId)
                .putExtra(ACTION_KEY, ACTION_CANCEL_TASK)

        val pendingIntent =
            PendingIntent.getBroadcast(
                context.applicationContext,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dnload)
            .setSubText("Dnload")
            .setContentTitle(templateName)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(PROGRESS_MAX, progress.coerceIn(0, 99), progress < 0)
            .addAction(
                R.drawable.outline_cancel_24,
                context.getString(R.string.cancel),
                pendingIntent,
            )
            .run { notificationManager.notify(notificationId, build()) }
    }

    fun cancelAllNotifications() {
        notificationManager.cancelAll()
    }

    fun areNotificationsEnabled(): Boolean {
        return if (Build.VERSION.SDK_INT <= 24) true
        else notificationManager.areNotificationsEnabled()
    }
}
