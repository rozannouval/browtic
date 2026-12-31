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

/**
 * Crash-proof Foreground Service for active downloads & background AI agents.
 * Always calls ServiceCompat.startForeground() before stopping on Android 12–17 to prevent
 * ForegroundServiceDidNotStartInTimeException, and updates live progress via NotificationManager
 * when already running instead of spamming startForegroundService().
 */
class BrowticForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        val action = intent?.action
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Browtic berjalan"
        val detail = intent?.getStringExtra(EXTRA_DETAIL) ?: "Memproses tugas…"
        val progress = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
        val indeterminate = intent?.getBooleanExtra(EXTRA_INDETERMINATE, progress < 0) ?: true
        val showStopAi = intent?.getBooleanExtra(EXTRA_SHOW_STOP_AI, false) ?: false

        val notif = buildNotification(this, title, detail, progress, indeterminate, showStopAi)

        // Always satisfy startForeground() contract FIRST so Android never throws ForegroundServiceDidNotStartInTimeException
        runCatching {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else 0
            ServiceCompat.startForeground(this, NOTIF_ID, notif, fgsType)
            startPending = false
            isServiceRunning = true
        }.onFailure {
            startPending = false
            isServiceRunning = false
            runCatching {
                getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID, notif)
            }
        }

        val shouldStopNow = when (action) {
            ACTION_STOP_AI -> {
                runCatching { onStopAiRequested?.invoke() }
                !downloadActive
            }
            ACTION_STOP_SERVICE -> true
            else -> pendingStop || (!aiActive && !downloadActive)
        }
        if (shouldStopNow) {
            pendingStop = false
            startPending = false
            isServiceRunning = false
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        startPending = false
        pendingStop = false
        isServiceRunning = false
        super.onDestroy()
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
        private var isServiceRunning = false
        @Volatile
        private var startPending = false
        @Volatile
        private var pendingStop = false
        @Volatile
        private var aiActive = false
        @Volatile
        private var downloadActive = false

        fun ensureChannels(context: Context) {
            runCatching {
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
        }

        private fun buildNotification(
            context: Context,
            title: String,
            detail: String,
            progress: Int,
            indeterminate: Boolean,
            showStopAi: Boolean
        ): Notification {
            val openIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, Main::class.java).apply {
                    if (showStopAi) putExtra("results", true)
                    else putExtra("downloads", true)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val builder = Notification.Builder(context, CHANNEL_ACTIVE)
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
                    context,
                    1,
                    Intent(context, BrowticForegroundService::class.java).setAction(ACTION_STOP_AI),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                builder.addAction(Notification.Action.Builder(null, "Hentikan", stopIntent).build())
            }

            return builder.build()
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
            val appCtx = context.applicationContext
            // If service is already active or starting, update notification directly without duplicate startForegroundService()
            pendingStop = false
            if (isServiceRunning || startPending) {
                runCatching {
                    val notif = buildNotification(appCtx, title, detail, progressPercent, indeterminate, showStopAi)
                    appCtx.getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID, notif)
                }
                return
            }

            val intent = Intent(appCtx, BrowticForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_PROGRESS, progressPercent)
                putExtra(EXTRA_INDETERMINATE, indeterminate)
                putExtra(EXTRA_SHOW_STOP_AI, showStopAi)
            }
            startPending = true
            runCatching {
                appCtx.startForegroundService(intent)
            }.onFailure {
                startPending = false
                // Safe non-crashing notification fallback if app is in background
                runCatching {
                    val notif = buildNotification(appCtx, title, detail, progressPercent, indeterminate, showStopAi)
                    appCtx.getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID, notif)
                }
            }
        }

        private fun stopIfIdle(context: Context) {
            if (!aiActive && !downloadActive) {
                val appCtx = context.applicationContext
                if (startPending && !isServiceRunning) {
                    // Defer stop until onStartCommand satisfies startForeground()!
                    pendingStop = true
                    return
                }
                runCatching {
                    if (isServiceRunning) {
                        appCtx.stopService(Intent(appCtx, BrowticForegroundService::class.java))
                    }
                    isServiceRunning = false
                    startPending = false
                    pendingStop = false
                    appCtx.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID)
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
            runCatching {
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
                nm.notify(notifId, notif)
            }
        }
    }
}
