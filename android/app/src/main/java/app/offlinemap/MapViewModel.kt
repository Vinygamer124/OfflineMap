package app.offlinemap

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import app.offlinemap.ui.ThemeMode
import app.organicmaps.sdk.DownloadResourcesLegacyActivity
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.Map
import app.organicmaps.sdk.MapAppearance
import app.organicmaps.sdk.PlacePageActivationListener
import app.organicmaps.sdk.Router
import app.organicmaps.sdk.bookmarks.data.BookmarkManager
import app.organicmaps.sdk.bookmarks.data.MapObject
import app.organicmaps.sdk.location.LocationListener
import app.organicmaps.sdk.location.LocationState
import app.organicmaps.sdk.routing.RoutingController
import app.organicmaps.sdk.routing.RoutingInfo
import app.organicmaps.sdk.routing.RouteMarkType
import app.organicmaps.sdk.search.SearchEngine
import app.organicmaps.sdk.search.SearchListener
import app.organicmaps.sdk.search.SearchResult
import app.organicmaps.sdk.sound.TtsPlayer
import app.organicmaps.sdk.util.Config
import app.organicmaps.sdk.widget.placepage.PlacePageData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

sealed interface Boot {
    data object Starting : Boot
    data class Downloading(val done: Int, val total: Int) : Boot
    data class Failed(val code: Int) : Boot
    data object Ready : Boot
}

data class SearchUi(
    val query: String = "",
    val active: Boolean = false,
    val loading: Boolean = false,
    val results: List<SearchResult> = emptyList(),
)

enum class Phase { None, Planning, Building, Built, Error, Navigating }

data class RouteUi(
    val phase: Phase = Phase.None,
    val router: Router = Router.Vehicle,
    val progress: Int = 0,
    val info: RoutingInfo? = null,
    val start: MapObject? = null,
    val end: MapObject? = null,
    val errorCode: Int = 0,
    val missingMaps: List<String> = emptyList(),
    val needStart: Boolean = false,
)

/** Chỉ những gì bảng dẫn đường hiển thị: giá trị không đổi thì Compose không vẽ lại. */
data class NavUi(
    val turnRes: Int,
    val distToTurn: String,
    val street: String,
    val timeSeconds: Int,
    val distToTarget: String,
)

class MapViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx: Context get() = getApplication<Application>()
    private val om get() = getApplication<OfflineMapApp>().organicMaps
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs: SharedPreferences = ctx.getSharedPreferences("offlinemap_ui", Context.MODE_PRIVATE)

    private val _boot = MutableStateFlow<Boot>(Boot.Starting)
    val boot: StateFlow<Boot> = _boot.asStateFlow()

    private val _place = MutableStateFlow<MapObject?>(null)
    val place: StateFlow<MapObject?> = _place.asStateFlow()

    private val _search = MutableStateFlow(SearchUi())
    val search: StateFlow<SearchUi> = _search.asStateFlow()

    private val _route = MutableStateFlow(RouteUi())
    val route: StateFlow<RouteUi> = _route.asStateFlow()

    private val _nav = MutableStateFlow<NavUi?>(null)
    val nav: StateFlow<NavUi?> = _nav.asStateFlow()

    private val _locMode = MutableStateFlow(LocationState.NOT_FOLLOW_NO_POSITION)
    val locationMode: StateFlow<Int> = _locMode.asStateFlow()

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, ThemeMode.System.name)!!) }
            .getOrDefault(ThemeMode.System),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean(KEY_DYNAMIC, true))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val savedPlace: StateFlow<Boolean> = _saved.asStateFlow()

    private var coreStarted = false
    private var systemDark = false
    private var lastSearchTs = 0L
    private var searchJob: Job? = null
    private var watchdog: Job? = null
    private var lastVehicleStyle: Boolean? = null
    private var posRecoverTries = 0

    // ------------------------------------------------------------------ boot

    fun startCore() {
        if (coreStarted) return
        coreStarted = true
        try {
            val async = om.init { main.post { onCoreInitialized() } }
            if (!async) onCoreInitialized()
        } catch (e: IOException) {
            _boot.value = Boot.Failed(DownloadResourcesLegacyActivity.ERR_DISK_ERROR)
        }
    }

    private fun onCoreInitialized() {
        Framework.nativePlacePageActivationListener(placeListener)
        LocationState.nativeSetListener(modeListener)
        SearchEngine.INSTANCE.addListener(searchListener)
        RoutingController.get().attach(routeContainer)
        om.locationHelper.addListener(locationListener)
        // Engine chưa tạo nên chưa gọi LocationState.getMode(); modeListener sẽ cập nhật sau.
        applyTheme()
        downloadBaseMapsIfNeeded()
    }

    private fun downloadBaseMapsIfNeeded() {
        val total = DownloadResourcesLegacyActivity.nativeGetBytesToDownload()
        if (total <= 0) {
            finishBoot()
            return
        }
        _boot.value = Boot.Downloading(0, total)
        val listener = object : DownloadResourcesLegacyActivity.Listener {
            override fun onProgress(bytesDownloaded: Int) {
                _boot.value = Boot.Downloading(bytesDownloaded, total)
            }

            override fun onFinish(errorCode: Int) {
                main.post {
                    if (errorCode == DownloadResourcesLegacyActivity.ERR_DOWNLOAD_SUCCESS) {
                        val r = DownloadResourcesLegacyActivity.nativeStartNextFileDownload(this)
                        if (r == DownloadResourcesLegacyActivity.ERR_NO_MORE_FILES) finishBoot()
                    } else {
                        _boot.value = Boot.Failed(errorCode)
                    }
                }
            }
        }
        val r = DownloadResourcesLegacyActivity.nativeStartNextFileDownload(listener)
        if (r == DownloadResourcesLegacyActivity.ERR_NO_MORE_FILES) finishBoot()
    }

    fun retryBoot() {
        _boot.value = Boot.Starting
        downloadBaseMapsIfNeeded()
    }

    private fun finishBoot() {
        Framework.nativeReloadWorldMaps()
        _boot.value = Boot.Ready
    }

    // ------------------------------------------------------------------ theme

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
        applyTheme()
    }

    fun setDynamicColor(on: Boolean) {
        _dynamicColor.value = on
        prefs.edit().putBoolean(KEY_DYNAMIC, on).apply()
    }

    fun onSystemDarkChanged(dark: Boolean) {
        systemDark = dark
        applyTheme()
    }

    /** Keeps the native map style (light/dark) in sync with the Material theme. */
    fun applyTheme() {
        if (!om.arePlatformAndCoreInitialized()) return
        val night = when (_themeMode.value) {
            ThemeMode.System -> systemDark
            ThemeMode.Light -> false
            ThemeMode.Dark -> true
        }
        Config.UiTheme.setCurrent(if (night) Config.UiTheme.NIGHT else Config.UiTheme.DEFAULT)
        if (Map.isEngineCreated()) {
            MapAppearance.set(if (night) MapAppearance.Dark else MapAppearance.Light)
            Framework.nativeSwitchToUsingVehicleStyle(RoutingController.get().isVehicleNavigation)
        }
    }

    /** Called by the map view once the renderer is ready. */
    fun onRenderingReady() = main.post {
        applyTheme()
        if (Map.isEngineCreated()) {
            _locMode.value = LocationState.getMode()
            if (hasLocationPermission() && !startedPending) {
                startedPending = true
                LocationState.nativeStartPendingPositionMode()
            }
        }
    }

    private var startedPending = false

    // ------------------------------------------------------------------ location

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun onLocationPermissionResult() {
        if (!Map.isEngineCreated()) return
        if (hasLocationPermission()) {
            LocationState.nativeStartPendingPositionMode()
            om.locationHelper.restartWithNewMode()
        } else {
            LocationState.nativeOnLocationError(LocationState.ERROR_DENIED)
        }
    }

    fun onLocationButton(): Boolean {
        if (!hasLocationPermission() || !Map.isEngineCreated()) return false
        LocationState.nativeSwitchToNextMode()
        return true
    }

    private val modeListener = object : LocationState.ModeChangeListener {
        override fun onMyPositionModeChanged(newMode: Int) {
            main.post {
                _locMode.value = newMode
                val lh = om.locationHelper
                if (newMode == LocationState.NOT_FOLLOW_NO_POSITION) {
                    if (lh.isActive) lh.stop()
                    // Marker vị trí bị mất khi đang dùng bản đồ/đường: thử bật lại vài lần.
                    if (hasLocationPermission() && RoutingController.get().let { it.isPlanning || it.isNavigating } &&
                        posRecoverTries < 3
                    ) {
                        posRecoverTries++
                        main.postDelayed({
                            if (Map.isEngineCreated() && hasLocationPermission()) {
                                LocationState.nativeStartPendingPositionMode()
                                om.locationHelper.restartWithNewMode()
                            }
                        }, 500)
                    }
                } else if (hasLocationPermission()) {
                    posRecoverTries = 0
                    lh.restartWithNewMode()
                }
            }
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationUpdated(location: android.location.Location) {
            if (RoutingController.get().isNavigating) updateNavigation()
        }
    }

    // ------------------------------------------------------------------ place page

    private val placeListener = object : PlacePageActivationListener {
        override fun onPlacePageActivated(data: PlacePageData) {
            val obj = data as? MapObject ?: return
            main.post {
                val rc = RoutingController.get()
                if (rc.isWaitingPoiPick) {
                    rc.onPoiSelected(obj)
                    Framework.nativeDeactivatePopup()
                    return@post
                }
                _saved.value = obj.isBookmark
                _place.value = obj
                _search.update { it.copy(active = false) }
            }
        }

        override fun onPlacePageDeactivated() {
            main.post { _place.value = null }
        }

        override fun onSwitchFullScreenMode() {}
    }

    fun closePlace() {
        Framework.nativeDeactivatePopup()
        _place.value = null
    }

    fun savePlace() {
        val p = _place.value ?: return
        BookmarkManager.INSTANCE.addNewBookmark(p.lat, p.lon)
        _saved.value = true
    }

    // ------------------------------------------------------------------ search

    private val searchListener = object : SearchListener {
        override fun onResultsUpdate(results: Array<SearchResult>, timestamp: Long) {
            if (timestamp != lastSearchTs) return
            main.post { _search.update { it.copy(results = results.toList(), loading = true) } }
        }

        override fun onResultsEnd(timestamp: Long) {
            if (timestamp != lastSearchTs) return
            main.post { _search.update { it.copy(loading = false) } }
        }
    }

    fun openSearch() = _search.update { it.copy(active = true) }

    fun closeSearch() {
        searchJob?.cancel()
        SearchEngine.INSTANCE.cancel()
        _search.value = SearchUi()
    }

    fun onQueryChanged(q: String) {
        _search.update { it.copy(query = q, active = true) }
        searchJob?.cancel()
        if (q.isBlank()) {
            SearchEngine.INSTANCE.cancel()
            _search.update { it.copy(results = emptyList(), loading = false) }
            return
        }
        // Debounce: do not hit the native search engine on every keystroke.
        searchJob = scope.launch {
            delay(180)
            runSearch(q.trim())
        }
    }

    private fun runSearch(q: String) {
        val ts = System.nanoTime()
        lastSearchTs = ts
        val loc = om.locationHelper.savedLocation
        _search.update { it.copy(loading = true) }
        SearchEngine.INSTANCE.search(ctx, q, false, ts, loc != null, loc?.latitude ?: 0.0, loc?.longitude ?: 0.0)
    }

    fun searchNow(q: String) {
        _search.update { it.copy(query = q, active = true) }
        runSearch(q)
    }

    fun onResultClicked(index: Int, r: SearchResult) {
        if (r.type == SearchResult.TYPE_RESULT) {
            SearchEngine.INSTANCE.showResult(index)
            _search.update { it.copy(active = false) }
        } else {
            searchNow(r.suggestion)
        }
    }

    // ------------------------------------------------------------------ routing

    private val routeContainer = object : RoutingController.Container {
        override fun onPlanningStarted() = refreshRoute()
        override fun onPlanningCancelled() = refreshRoute()
        override fun onStartRouteBuilding() = refreshRoute()
        override fun onBuiltRoute() = refreshRoute()
        override fun onResetToPlanningState() = refreshRoute()
        override fun onAddedStop() = refreshRoute()
        override fun onRemovedStop() = refreshRoute()
        override fun refreshNavigationController() = refreshRoute()

        override fun onNavigationStarted() {
            NavigationService.start(ctx)
            refreshRoute()
        }

        override fun onNavigationCancelled() {
            NavigationService.stop(ctx)
            refreshRoute()
        }

        override fun updateBuildProgress(progress: Int, router: Router) {
            _route.update { it.copy(progress = progress, router = router) }
        }

        override fun onCommonBuildError(lastResultCode: Int, lastMissingMaps: Array<String>) {
            _route.update { it.copy(errorCode = lastResultCode, missingMaps = lastMissingMaps.toList()) }
            refreshRoute()
        }

        override fun onDrivingOptionsBuildError() = refreshRoute()
    }

    private fun refreshRoute() {
        main.post {
            val rc = RoutingController.get()
            val phase = when {
                rc.isNavigating -> Phase.Navigating
                rc.isErrorEncountered -> Phase.Error
                rc.isBuilt -> Phase.Built
                rc.isBuilding -> Phase.Building
                rc.isPlanning -> Phase.Planning
                else -> Phase.None
            }
            if (phase == Phase.None && _route.value.phase != Phase.None) {
                // Route vừa đóng: ép áp lại style và đẩy lại vị trí để chấm định vị không bị mất.
                lastVehicleStyle = null
                main.postDelayed({
                    if (Map.isEngineCreated() && hasLocationPermission() &&
                        _locMode.value != LocationState.NOT_FOLLOW_NO_POSITION
                    ) om.locationHelper.restartWithNewMode()
                }, 300)
            }
            _route.update {
                it.copy(
                    phase = phase,
                    router = rc.lastRouterType ?: it.router,
                    info = rc.cachedRoutingInfo,
                    start = rc.startPoint,
                    end = rc.endPoint,
                    needStart = phase == Phase.Planning && rc.startPoint == null,
                )
            }
            if (phase == Phase.Navigating) rc.cachedRoutingInfo?.let(::publishNav) else _nav.value = null
            if (Map.isEngineCreated()) {
                val vehicle = rc.isVehicleNavigation
                if (vehicle != lastVehicleStyle) {
                    lastVehicleStyle = vehicle
                    Framework.nativeSwitchToUsingVehicleStyle(vehicle)
                }
            }
        }
    }

    fun routeTo(dest: MapObject) {
        val rc = RoutingController.get()
        rc.prepare(om.locationHelper.myPosition, dest)
        closePlaceKeepRoute()
        ensureRouteBuilds()
    }

    private fun closePlaceKeepRoute() {
        _place.value = null
    }

    fun pickStartOnMap() {
        RoutingController.get().waitForPoiPick(RouteMarkType.Start)
    }

    fun setRouter(r: Router) {
        if (r == Router.Transit) return // không hỗ trợ offline
        val rc = RoutingController.get()
        val current = rc.lastRouterType ?: _route.value.router
        if (current == r) {
            // Bấm lại đúng phương tiện đang chọn: chỉ có tác dụng khi đang kẹt ở "Đang tìm đường…".
            if (!rc.isBuilding && !rc.isBuilt && !rc.isNavigating) forceRebuild(r)
            return
        }
        rc.setRouterType(r)
        refreshRoute()
        ensureRouteBuilds()
    }

    /** Làm giống thao tác thủ công: đổi sang phương tiện khác rồi đổi lại để lõi dựng đường. */
    private fun forceRebuild(r: Router) {
        val rc = RoutingController.get()
        if (rc.startPoint == null || rc.endPoint == null) return
        val other = if (r == Router.Vehicle) Router.Pedestrian else Router.Vehicle
        rc.setRouterType(other)
        rc.setRouterType(r)
        refreshRoute()
    }

    /**
     * Đôi khi lõi bỏ qua yêu cầu dựng đường và panel kẹt ở "Đang tìm đường…". Nếu sau một lúc vẫn chưa
     * dựng thì tự đổi-phương-tiện-rồi-đổi-lại (cách làm thủ công đã chạy được), tối đa 4 lần.
     */
    private fun ensureRouteBuilds() {
        watchdog?.cancel()
        watchdog = scope.launch {
            repeat(4) {
                delay(600)
                val rc = RoutingController.get()
                if (rc.isNavigating || rc.isBuilding || rc.isBuilt || rc.isErrorEncountered) return@launch
                if (!rc.isPlanning || rc.startPoint == null || rc.endPoint == null) return@launch
                forceRebuild(rc.lastRouterType ?: _route.value.router)
            }
        }
    }

    fun startNavigation() {
        RoutingController.get().start()
        refreshRoute()
    }

    fun cancelRoute() {
        RoutingController.get().cancel()
        refreshRoute()
    }

    fun swapRoutePoints() {
        RoutingController.get().swapPoints()
        refreshRoute()
    }

    private fun updateNavigation() {
        val rc = RoutingController.get()
        val notifications = Framework.nativeGenerateNotifications(Config.TTS.getAnnounceStreets())
        if (notifications != null) TtsPlayer.INSTANCE.playTurnNotifications(notifications)
        if (Framework.nativeIsRouteFinished()) {
            rc.cancel()
            om.locationHelper.restartWithNewMode()
            refreshRoute()
            return
        }
        val info = Framework.nativeGetRouteFollowingInfo() ?: return
        publishNav(info)
        if (_route.value.phase != Phase.Navigating) _route.update { it.copy(phase = Phase.Navigating) }
    }

    private fun publishNav(info: RoutingInfo) {
        // Làm tròn thời gian theo phút (đúng như cách hiển thị) để tránh vẽ lại mỗi giây.
        _nav.value = NavUi(
            turnRes = info.carDirection?.turnRes ?: 0,
            distToTurn = info.distToTurn.toString(ctx),
            street = info.nextStreet.orEmpty(),
            timeSeconds = (info.totalTimeInSeconds + 30) / 60 * 60,
            distToTarget = info.distToTarget.toString(ctx),
        )
    }

    override fun onCleared() {
        scope.cancel()
        if (om.arePlatformAndCoreInitialized()) {
            Framework.nativeRemovePlacePageActivationListener(placeListener)
            om.locationHelper.removeListener(locationListener)
            SearchEngine.INSTANCE.removeListener(searchListener)
        }
        super.onCleared()
    }

    companion object {
        private const val KEY_THEME = "theme_mode"
        private const val KEY_DYNAMIC = "dynamic_color"
    }
}
