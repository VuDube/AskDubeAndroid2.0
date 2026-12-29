package com.askdube.core.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log

/**
 * Receives the system PackageInstaller session result.
 *
 * The receiver is private to this application. PackageInstaller may send a
 * STATUS_PENDING_USER_ACTION event, which must be surfaced to the user so
 * Android can display its standard installation confirmation screen.
 */
class ApkInstallStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS) return

        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmationIntent = pendingUserActionIntent(intent)
                if (confirmationIntent == null) {
                    Log.e(TAG, "PackageInstaller requested user confirmation without an intent.")
                    return
                }
                confirmationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirmationIntent) }
                    .onFailure { Log.e(TAG, "Unable to launch Android's installation confirmation UI.", it) }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                Log.i(TAG, "Android PackageInstaller reports that the AskDube update was installed.")
            }

            else -> {
                val status = intent.getIntExtra(
                    PackageInstaller.EXTRA_STATUS,
                    PackageInstaller.STATUS_FAILURE
                )
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?.take(240)
                    .orEmpty()
                Log.w(TAG, "AskDube update installation did not complete. status=$status message=$message")
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun pendingUserActionIntent(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }

    companion object {
        const val ACTION_INSTALL_STATUS = "com.aistudio.askdube.legalza.action.PACKAGE_INSTALL_STATUS"
        private const val TAG = "AskDubeInstaller"
    }
}
