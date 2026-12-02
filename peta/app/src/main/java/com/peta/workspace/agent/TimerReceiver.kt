package com.peta.workspace.agent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.peta.workspace.data.ScheduleStore

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("task_id") ?: return
        val task = ScheduleStore.list(context).firstOrNull { it.id == id } ?: return
        AgentService.startTask(context, task)
        if (task.repeatMinutes > 0) {
            val next = task.copy(runAtMs = System.currentTimeMillis() + task.repeatMinutes * 60_000L)
            ScheduleStore.update(context, next)
            AgentScheduler.schedule(context, next)
        } else {
            ScheduleStore.update(context, task.copy(enabled = false))
        }
    }
}
