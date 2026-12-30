package id.browtic.mobile.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import id.browtic.mobile.Main
import id.browtic.mobile.R

class BrowticForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        when (intent?.action) {
            ACTION_STOP_AI -> {
                onStopAiRequested?.invoke()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_SERVICE -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Browtic berjalan"
                val detail = intent?.getStringExtra(EXTRA_DETAIL) ?: "Memproses tugas di latar belakang…"
                val progress = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
                val indeterminate = intent?.getBooleanExtra(EXTRA_INDETERMINATE, progress < 0) ?: true
                val showStopAi = intent?.getBooleanExtra(EXTRA_SHOW_STOP_AI, false) ?: false

                val notif = buildNotification(title, detail, progress, indeterminate, showStopAi)
                runCatching {
                    val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    } else 0
                    ServiceCompat.startForeground(this, NOTIF_ID, notif, fgsType)
                }.onFailure {
                    // Fallback gracefully to regular notification if background start is restricted
                    runCatching {
                        getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID, notif)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(
        title: String,
        detail: String,
        progress: Int,
        indeterminate: Boolean,
        showStopAi: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, Main::class.java).apply {
                if (showStopAi) putExtra("results", true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = Notification.Builder(this, CHANNEL_ACTIVE)
            .setContentTitle(title)
            .setContentText(detail)
            .setSmallIcon(R.drawable.icon)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)

        if (indeterminate) {
            builder.setProgress(100, 0, true)
        } else {
            builder.setProgress(100, progress.coerceIn(0, 100), false)
        }

        if (showStopAi) {
            val stopIntent = PendingIntent.getService(
                this,
                1,
                Intent(this, BrowticForegroundService::class.java).setAction(ACTION_STOP_AI),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.addAction(
                Notification.Action.Builder(null, "Hentikan", stopIntent).build()
            )
        }

        return builder.build()
    }

    companion object {
        const val CHANNEL_ACTIVE = "browtic_active"
        const val CHANNEL_DONE = "browtic_done"
        const val NOTIF_ID = 410
        const val DONE_NOTIF_BASE_ID = 500

        private const val ACTION_UPDATE = "id.browtic.mobile.FGS_UPDATE"
        private const val ACTION_STOP_SERVICE = "id.browtic.mobile.FGS_STOP"
        private const val ACTION_STOP_AI = "id.browtic.mobile.FGS_STOP_AI"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_DETAIL = "detail"
        private const val EXTRA_PROGRESS = "progress"
        private const val EXTRA_INDETERMINATE = "indeterminate"
        private const val EXTRA_SHOW_STOP_AI = "showStopAi"

        @Volatile
        var onStopAiRequested: (() -> Unit)? = null

        @Volatile
        private var aiActive = false
        @Volatile
        private var downloadActive = false

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ACTIVE, "Aktivitas Berjalan (AI & Unduhan)", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, "Tugas & Unduhan Selesai", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }

        fun updateAiStatus(
            context: Context,
            active: Boolean,
            title: String = "",
            detail: String = "",
            progressPercent: Int = -1
        ) {
            aiActive = active
            if (active) {
                startOrUpdate(context, title, detail, progressPercent, progressPercent < 0, showStopAi = true)
            } else {
                stopIfIdle(context)
            }
        }

        fun updateDownloadStatus(
            context: Context,
            active: Boolean,
            title: String = "",
            detail: String = "",
            progressPercent: Int = -1
        ) {
            downloadActive = active
            if (active) {
                startOrUpdate(context, title, detail, progressPercent, progressPercent < 0, showStopAi = false)
            } else {
                stopIfIdle(context)
            }
        }

        private fun startOrUpdate(
            context: Context,
            title: String,
            detail: String,
            progressPercent: Int,
            indeterminate: Boolean,
            showStopAi: Boolean
        ) {
            ensureChannels(context)
            val intent = Intent(context, BrowticForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_PROGRESS, progressPercent)
                putExtra(EXTRA_INDETERMINATE, indeterminate)
                putExtra(EXTRA_SHOW_STOP_AI, showStopAi)
            }
            runCatching {
                context.startForegroundService(intent)
            }.onFailure {
                runCatching { context.startService(intent) }
            }
        }

        private fun stopIfIdle(context: Context) {
            if (!aiActive && !downloadActive) {
                runCatching {
                    context.stopService(Intent(context, BrowticForegroundService::class.java))
                    context.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID)
                }
            }
        }

        fun postDoneNotification(
            context: Context,
            title: String,
            detail: String,
            openDownloads: Boolean = false,
            openResults: Boolean = false,
            notifId: Int = DONE_NOTIF_BASE_ID
        ) {
            ensureChannels(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= 33 && !nm.areNotificationsEnabled()) return
            val open = PendingIntent.getActivity(
                context,
                notifId,
                Intent(context, Main::class.java).apply {
                    if (openDownloads) putExtra("downloads", true)
                    if (openResults) putExtra("results", true)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notif = Notification.Builder(context, CHANNEL_DONE)
                .setContentTitle(title)
                .setContentText(detail)
                .setSmallIcon(R.drawable.icon)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            runCatching { nm.notify(notifId, notif) }
        }
    }
}
