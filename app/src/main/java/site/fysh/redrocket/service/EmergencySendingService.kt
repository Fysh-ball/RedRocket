package site.fysh.redrocket.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.model.SendState
import site.fysh.redrocket.queue.MessageStatus
import site.fysh.redrocket.queue.QueueStatus
import kotlinx.coroutines.*
import site.fysh.redrocket.utils.AppLogger

class EmergencySendingService : Service() {

    private val TAG = "EmergencySendingService"
    private var serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    @Volatile private var processingJob: Job? = null
    @Volatile private var notificationJob: Job? = null

    /** True if Android refused foreground priority, so sending can be cut off at any time. */
    @Volatile private var foregroundRefused = false

    /** Newest startId delivered - see stopSelfResult() use in processQueue(). */
    @Volatile private var latestStartId = 0

    companion object {
        private const val CHANNEL_ID = "emergency_sending_channel"
        const val ACTION_STOP = "site.fysh.redrocket.STOP_SENDING"
        private const val NOTIFICATION_ID = 1
        private const val REFUSED_NOTIFICATION_ID = NOTIFICATION_ID + 2
        private const val EXPIRED_NOTIFICATION_ID = NOTIFICATION_ID + 3
        @Volatile var isRunning = false
            private set

        fun startService(context: Context) {
            Log.d("EmergencySendingService", "Requesting service start")
            val intent = Intent(context, EmergencySendingService::class.java)
            try {
                context.startForegroundService(intent)
            } catch (e: Exception) {
                // Android 12+ can refuse a foreground start from the background (no battery-optimization
                // exemption). The messages are already queued and the scenario locked, so failing quietly
                // here would mean nobody is contacted. Starting from a notification tap is always allowed.
                Log.e("EmergencySendingService", "Foreground service start refused", e)
                notifyStartRefused(context, intent)
            }
        }

        private fun notifyStartRefused(context: Context, startIntent: Intent) {
            (context.applicationContext as? EmergencyApp)?.let { app ->
                AppLogger.log(app.database, app.appScope, "send_blocked",
                    "Android blocked background sending - messages are queued. Allow unrestricted battery use for Red Rocket.")
            }
            try {
                val tapToSend = PendingIntent.getForegroundService(
                    context, 3, startIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setContentTitle("Emergency messages NOT sent yet")
                    .setContentText("Android blocked sending. Tap here to send now.")
                    .setSmallIcon(android.R.drawable.ic_dialog_alert)
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setAutoCancel(true)
                    .setContentIntent(tapToSend)
                    .build()
                context.getSystemService(NotificationManager::class.java)
                    ?.notify(REFUSED_NOTIFICATION_ID, notification)
            } catch (e: Exception) {
                Log.e("EmergencySendingService", "Could not show the send-blocked notification", e)
            }
        }

        private fun cancelStartRefused(context: Context) {
            context.getSystemService(NotificationManager::class.java)?.cancel(REFUSED_NOTIFICATION_ID)
        }

        /** Tells the user that [count] messages were found after a restart but are too old to send. */
        fun notifyExpired(context: Context, count: Int) {
            try {
                val hours = LazarusRetrySystem.RETRY_WINDOW_MS / 3_600_000L
                val text = "$count unsent message(s) from over $hours hours ago were found after a restart " +
                    "and were not sent. If you still need help, open Red Rocket and send again."
                val openApp = PendingIntent.getActivity(
                    context, 4, Intent(context, site.fysh.redrocket.ui.MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setContentTitle("Emergency messages were NOT sent")
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setSmallIcon(android.R.drawable.ic_dialog_alert)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setAutoCancel(true)
                    .setContentIntent(openApp)
                    .build()
                context.getSystemService(NotificationManager::class.java)
                    ?.notify(EXPIRED_NOTIFICATION_ID, notification)
            } catch (e: Exception) {
                Log.e("EmergencySendingService", "Could not show the expired-messages notification", e)
            }
        }

        /** Called once from EmergencyApp: receivers post to this channel before the service ever runs. */
        fun ensureChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Emergency Operations",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time status of emergency alerts and message transmission."
                setShowBadge(true)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }

        fun stopService(context: Context) {
            val intent = Intent(context, EmergencySendingService::class.java)
            context.stopService(intent)
            cancelStartRefused(context)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        ensureChannel(this)
        EmergencyWidget.pushUpdate(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must call startForeground on ALL code paths before any branching - Android 12+ requirement.
        // A RemoteServiceException crash occurs if startForeground is not called promptly.
        val notification = createNotification("Emergency Message System Active", null, null)
        latestStartId = startId
        try {
            startForeground(NOTIFICATION_ID, notification)
            foregroundRefused = false
            cancelStartRefused(this)
        } catch (e: Exception) {
            // A START_STICKY restart happens in the background, where Android 12+ may refuse this, and
            // Android 15+ refuses it after a reboot without a battery-optimization exemption.
            // Keep going: sending without foreground priority beats crashing with messages queued.
            // processQueue() offers the user a notification to tap in case Android cuts it off.
            foregroundRefused = true
            Log.e(TAG, "startForeground refused - continuing without foreground priority", e)
        }

        // On START_STICKY restart after process death, onDestroy() was called which cancelled
        // serviceScope. Launching on a cancelled scope throws JobCancellationException silently,
        // so recreate the scope before doing any work.
        if (!serviceScope.isActive) {
            serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
            processingJob = null
            notificationJob = null
        }

        if (intent?.action == ACTION_STOP) {
            Log.i(TAG, "Stop action received via notification")
            val app = application as EmergencyApp
            serviceScope.launch {
                app.queueManager.clearQueue()
                cancelStartRefused(this@EmergencySendingService)
                stopSelfResult(startId)  // a newer send that arrived meanwhile keeps the service alive
            }
            return START_NOT_STICKY
        }

        Log.i(TAG, "onStartCommand: service starting, action=${intent?.action}")
        val app = application as EmergencyApp

        // Log queue state asynchronously to avoid blocking the main thread
        serviceScope.launch {
            val queueSize = app.queueManager.getDetailedStatus()
            Log.i(TAG, "onStartCommand: queue on start - primary=${queueSize.primarySize} retry=${queueSize.retrySize} total=${queueSize.totalEnqueued}")
        }

        if (notificationJob?.isActive != true) {
            notificationJob = serviceScope.launch {
                app.queueManager.queueStatusFlow.collect { status ->
                    val state = app.adaptiveController.currentState.value

                    Log.d(
                        "AdaptiveEngine",
                        "failureCount=${status.failedCount} CurrentMode=$state " +
                            "PrimaryQ=${status.primarySize} RetryQ=${status.retrySize}"
                    )

                    val statusText = when {
                        status.totalEnqueued == 0 -> "Preparing messages…"
                        status.primarySize > 0 -> "Sending messages…"
                        status.retrySize > 0 -> "Lazarus Mode: Retrying failures…"
                        status.processed > 0 && status.remaining == 0 -> "Message delivery complete"
                        else -> "System active"
                    }

                    updateNotification(statusText, status, state)
                }
            }
        }

        if (processingJob?.isActive != true) {
            processingJob = serviceScope.launch {
                app.sendWakeLock.acquire()
                try {
                    processQueue(app)
                } finally {
                    app.sendWakeLock.release()
                }
            }
        }

        return START_STICKY
    }

    private suspend fun processQueue(app: EmergencyApp) {
        // Restore any messages persisted to Room before process death
        app.restoreUnsent()

        // Wait up to 2s for the queue to be populated (guards against start-before-enqueue race)
        var waitMs = 0
        while (waitMs < 2000) {
            val s = app.queueManager.getDetailedStatus()
            if (s.primarySize > 0 || s.retrySize > 0) break
            delay(100)
            waitMs += 100
        }
        val initStatus = app.queueManager.getDetailedStatus()
        Log.i(TAG, "processQueue starting - primary=${initStatus.primarySize} retry=${initStatus.retrySize} total=${initStatus.totalEnqueued} (waited ${waitMs}ms)")
        if (initStatus.primarySize == 0 && initStatus.retrySize == 0 && initStatus.totalEnqueued == 0) {
            Log.w(TAG, "Queue is empty after 2s wait - stopping service")
            if (stopSelfResult(latestStartId)) return
        }
        if (foregroundRefused && initStatus.remaining > 0) {
            notifyStartRefused(this, Intent(this, EmergencySendingService::class.java))
        }
        Log.d(TAG, "Starting queue processing loop")
        while (serviceScope.isActive) {
            val status = app.queueManager.getDetailedStatus()

            when {
                status.primarySize > 0 -> {
                    val task = app.queueManager.nextTask()
                    if (task == null) {
                        // Race: queue was drained between getDetailedStatus() and nextTask().
                        // Yield briefly rather than spinning at full speed.
                        delay(50)
                    } else {
                        app.queueManager.updateCurrentMessageStatus(
                            MessageStatus(task.recipient.phoneNumber, "Sending…")
                        )
                        var taskResolved = false
                        try {
                            val success = app.getActiveSmsProvider().send(task)
                            taskResolved = true
                            if (success) {
                                app.queueManager.updateCurrentMessageStatus(
                                    MessageStatus(task.recipient.phoneNumber, "Sent ✓")
                                )
                            } else {
                                app.queueManager.handleFailure(task)
                                app.queueManager.updateCurrentMessageStatus(
                                    MessageStatus(task.recipient.phoneNumber, "Failed ✗")
                                )
                            }
                        } finally {
                            // On coroutine cancellation, ensure inFlightCount decrements
                            // so the service does not loop forever waiting for remaining == 0
                            if (!taskResolved) {
                                withContext(NonCancellable) {
                                    app.queueManager.handleFailure(task)
                                }
                            }
                        }
                    }
                }

                status.retrySize > 0 -> {
                    // LazarusRetrySystem handles its own full pass-loop and blocks here
                    app.lazarusSystem.processRetryQueue()
                }

                status.totalEnqueued > 0 && status.remaining == 0 -> {
                    Log.i(TAG, "All ${status.totalEnqueued} messages processed. Service stopping.")
                    app.queueManager.updateCurrentMessageStatus(null)
                    cancelStartRefused(this)

                    // False when another start arrived after this batch was counted. Stopping anyway
                    // would destroy the service under the new messages.
                    if (!stopSelfResult(latestStartId)) {
                        delay(100)
                        continue
                    }

                    // Fire a separate completion notification so the user is notified even when backgrounded
                    val completionText = "${status.successCount} delivered, ${status.failedCount} failed"
                    val openPi = PendingIntent.getActivity(
                        this, 2,  // distinct request code — 0 = foreground open, 1 = stop action
                        Intent(this, site.fysh.redrocket.ui.MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    val completionNotif = NotificationCompat.Builder(this, CHANNEL_ID)
                        .setContentTitle("Red Rocket: Complete")
                        .setContentText(completionText)
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setAutoCancel(true)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                        .setContentIntent(openPi)
                        .build()
                    getSystemService(NotificationManager::class.java)
                        ?.notify(NOTIFICATION_ID + 1, completionNotif)

                    break
                }

                else -> {
                    delay(500)
                }
            }
        }
    }

    private fun createNotification(
        content: String,
        status: QueueStatus?,
        sendState: SendState?
    ): Notification {
        val openIntent = Intent(this, site.fysh.redrocket.ui.MainActivity::class.java)
        val openPendingIntent = PendingIntent.getActivity(this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE)

        val stopIntent = Intent(this, EmergencySendingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(this, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        val isDone = status != null && status.totalEnqueued > 0 && status.remaining == 0

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(if (isDone) "Messages Sent" else "Emergency Message System Active")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setOngoing(!isDone)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        // Only show STOP action while actively sending
        if (!isDone) {
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "STOP SENDING",
                stopPendingIntent
            )
        }

        if (status != null) {
            val total = status.totalEnqueued
            val completed = status.successCount + status.failedCount

            val stateName = when (sendState) {
                SendState.MULTI_THREADED -> "Multi-threaded"
                SendState.SEQUENTIAL -> "Sequential"
                SendState.LAZARUS -> "Lazarus Retry"
                else -> "Active"
            }

            val text = when {
                isDone -> "Complete - ${status.successCount} sent, ${status.failedCount} failed"
                total == 0 -> "Preparing messages…"
                else -> "$completed / $total  •  Mode: $stateName"
            }

            val advice = if (isDone) null else (application as EmergencyApp).lazarusSystem.batteryAdvice()
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(if (advice != null) "$text\n\n$advice" else text))
            builder.setContentText(advice ?: text)

            if (total > 0 && !isDone) {
                builder.setProgress(total, completed, false)
            }
        } else {
            builder.setContentText(content)
        }

        return builder.build()
    }

    private fun updateNotification(content: String, status: QueueStatus?, sendState: SendState?) {
        val notification = createNotification(content, status, sendState)
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification)
    }

    /** Android 15+ limits dataSync services to 6 hours a day and crashes the app if this is ignored. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.e(TAG, "Foreground service time limit reached - stopping")
        val app = application as EmergencyApp
        AppLogger.log(app.database, app.appScope, "send_blocked",
            "Android stopped sending: daily background time limit reached. Unsent messages stay queued.")
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        Log.d(TAG, "Service destroyed")
        isRunning = false
        serviceScope.cancel()
        // Clear pending SMS callbacks so SmsDeliveryReceiver doesn't hold stale lambdas
        // referencing the now-dead coroutine scope.
        val abandoned = SmsDeliveryReceiver.pendingSent.size
        if (abandoned > 0) Log.w(TAG, "Abandoned $abandoned pending SMS callbacks on destroy")
        SmsDeliveryReceiver.pendingSent.clear()
        getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        stopForeground(STOP_FOREGROUND_REMOVE)
        EmergencyWidget.pushUpdate(this)
        super.onDestroy()
    }
}
