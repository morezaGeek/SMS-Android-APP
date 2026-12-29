package com.morezageek.swiftsms.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Required WAP_PUSH_DELIVER receiver so Android recognizes SwiftSMS as a valid Default SMS App.
 */
class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Basic MMS WAP push receiver hook for Default SMS App compliance.
    }
}
