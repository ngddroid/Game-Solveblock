package com.ngstudio.solveblock.notifications

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.ngstudio.solveblock.R
import com.ngstudio.solveblock.core.SolveBlockApp

/**
 * Handles Firebase Cloud Messaging token refreshes and incoming push notifications.
 */
class SolveBlockMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.w(TAG, "FCM_TOKEN=$token")
        val app = applicationContext as? SolveBlockApp ?: return
        app.container.updateFcmToken(token)
        app.container.analytics.logFcmTokenRefreshed()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val app = applicationContext as? SolveBlockApp
        app?.container?.analytics?.logPushReceived(
            hasNotification = message.notification != null,
            hasData = message.data.isNotEmpty(),
        )

        val title = message.notification?.title
            ?: message.data["title"]
            ?: getString(R.string.app_name)
        val body = message.notification?.body
            ?: message.data["body"]
            ?: return
        val targetTab = message.data["tab"] ?: message.data[NotificationHelper.EXTRA_OPEN_TAB]

        NotificationHelper.showPushNotification(
            context = applicationContext,
            title = title,
            body = body,
            targetTab = targetTab,
        )
    }

    companion object {
        const val TAG = "SolveBlockFCM"
    }
}
