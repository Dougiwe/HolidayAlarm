package com.holidayalarm.holidays

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.holidayalarm.Notifications
import com.holidayalarm.alarm.AlarmScheduler
import com.holidayalarm.data.AlarmStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Fires every evening at the warning time. */
class HolidayCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                HolidayChecker.run(context)
            } finally {
                AlarmScheduler.scheduleHolidayCheck(context) // tomorrow evening
                pending.finish()
            }
        }
    }
}

/** Handles the "Skip tomorrow" / "Keep alarm" buttons on the holiday warning. */
class HolidayActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ALARM_ID, -1)
        val date = intent.getStringExtra(EXTRA_DATE)?.let { LocalDate.parse(it) } ?: return
        Notifications.cancelHolidayWarning(context, id)
        when (intent.action) {
            ACTION_SKIP -> {
                val alarm = AlarmStore.get(id) ?: return
                AlarmStore.skipOn(id, date)
                val msg = if (alarm.isRepeating)
                    "Alarm ${alarm.timeText} skipped for tomorrow. It'll ring as normal after that."
                else "Alarm ${alarm.timeText} switched off."
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            ACTION_KEEP -> Toast.makeText(context, "OK, your alarm will still ring tomorrow.", Toast.LENGTH_SHORT).show()
            ACTION_UNDO -> {
                val alarm = AlarmStore.get(id) ?: return
                if (alarm.isRepeating) AlarmStore.undoSkip(id) else AlarmStore.setEnabled(id, true)
                Toast.makeText(context, "Alarm ${alarm.timeText} will ring tomorrow after all.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        const val ACTION_SKIP = "com.holidayalarm.SKIP"
        const val ACTION_KEEP = "com.holidayalarm.KEEP"
        const val ACTION_UNDO = "com.holidayalarm.UNDO"
        const val EXTRA_ALARM_ID = "alarmId"
        const val EXTRA_DATE = "date"
    }
}
