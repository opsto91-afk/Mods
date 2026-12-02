package com.peta.workspace.agent

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.peta.workspace.data.ScheduledTask

object AgentScheduler {
    fun schedule(context: Context, task: ScheduledTask) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, TimerReceiver::class.java).apply {
            action = "com.peta.workspace.TIMER"
            putExtra("task_id", task.id)
        }
        val pi = PendingIntent.getBroadcast(
            context, task.id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val trigger = task.runAtMs.coerceAtLeast(System.currentTimeMillis() + 500)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            }
        }.onFailure {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
        }
    }

    fun cancel(context: Context, task: ScheduledTask) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, TimerReceiver::class.java).apply { action = "com.peta.workspace.TIMER" }
        val pi = PendingIntent.getBroadcast(
            context, task.id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }
}
