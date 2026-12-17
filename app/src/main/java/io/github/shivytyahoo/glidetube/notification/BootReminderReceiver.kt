package io.github.shivytyahoo.glidetube.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.shivytyahoo.glidetube.data.local.LocalDataManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Restores the enabled reminders after a reboot: alarms do not survive one. */
class BootReminderReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        // DataStore reads off the main thread, with goAsync holding the process.
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                runCatching {
                    val data = LocalDataManager(appContext)
                    if (data.bedtimeReminder.first()) {
                        ReminderManager.scheduleBedtimeReminder(
                            appContext,
                            data.bedtimeStartHour.first(),
                            data.bedtimeStartMinute.first(),
                        )
                    }
                    if (data.breakReminder.first()) {
                        ReminderManager.scheduleBreakReminder(appContext, data.breakFrequency.first())
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
