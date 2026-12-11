package com.holidayalarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.holidayalarm.holidays.HolidayChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Fired by AlarmManager when it's time to ring. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ALARM_ID, -1)
        if (id < 0) return
        ContextCompat.startForegroundService(
            context,
            Intent(context, AlarmRingingService::class.java)
                .setAction(AlarmRingingService.ACTION_START)
                .putExtra(EXTRA_ALARM_ID, id),
        )
    }

    companion object { const val EXTRA_ALARM_ID = "alarmId" }
}

/** Alarms are wiped by a reboot, time change or app update — put them all back. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.scheduleAll(context)
        AlarmScheduler.scheduleHolidayCheck(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                HolidayChecker.run(context, onlyIfPastWarningTime = true)
            } finally {
                pending.finish()
            }
        }
    }
}
