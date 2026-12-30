package app.clonespace.container

import android.app.Application
import android.content.Context
import android.util.Log
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.app.configuration.ClientConfiguration

/**
 * Initializes the BlackBox virtualization engine before any Activity starts.
 *
 * Only [ClientConfiguration.getHostPackageName] is overridden for maximum
 * compatibility across FBlackBox/BlackBox 2.1.0, NewBlackbox, and Blacks-BlackBox.
 * Optional overrides (isHideRoot, isEnableDaemonService) can be added if your
 * chosen Bcore AAR fork exposes them.
 */
class CloneSpaceApplication : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        try {
            BlackBoxCore.get().doAttachBaseContext(
                base,
                object : ClientConfiguration() {
                    override fun getHostPackageName(): String = base.packageName
                }
            )
        } catch (t: Throwable) {
            Log.e(TAG, "BlackBoxCore attachBaseContext failed", t)
        }
    }

    override fun onCreate() {
        super.onCreate()
        try {
            BlackBoxCore.get().doCreate()
        } catch (t: Throwable) {
            Log.e(TAG, "BlackBoxCore doCreate failed", t)
        }
    }

    companion object {
        private const val TAG = "CloneSpaceApp"
    }
}
