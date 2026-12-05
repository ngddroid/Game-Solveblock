package com.ngstudio.solveblock.core

import android.app.Activity
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates Google Play In-App Updates (both Immediate for high-priority/stale updates
 * and Flexible with background download + restart prompt).
 */
class InAppUpdateManager(
    private val activity: ComponentActivity,
    private val analytics: AnalyticsManager,
) {
    private val appUpdateManager: AppUpdateManager = AppUpdateManagerFactory.create(activity)
    private var activeUpdateType: Int = AppUpdateType.FLEXIBLE
    private var checkedThisSession = false

    private val _updateDownloaded = MutableStateFlow(false)
    val updateDownloaded: StateFlow<Boolean> = _updateDownloaded.asStateFlow()

    private val updateLauncher: ActivityResultLauncher<IntentSenderRequest> =
        activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            val outcome = when (result.resultCode) {
                Activity.RESULT_OK -> "accepted"
                Activity.RESULT_CANCELED -> "canceled"
                else -> "failed_${result.resultCode}"
            }
            analytics.logAppUpdateResult(outcome)
            Log.i(TAG, "In-app update flow result: $outcome")
        }

    private val installListener = InstallStateUpdatedListener { state ->
        when (state.installStatus()) {
            InstallStatus.DOWNLOADED -> {
                _updateDownloaded.value = true
                analytics.logAppUpdateResult("downloaded")
            }
            InstallStatus.INSTALLED -> {
                _updateDownloaded.value = false
            }
            InstallStatus.FAILED -> {
                analytics.logAppUpdateResult("install_failed_${state.installErrorCode()}")
            }
            else -> Unit
        }
    }

    init {
        appUpdateManager.registerListener(installListener)
    }

    fun checkForUpdates() {
        if (checkedThisSession) return
        checkedThisSession = true

        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                handleUpdateInfo(info, resumeOnly = false)
            }
            .addOnFailureListener { error ->
                // Expected on sideloaded debug APKs or devices without Play Store update metadata.
                Log.i(TAG, "In-app update check skipped/unavailable: ${error.message}")
            }
    }

    fun onResume() {
        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    _updateDownloaded.value = true
                } else {
                    handleUpdateInfo(info, resumeOnly = true)
                }
            }
            .addOnFailureListener {
                // Ignore when not installed from Play Store.
            }
    }

    private fun handleUpdateInfo(info: AppUpdateInfo, resumeOnly: Boolean) {
        val availability = info.updateAvailability()
        if (availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
            if (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                startUpdate(info, AppUpdateType.IMMEDIATE)
            }
            return
        }
        if (resumeOnly || availability != UpdateAvailability.UPDATE_AVAILABLE) return

        val preferImmediate = info.updatePriority() >= 4 || (info.clientVersionStalenessDays() ?: 0) >= 7
        val type = when {
            preferImmediate && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            else -> return
        }

        analytics.logAppUpdatePrompted(
            updateType = if (type == AppUpdateType.IMMEDIATE) "immediate" else "flexible",
            availableVersionCode = info.availableVersionCode(),
        )
        startUpdate(info, type)
    }

    private fun startUpdate(info: AppUpdateInfo, type: Int) {
        activeUpdateType = type
        try {
            appUpdateManager.startUpdateFlowForResult(
                info,
                updateLauncher,
                AppUpdateOptions.newBuilder(type).build(),
            )
        } catch (t: Throwable) {
            analytics.recordException(t, "Failed starting in-app update flow")
        }
    }

    fun completeFlexibleUpdate() {
        _updateDownloaded.value = false
        appUpdateManager.completeUpdate()
    }

    fun dismissDownloadedPrompt() {
        _updateDownloaded.value = false
    }

    fun dispose() {
        appUpdateManager.unregisterListener(installListener)
    }

    companion object {
        private const val TAG = "SolveBlockUpdate"
    }
}
