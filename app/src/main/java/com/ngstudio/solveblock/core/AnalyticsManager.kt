package com.ngstudio.solveblock.core

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Central wrapper around Firebase Analytics and Firebase Crashlytics.
 * Keeps event names, parameters, and Crashlytics custom keys consistent across the app.
 */
class AnalyticsManager(context: Context) {
    private val analytics: FirebaseAnalytics? = try {
        FirebaseAnalytics.getInstance(context)
    } catch (t: Throwable) {
        Log.w(TAG, "FirebaseAnalytics unavailable", t)
        null
    }

    private val crashlytics: FirebaseCrashlytics? = try {
        FirebaseCrashlytics.getInstance().apply {
            isCrashlyticsCollectionEnabled = true
        }
    } catch (t: Throwable) {
        Log.w(TAG, "FirebaseCrashlytics unavailable", t)
        null
    }

    fun breadcrumb(message: String) {
        crashlytics?.log(message)
    }

    fun recordException(throwable: Throwable, message: String? = null) {
        if (message != null) crashlytics?.log(message)
        crashlytics?.recordException(throwable)
    }

    fun updatePlayerState(
        currentLevel: Int,
        solvedCount: Int,
        totalStars: Int,
        boardTheme: String,
        ballSkin: String,
    ) {
        crashlytics?.apply {
            setCustomKey("current_level", currentLevel)
            setCustomKey("solved_count", solvedCount)
            setCustomKey("total_stars", totalStars)
            setCustomKey("board_theme", boardTheme)
            setCustomKey("ball_skin", ballSkin)
        }
        analytics?.apply {
            setUserProperty("board_theme", boardTheme)
            setUserProperty("ball_skin", ballSkin)
        }
    }

    fun logScreen(screenName: String) {
        breadcrumb("screen:$screenName")
        log(FirebaseAnalytics.Event.SCREEN_VIEW) {
            putString(FirebaseAnalytics.Param.SCREEN_NAME, screenName)
            putString(FirebaseAnalytics.Param.SCREEN_CLASS, screenName)
        }
    }

    fun logTutorialBegin() {
        breadcrumb("tutorial_begin")
        log(FirebaseAnalytics.Event.TUTORIAL_BEGIN)
    }

    fun logTutorialComplete() {
        breadcrumb("tutorial_complete")
        log(FirebaseAnalytics.Event.TUTORIAL_COMPLETE)
    }

    fun logLevelStart(level: Int, isDaily: Boolean) {
        val label = if (isDaily) "daily_$level" else "level_$level"
        breadcrumb("start:$label")
        crashlytics?.setCustomKey("active_level", label)
        log(FirebaseAnalytics.Event.LEVEL_START) {
            putString(FirebaseAnalytics.Param.LEVEL_NAME, label)
            putLong(FirebaseAnalytics.Param.LEVEL, level.toLong())
            putString("mode", if (isDaily) "daily" else "campaign")
        }
    }

    fun logLevelComplete(
        level: Int,
        isDaily: Boolean,
        stars: Int,
        moves: Int,
        par: Int,
        hintsUsed: Int,
        firstClear: Boolean,
    ) {
        val label = if (isDaily) "daily_$level" else "level_$level"
        breadcrumb("win:$label stars=$stars moves=$moves par=$par")
        log(FirebaseAnalytics.Event.LEVEL_END) {
            putString(FirebaseAnalytics.Param.LEVEL_NAME, label)
            putLong(FirebaseAnalytics.Param.LEVEL, level.toLong())
            putLong(FirebaseAnalytics.Param.SUCCESS, 1L)
            putLong("stars", stars.toLong())
            putLong("moves", moves.toLong())
            putLong("par", par.toLong())
            putLong("hints_used", hintsUsed.toLong())
            putString("first_clear", firstClear.toString())
            putString("mode", if (isDaily) "daily" else "campaign")
        }
    }

