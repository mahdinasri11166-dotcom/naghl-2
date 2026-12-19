package com.offlineshare.planner

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.offlineshare.ui.PlannerActivity

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val now = System.currentTimeMillis()
        LocalStore.loadEvents(context).filter { it.remind }.forEach { e ->
            val trigger = e.dayEpoch + e.hour * 3600_000L + e.minute * 60_000L
            if (trigger > now) {
                ReminderScheduler.schedule(context, e.id.hashCode(), trigger, e.title, e.note)
            }
        }
    }
}
