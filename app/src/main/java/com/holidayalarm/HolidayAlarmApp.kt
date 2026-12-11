package com.holidayalarm

import android.app.Application
import com.holidayalarm.alarm.AlarmScheduler
import com.holidayalarm.data.AlarmStore
import com.holidayalarm.data.Settings

class HolidayAlarmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
        AlarmStore.init(this)
        Notifications.createChannels(this)
        AlarmScheduler.scheduleHolidayCheck(this)
    }
}
