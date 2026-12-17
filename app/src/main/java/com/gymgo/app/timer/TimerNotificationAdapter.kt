package com.gymgo.app.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import com.gymgo.app.MainActivity
import com.gymgo.app.R
import com.gymgo.app.domain.DateUtils

interface TimerNotificationAdapter {
    fun ensureChannels()
    fun canPostPromoted(): Boolean
    fun buildOngoingNotification(
        snapshot: ActiveTimerSnapshot,
        includeShortCriticalText: Boolean = true
    ): Notification
    fun buildFinishedNotification(
        label: String,
        mode: TimerMode,
        soundEnabled: Boolean = true,
        vibrateEnabled: Boolean = true,
        suppressChannelAlert: Boolean = false
    ): Notification
}

class DefaultTimerNotificationAdapter(
    private val context: Context
) : TimerNotificationAdapter {

    private val notificationManager: NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    companion object {
        const val CHANNEL_ONGOING_ID = "gymgo_timer_ongoing_v2"
        private val LEGACY_ONGOING_IDS = listOf("gymgo_timer_ongoing")
        private val LEGACY_FINISHED_IDS = listOf(
            "gymgo_timer_finished",
            "gymgo_timer_done_sv_v2",
            "gymgo_timer_done_s_v2",
            "gymgo_timer_done_v_v2",
            "gymgo_timer_done_silent_v2"
        )
        const val CHANNEL_DONE_SV = "gymgo_timer_done_sv_v3"
        const val CHANNEL_DONE_S = "gymgo_timer_done_s_v3"
        const val CHANNEL_DONE_V = "gymgo_timer_done_v_v3"
        const val CHANNEL_DONE_SILENT = "gymgo_timer_done_silent_v3"
        const val ONGOING_NOTIFICATION_ID = 1001
        const val FINISHED_NOTIFICATION_ID = 1002

        val VIBRATION_PATTERN = longArrayOf(0L, 320L, 140L, 320L, 140L, 480L)
    }

    override fun ensureChannels() {
        // Remove legacy high-importance ongoing channel so IMPORTANCE_DEFAULT takes effect
        // (avoids Xiaomi/HyperOS heads-up & AOD popups on updates while staying eligible for Live Updates).
        LEGACY_ONGOING_IDS.forEach { legacyId ->
            runCatching { notificationManager.deleteNotificationChannel(legacyId) }
        }

        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING_ID,
            "训练倒计时",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "显示组间休息或有氧实时倒计时"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        // Remove legacy channels so updated USAGE_ALARM attributes take effect without duplicates
        LEGACY_FINISHED_IDS.forEach { legacyId ->
            runCatching { notificationManager.deleteNotificationChannel(legacyId) }
        }

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        fun makeDoneChannel(id: String, name: String, sound: Boolean, vibrate: Boolean): NotificationChannel {
            return NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                description = "倒计时结束时的闹钟流提醒（息屏/后台更可靠）"
                if (sound && soundUri != null) {
                    setSound(soundUri, audioAttrs)
                } else {
                    setSound(null, null)
                }
                enableVibration(vibrate)
                if (vibrate) {
                    vibrationPattern = VIBRATION_PATTERN
                }
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        }

        notificationManager.createNotificationChannel(ongoingChannel)
        notificationManager.createNotificationChannel(makeDoneChannel(CHANNEL_DONE_SV, "倒计时结束（响铃+震动）", true, true))
        notificationManager.createNotificationChannel(makeDoneChannel(CHANNEL_DONE_S, "倒计时结束（仅响铃）", true, false))
        notificationManager.createNotificationChannel(makeDoneChannel(CHANNEL_DONE_V, "倒计时结束（仅震动）", false, true))
        notificationManager.createNotificationChannel(makeDoneChannel(CHANNEL_DONE_SILENT, "倒计时结束（静音）", false, false))
    }

    override fun canPostPromoted(): Boolean {
        return if (Build.VERSION.SDK_INT >= 36) {
            runCatching { notificationManager.canPostPromotedNotifications() }.getOrDefault(false)
        } else {
            false
        }
    }

    override fun buildOngoingNotification(
        snapshot: ActiveTimerSnapshot,
        includeShortCriticalText: Boolean
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val plus15Intent = PendingIntent.getService(
            context,
            1,
            Intent(context, WorkoutTimerService::class.java).apply {
                action = WorkoutTimerService.ACTION_ADJUST
                putExtra(WorkoutTimerService.EXTRA_DELTA_MS, 15_000L)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            context,
            2,
            Intent(context, WorkoutTimerService::class.java).apply {
                action = WorkoutTimerService.ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val remainingSec = ((snapshot.remainingMs() + 999L) / 1000L).toInt()
        val timeChip = DateUtils.formatDurationMmSs(remainingSec)
        val title = when (snapshot.mode) {
            TimerMode.REST -> "组间休息"
            TimerMode.CARDIO -> "有氧计时"
        }
        val body = snapshot.label.ifBlank { "点击返回 GymGo" }

        // Android 16/17 (API 36+) native Live Updates path (NO RemoteViews allowed).
        // Some OEMs (e.g., HyperOS) ignore setUsesChronometer(true) in the collapsed Super Island
        // pill unless shortCriticalText is provided, while AOSP/Pixel render the live chronometer
        // natively when shortCriticalText is omitted. Caller selects via [includeShortCriticalText]
        // based on user's LiveUpdatePillMode and current screen/lock state.
        if (Build.VERSION.SDK_INT >= 36) {
            val builder = Notification.Builder(context, CHANNEL_ONGOING_ID)
                .setSmallIcon(R.drawable.ic_timer_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(openAppIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_STOPWATCH)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(snapshot.endWallClockMillis)
                .setShowWhen(true)
                .addAction(Notification.Action.Builder(null, "+15秒", plus15Intent).build())
                .addAction(Notification.Action.Builder(null, "结束", stopIntent).build())

            if (includeShortCriticalText) {
                builder.setShortCriticalText(timeChip)
            }

            if (canPostPromoted()) {
                // Android 16 (API 36) reads "android.requestPromotedOngoing"; Android 17 (API 37) also exposes setRequestPromotedOngoing(Boolean)
                builder.addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
                runCatching {
                    Notification.Builder::class.java
                        .getMethod("setRequestPromotedOngoing", Boolean::class.javaPrimitiveType)
                        .invoke(builder, true)
                }
            }
            return builder.build()
        }

        // Fallback high-priority ongoing countdown notification for API 26-35
        return NotificationCompat.Builder(context, CHANNEL_ONGOING_ID)
            .setSmallIcon(R.drawable.ic_timer_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(snapshot.endWallClockMillis)
            .setShowWhen(true)
            .addAction(0, "+15秒", plus15Intent)
            .addAction(0, "结束", stopIntent)
            .build()
    }

    override fun buildFinishedNotification(
        label: String,
        mode: TimerMode,
        soundEnabled: Boolean,
        vibrateEnabled: Boolean,
        suppressChannelAlert: Boolean
    ): Notification {
        ensureChannels()
        val channelId = when {
            soundEnabled && vibrateEnabled -> CHANNEL_DONE_SV
            soundEnabled -> CHANNEL_DONE_S
            vibrateEnabled -> CHANNEL_DONE_V
            else -> CHANNEL_DONE_SILENT
        }
        val openAppIntent = PendingIntent.getActivity(
            context,
            3,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when (mode) {
            TimerMode.REST -> "休息结束，准备下一组"
            TimerMode.CARDIO -> "有氧倒计时完成"
        }
        val text = when (mode) {
            TimerMode.REST -> label
            TimerMode.CARDIO -> "$label 已自动记录完成"
        }

        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_timer_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .setSilent(suppressChannelAlert)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }
}
