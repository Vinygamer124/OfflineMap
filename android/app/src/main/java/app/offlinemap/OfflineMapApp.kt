package app.offlinemap

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import app.organicmaps.sdk.Map
import app.organicmaps.sdk.OrganicMaps
import app.organicmaps.sdk.location.AndroidNativeProvider
import app.organicmaps.sdk.location.BaseLocationProvider
import app.organicmaps.sdk.location.LocationProviderFactory
import app.organicmaps.sdk.location.LocationState
import app.organicmaps.sdk.routing.RoutingController
import app.organicmaps.sdk.util.ConnectionState

/** Location without Google Play Services: works on every phone, also de-Googled ones. */
private object NativeLocationFactory : LocationProviderFactory {
    override fun isGoogleLocationAvailable(context: Context) = false
    override fun getProvider(context: Context, listener: BaseLocationProvider.Listener): BaseLocationProvider =
        AndroidNativeProvider(context, listener)
}

class OfflineMapApp : Application() {

    lateinit var organicMaps: OrganicMaps
        private set

    var initFailed = false
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        CrashReporter.install(this)
        try {
            setUp()
        } catch (t: Throwable) {
            // Lỗi ngay lúc khởi tạo: lưu lại, MainActivity sẽ hiển thị báo cáo thay vì chết im lặng.
            CrashReporter.record(this, t)
            initFailed = true
        }
    }

    private fun setUp() {
        organicMaps = OrganicMaps(
            applicationContext,
            "web",
            BuildConfig.APPLICATION_ID,
            BuildConfig.VERSION_CODE,
            BuildConfig.VERSION_NAME,
            "${BuildConfig.APPLICATION_ID}.provider",
            NativeLocationFactory,
        )
        ConnectionState.INSTANCE.initialize(this)
        createNavigationChannel()
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                if (organicMaps.arePlatformAndCoreInitialized()) {
                    organicMaps.locationHelper.resumeLocationInForeground()
                }
            }

            override fun onStop(owner: LifecycleOwner) {
                if (!organicMaps.arePlatformAndCoreInitialized()) return
                // Keep GPS alive only while it is needed (navigating / waiting for first fix).
                val keep = RoutingController.get().isNavigating ||
                    !Map.isEngineCreated() ||
                    LocationState.getMode() == LocationState.PENDING_POSITION
                if (!keep) organicMaps.locationHelper.stop()
            }
        })
    }

    private fun createNavigationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                NavigationService.CHANNEL_ID,
                getString(R.string.om_nav_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    companion object {
        lateinit var instance: OfflineMapApp
            private set
    }
}