    fun logHintUsed(level: Int, isDaily: Boolean, viaAd: Boolean) {
        breadcrumb("hint:level=$level daily=$isDaily ad=$viaAd")
        log("hint_used") {
            putLong(FirebaseAnalytics.Param.LEVEL, level.toLong())
            putString("mode", if (isDaily) "daily" else "campaign")
            putString("via_ad", viaAd.toString())
        }
    }

    fun logShopPurchase(itemId: String, itemType: String, price: Int) {
        breadcrumb("purchase:$itemType:$itemId price=$price")
        log(FirebaseAnalytics.Event.SPEND_VIRTUAL_CURRENCY) {
            putString(FirebaseAnalytics.Param.ITEM_NAME, "${itemType}_$itemId")
            putString(FirebaseAnalytics.Param.VIRTUAL_CURRENCY_NAME, "coins")
            putDouble(FirebaseAnalytics.Param.VALUE, price.toDouble())
        }
    }

    fun logShopEquip(itemId: String, itemType: String) {
        log(FirebaseAnalytics.Event.SELECT_CONTENT) {
            putString(FirebaseAnalytics.Param.CONTENT_TYPE, itemType)
            putString(FirebaseAnalytics.Param.ITEM_ID, itemId)
        }
    }

    fun logEarnCoins(amount: Int, source: String) {
        if (amount <= 0) return
        log(FirebaseAnalytics.Event.EARN_VIRTUAL_CURRENCY) {
            putString(FirebaseAnalytics.Param.VIRTUAL_CURRENCY_NAME, "coins")
            putDouble(FirebaseAnalytics.Param.VALUE, amount.toDouble())
            putString("source", source)
        }
    }

    fun logEarnGems(amount: Int, source: String) {
        if (amount <= 0) return
        log(FirebaseAnalytics.Event.EARN_VIRTUAL_CURRENCY) {
            putString(FirebaseAnalytics.Param.VIRTUAL_CURRENCY_NAME, "gems")
            putDouble(FirebaseAnalytics.Param.VALUE, amount.toDouble())
            putString("source", source)
        }
    }

    fun logAchievementClaimed(id: String, reward: Int) {
        breadcrumb("achievement:$id")
        log(FirebaseAnalytics.Event.UNLOCK_ACHIEVEMENT) {
            putString(FirebaseAnalytics.Param.ACHIEVEMENT_ID, id)
        }
        logEarnCoins(reward, "achievement_$id")
    }

    fun logNotificationPermission(granted: Boolean) {
        log("notification_permission") {
            putString("granted", granted.toString())
        }
    }

    fun logLocalNotificationShown(type: String) {
        log("local_notification_shown") {
            putString("type", type)
        }
    }

    fun logPushReceived(hasNotification: Boolean, hasData: Boolean) {
        log("push_notification_received") {
            putString("has_notification", hasNotification.toString())
            putString("has_data", hasData.toString())
        }
    }

    fun logFcmTokenRefreshed() {
        log("fcm_token_refreshed")
    }

    fun logAppUpdatePrompted(updateType: String, availableVersionCode: Int) {
        log("app_update_prompted") {
            putString("update_type", updateType)
            putLong("available_version_code", availableVersionCode.toLong())
        }
    }

    fun logAppUpdateResult(result: String) {
        log("app_update_result") {
            putString("result", result)
        }
    }

    fun logExitDialogShown() {
        log("exit_dialog_shown")
    }

    fun logExitConfirmed() {
        breadcrumb("exit_confirmed")
        log("exit_confirmed")
    }

    private inline fun log(event: String, block: Bundle.() -> Unit = {}) {
        try {
            val bundle = Bundle().apply(block)
            analytics?.logEvent(event, bundle)
        } catch (t: Throwable) {
            Log.w(TAG, "Failed logging event $event", t)
        }
    }

    companion object {
        private const val TAG = "SolveBlockAnalytics"
    }
}
