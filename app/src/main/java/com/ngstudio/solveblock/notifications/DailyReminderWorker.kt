package com.ngstudio.solveblock.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ngstudio.solveblock.core.SolveBlockApp
import com.ngstudio.solveblock.data.DayClock
import kotlinx.coroutines.flow.first

/**
 * Periodic background worker that fires a local reminder when the player has enabled
 * daily notifications and hasn't completed today's daily challenge yet.
 */
class DailyReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!NotificationHelper.hasNotificationPermission(applicationContext)) {
            return Result.success()
        }

        val app = applicationContext as? SolveBlockApp
        val container = app?.container
        val state = container?.player?.state?.first { it.loaded }
        if (state != null) {
            if (!state.settings.notifications) return Result.success()
            val today = DayClock.today()
            if (today in state.dailyDone && state.loginLastDay == today) {
                return Result.success()
            }
            val title = if (state.dailyStreak > 0 && state.dailyLastDay == today - 1) {
                "Keep Your ${state.dailyStreak}-Day Streak Alive!"
            } else {
                "Today's Puzzle is Ready!"
            }
            val body = "Roll the marble through today's Daily Challenge and claim your login reward."
            NotificationHelper.showDailyReminder(applicationContext, title, body)
            container.analytics.logLocalNotificationShown("daily_reminder")
        } else {
            NotificationHelper.showDailyReminder(
                applicationContext,
                "Time to Solve!",
                "Your Daily Challenge and bonus coins are waiting in Solve Block.",
            )
        }
        return Result.success()
    }
}
