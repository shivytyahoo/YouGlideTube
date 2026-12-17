package io.github.shivytyahoo.glidetube.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.shivytyahoo.glidetube.data.local.LocalDataManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val type = intent.getStringExtra("type") ?: return
        // Preference reads are DataStore IO; goAsync keeps the process alive for them
        // instead of blocking the main thread in runBlocking.
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (type) {
                    "bedtime" -> {
                        NotificationHelper.showReminderNotification(
                            appContext,
                            "It's bedtime! 😴",
                            "Time to wind down based on your schedule.",
                        )
                        // One-shot by construction: re-arm tomorrow's alarm while still enabled.
                        runCatching {
                            val data = LocalDataManager(appContext)
                            if (data.bedtimeReminder.first()) {
                                ReminderManager.scheduleBedtimeReminder(
                                    appContext,
                                    data.bedtimeStartHour.first(),
                                    data.bedtimeStartMinute.first(),
                                )
                            }
                        }
                    }

                    "break" -> {
                        // Break reminders stay quiet inside the sleep window: the wake-up
                        // time ends it, so it is a real boundary and not just a label. The
                        // chain still re-arms below, so reminders resume after wake-up.
                        val inSleepWindow =
                            runCatching {
                                val data = LocalDataManager(appContext)
                                if (!data.bedtimeReminder.first()) {
                                    false
                                } else {
                                    val now = java.util.Calendar.getInstance()
                                    ReminderManager.isInSleepWindow(
                                        minuteOfDay =
                                            now.get(java.util.Calendar.HOUR_OF_DAY) * 60 +
                                                now.get(java.util.Calendar.MINUTE),
                                        startMinuteOfDay =
                                            data.bedtimeStartHour.first() * 60 +
                                                data.bedtimeStartMinute.first(),
                                        endMinuteOfDay =
                                            data.bedtimeEndHour.first() * 60 +
                                                data.bedtimeEndMinute.first(),
                                    )
                                }
                            }.getOrDefault(false)
                        if (!inSleepWindow) {
                            NotificationHelper.showReminderNotification(
                                appContext,
                                "Take a break! ☕",
                                "You've been watching for a while.",
                            )
                        }
                        val frequency = intent.getIntExtra("frequency", -1)
                        if (frequency > 0) {
                            ReminderManager.scheduleBreakReminder(appContext, frequency)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
