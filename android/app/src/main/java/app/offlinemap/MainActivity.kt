package app.offlinemap

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.offlinemap.ui.AppRoot
import app.offlinemap.ui.OfflineMapTheme
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.OrganicMaps

class MainActivity : ComponentActivity() {

    private val vm: MapViewModel by viewModels()

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            vm.onLocationPermissionResult()
        }

    private val om: OrganicMaps get() = (application as OfflineMapApp).organicMaps

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        vm.startCore()
        setContent {
            val mode by vm.themeMode.collectAsState()
            val useDynamic by vm.dynamicColor.collectAsState()
            OfflineMapTheme(mode = mode, dynamicColor = useDynamic) {
                AppRoot(vm = vm, requestLocation = ::requestLocation)
            }
        }
        handleGeoIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleGeoIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // The core localises its strings through this context.
        if (om.arePlatformAndCoreInitialized()) OrganicMaps.nativeSetContext(this)
    }

    override fun onPause() {
        if (om.arePlatformAndCoreInitialized()) OrganicMaps.nativeSetContext(applicationContext)
        super.onPause()
    }

    private fun requestLocation() {
        val perms = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) perms += Manifest.permission.POST_NOTIFICATIONS
        permissionLauncher.launch(perms.toTypedArray())
    }

    /** geo:lat,lon links from other apps. */
    private fun handleGeoIntent(i: Intent?) {
        val uri = i?.data ?: return
        if (uri.scheme != "geo") return
        val coords = uri.schemeSpecificPart.substringBefore('?').split(',')
        val lat = coords.getOrNull(0)?.toDoubleOrNull() ?: return
        val lon = coords.getOrNull(1)?.toDoubleOrNull() ?: return
        window.decorView.post {
            if (om.arePlatformAndCoreInitialized()) Framework.nativeZoomToPoint(lat, lon, 16, true)
        }
    }
}
