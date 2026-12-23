package app.offlinemap.tiles

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import app.offlinemap.OfflineMapApp
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * `content://<applicationId>.tiles/tile/{z}/{x}/{y}` trả về PNG 512x512 vẽ từ bản đồ đã tải.
 * Ném FileNotFoundException khi không có dữ liệu cho ô đó, để bên gọi tự dùng nguồn khác.
 */
class TileProvider : ContentProvider() {
    private val renderSlots = Semaphore(2) // mỗi ô tốn vài MB, giới hạn để không hết bộ nhớ

    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        // Chỉ Device Linking được đọc (hai app có thể ký khoá khác nhau nên không dùng quyền signature).
        if (callingPackage !in ALLOWED) throw SecurityException("Caller not allowed")
        if (mode != "r") throw SecurityException("Read only")
        val seg = uri.pathSegments
        if (seg.size != 4 || seg[0] != "tile") throw FileNotFoundException("Bad uri")
        val (z, x, y) = seg.drop(1).map { it.toIntOrNull() ?: throw FileNotFoundException("Bad uri") }
        if (z !in 0..19) throw FileNotFoundException("Bad zoom")
        if (!ensureCore()) throw FileNotFoundException("Core not ready")

        val png = render(z, x, y) ?: throw FileNotFoundException("No offline data")
        return openPipeHelper(uri, "image/png", null, png) { out, _, _, _, bytes ->
            // Bên đọc có thể đóng ống sớm (ô đã cuộn khỏi màn hình).
            runCatching { ParcelFileDescriptor.AutoCloseOutputStream(out).use { it.write(bytes!!) } }
        }
    }

    private fun render(z: Int, x: Int, y: Int): ByteArray? {
        renderSlots.acquire()
        try {
            val raw = TileNative.nativeQuery(z, x, y) ?: return null
            val data = TileData.parse(raw)
            // Zoom thấp lấy từ World.mwm; từ zoom 10 phải có bản đồ vùng đã tải.
            if (data.features.isEmpty() || (z >= 10 && !data.hasCountryData)) return null
            val bmp = TileRenderer.render(data, z)
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            bmp.recycle()
            return out.toByteArray()
        } finally {
            renderSlots.release()
        }
    }

    /** Khi Device Linking gọi lúc app chưa mở, khởi tạo lõi trên luồng chính rồi chờ. */
    private fun ensureCore(): Boolean {
        val app = context?.applicationContext as? OfflineMapApp ?: return false
        if (app.initFailed) return false
        if (ready) return true
        synchronized(this) {
            if (ready) return true
            val latch = latch ?: CountDownLatch(1).also { created ->
                latch = created
                Handler(Looper.getMainLooper()).post {
                    runCatching {
                        if (!app.organicMaps.init { created.countDown() }) created.countDown()
                    }
                }
            }
            ready = runCatching { latch.await(10, TimeUnit.SECONDS) }.getOrDefault(false) &&
                app.organicMaps.arePlatformAndCoreInitialized()
            return ready
        }
    }

    @Volatile private var ready = false
    private var latch: CountDownLatch? = null

    override fun getType(uri: Uri) = "image/png"
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    private companion object {
        val ALLOWED = setOf("com.wds.storage")
    }
}
