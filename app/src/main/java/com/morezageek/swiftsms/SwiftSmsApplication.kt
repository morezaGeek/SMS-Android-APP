package com.morezageek.swiftsms

import android.app.Application
import com.morezageek.swiftsms.data.local.AppDatabase
import com.morezageek.swiftsms.data.preferences.PreferencesRepository
import com.morezageek.swiftsms.data.repository.SmsRepository
import com.morezageek.swiftsms.data.sim.SimManager
import com.morezageek.swiftsms.notification.SmsNotificationManager
import com.morezageek.swiftsms.sms.SmsSender
import com.morezageek.swiftsms.updater.GitHubUpdateRepository

class SwiftSmsApplication : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var preferencesRepository: PreferencesRepository
        private set

    lateinit var simManager: SimManager
        private set

    lateinit var smsRepository: SmsRepository
        private set

    lateinit var smsSender: SmsSender
        private set

    lateinit var notificationManager: SmsNotificationManager
        private set

    lateinit var updateRepository: GitHubUpdateRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        preferencesRepository = PreferencesRepository(this)
        simManager = SimManager(this)
        smsRepository = SmsRepository(this, database, simManager)
        smsSender = SmsSender(this, simManager, smsRepository)
        notificationManager = SmsNotificationManager(this)
        updateRepository = GitHubUpdateRepository(this)
    }
}
